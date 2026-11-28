package dev.foreveradventures;

import com.google.gson.Gson;
import com.mojang.blaze3d.vertex.PoseStack;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent;

final class ActorModels {
    private static final String TEXTURE = "textures/entity/actor/";
    private static final String MODELS = "actor_models/";
    private static final Set<String> JOINTS = Set.of("head", "body", "right_arm", "left_arm", "right_leg", "left_leg");
    private static final ResourceLocation FALLBACK = ForeverAdventures.id(TEXTURE + "knight.png");
    private Map<String, List<Part>> models = Map.of();
    private Map<String, Map<String, Clip>> animations = Map.of();
    private Set<String> skins = Set.of();

    private record Box(String joint, int u, int v, int x, int y, int z, int width, int height, int depth) {}
    private record Key(float at, float pitch, float yaw, float roll) {}
    private record Track(String joint, List<Key> keys) {}
    private record Clip(List<Track> tracks) {}
    private record Asset(List<Box> boxes, Map<String, Clip> animations) {}
    private record Part(String joint, ModelPart model) {}

    void register(RegisterClientReloadListenersEvent event) {
        event.registerReloadListener((net.minecraft.server.packs.resources.ResourceManagerReloadListener) manager -> {
            Map<String, List<Part>> loaded = new HashMap<>();
            Map<String, Map<String, Clip>> clips = new HashMap<>();
            Set<String> textures = new HashSet<>();
            for (var location : manager.listResources("textures/entity/actor", key ->
                key.getNamespace().equals(ForeverAdventures.ID) && key.getPath().endsWith(".png")).keySet()) {
                textures.add(location.getPath().substring(TEXTURE.length(), location.getPath().length() - 4));
            }
            var gson = new Gson();
            manager.listResources("actor_models", key -> key.getNamespace().equals(ForeverAdventures.ID)
                && key.getPath().endsWith(".json")).forEach((key, resource) -> {
                    String name = key.getPath().substring(MODELS.length(), key.getPath().length() - 5);
                    try (var reader = resource.openAsReader()) {
                        if (!textures.contains(name)) throw new IllegalArgumentException("Missing model texture");
                        var definition = gson.fromJson(reader, Asset.class);
                        loaded.put(name, bake(definition));
                        clips.put(name, validated(definition.animations));
                    } catch (RuntimeException | java.io.IOException failure) {
                        ForeverAdventures.LOG.warn("Could not load character model {}", key, failure);
                    }
                });
            skins = Set.copyOf(textures);
            models = Map.copyOf(loaded);
            animations = Map.copyOf(clips);
            ForeverAdventures.LOG.info("Loaded {} custom adventure actor models", models.size());
        });
    }

    private static Map<String, Clip> validated(Map<String, Clip> clips) {
        if (clips == null) return Map.of();
        if (clips.size() > 32) throw new IllegalArgumentException("Too many actor animations");
        clips.forEach((name, clip) -> {
            if (!Scenario.key(name) || clip == null || clip.tracks == null
                || clip.tracks.isEmpty() || clip.tracks.size() > JOINTS.size()) throw new IllegalArgumentException("Invalid clip " + name);
            Set<String> joints = new HashSet<>();
            for (Track track : clip.tracks) {
                if (track == null || !JOINTS.contains(track.joint) || !joints.add(track.joint)
                    || track.keys == null || track.keys.size() < 2 || track.keys.size() > 20
                    || track.keys.getFirst().at != 0 || track.keys.getLast().at != 1) throw new IllegalArgumentException("Invalid joint track");
                float previous = -1;
                for (Key key : track.keys) {
                    if (!(key.at > previous && key.at <= 1 && Math.abs(key.pitch) <= 180
                        && Math.abs(key.yaw) <= 180 && Math.abs(key.roll) <= 180)) throw new IllegalArgumentException("Invalid joint keyframe");
                    previous = key.at;
                }
            }
        });
        return Map.copyOf(clips);
    }

    void animate(HumanoidModel<AdventureNpc> model, AdventureNpc actor, float partial) {
        var clip = animations.getOrDefault(actor.look(), Map.of()).get(actor.animation());
        if (clip == null) return;
        float time = actor.animationProgress(partial);
        if (time >= 1) return;
        for (var track : clip.tracks) {
            for (int i = 1; i < track.keys.size(); i++) {
                Key next = track.keys.get(i);
                if (time > next.at) continue;
                Key previous = track.keys.get(i - 1);
                float ease = (time - previous.at) / (next.at - previous.at);
                var bone = joint(model, track.joint);
                var rad = net.minecraft.util.Mth.DEG_TO_RAD;
                bone.xRot = net.minecraft.util.Mth.lerp(ease, previous.pitch, next.pitch) * rad;
                bone.yRot = net.minecraft.util.Mth.lerp(ease, previous.yaw, next.yaw) * rad;
                bone.zRot = net.minecraft.util.Mth.lerp(ease, previous.roll, next.roll) * rad;
                break;
            }
        }
    }

    ResourceLocation texture(AdventureNpc actor) {
        String look = actor.look();
        if (!skins.contains(look)) return FALLBACK;
        if (skins.contains(look + "_blink") && Math.floorMod(actor.tickCount + actor.getId() * 19, 101) < 3) {
            look += "_blink";
        }
        return ForeverAdventures.id(TEXTURE + look + ".png");
    }

    private static List<Part> bake(Asset asset) {
        if (asset == null || asset.boxes == null || asset.boxes.isEmpty() || asset.boxes.size() > 32) {
            throw new IllegalArgumentException("Model must have one to 32 cuboids");
        }
        Map<String, CubeListBuilder> cubes = new HashMap<>();
        for (var box : asset.boxes) {
            if (!JOINTS.contains(box.joint) || box.x < -24 || box.x > 24 || box.y < -24 || box.y > 24
                || box.z < -24 || box.z > 24 || box.width < 1 || box.width > 20 || box.height < 1 || box.height > 24
                || box.depth < 1 || box.depth > 20 || box.u < 0 || box.v < 0
                || box.u + 2L * (box.width + box.depth) > 64 || box.v + (long) box.height + box.depth > 64) {
                throw new IllegalArgumentException("Model cuboid exceeds joint, geometry or texture bounds");
            }
            cubes.computeIfAbsent(box.joint, ignored -> CubeListBuilder.create()).texOffs(box.u, box.v)
                .addBox(box.x, box.y, box.z, box.width, box.height, box.depth);
        }
        var result = new ArrayList<Part>();
        cubes.forEach((joint, geometry) -> {
            var mesh = new MeshDefinition();
            mesh.getRoot().addOrReplaceChild("geometry", geometry, PartPose.ZERO);
            result.add(new Part(joint, LayerDefinition.create(mesh, 64, 64).bakeRoot().getChild("geometry")));
        });
        return List.copyOf(result);
    }

    RenderLayer<AdventureNpc, HumanoidModel<AdventureNpc>> layer(RenderLayerParent<AdventureNpc, HumanoidModel<AdventureNpc>> parent) {
        return new RenderLayer<>(parent) {
            @Override
            public void render(PoseStack pose, MultiBufferSource buffers, int light, AdventureNpc actor,
                               float walk, float amplitude, float frame, float age, float yaw, float pitch) {
                List<Part> model = models.get(actor.look());
                if (model == null || actor.isInvisible()) return;
                var material = buffers.getBuffer(RenderType.entityCutoutNoCull(texture(actor)));
                for (Part part : model) {
                    pose.pushPose();
                    joint(getParentModel(), part.joint).translateAndRotate(pose);
                    part.model.render(pose, material, light, OverlayTexture.NO_OVERLAY);
                    pose.popPose();
                }
            }
        };
    }

    private static ModelPart joint(HumanoidModel<AdventureNpc> model, String joint) {
        return switch (joint) {
            case "head" -> model.head;
            case "right_arm" -> model.rightArm;
            case "left_arm" -> model.leftArm;
            case "right_leg" -> model.rightLeg;
            case "left_leg" -> model.leftLeg;
            default -> model.body;
        };
    }
}
