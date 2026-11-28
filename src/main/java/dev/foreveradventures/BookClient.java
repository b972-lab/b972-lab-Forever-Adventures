package dev.foreveradventures;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.screens.Screen;
import com.mojang.blaze3d.platform.InputConstants;
import java.util.ArrayDeque;
import java.util.List;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import org.lwjgl.glfw.GLFW;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.renderer.FogRenderer;
import net.minecraft.world.level.material.FogType;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.minecraft.client.model.BookModel;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.client.DeltaTracker;
import net.minecraft.Util;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.client.renderer.entity.ThrownItemRenderer;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.util.Mth;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;

@Mod(value = ForeverAdventures.ID, dist = Dist.CLIENT)
public final class BookClient {
    private static final ModConfigSpec CLIENT_SPEC;
    private static final ModConfigSpec.DoubleValue SUBTITLE_SIZE;
    private static final ModConfigSpec.DoubleValue SUBTITLE_OPACITY;
    private static final ModConfigSpec.BooleanValue HISTORY;
    private static final ModConfigSpec.BooleanValue AUTHORED_FOG;
    private static final ModConfigSpec.DoubleValue VOICE_GAIN, MUSIC_GAIN;
    static final ModConfigSpec.IntValue PORTAL_DETAIL;
    static {
        var builder = new ModConfigSpec.Builder();
        SUBTITLE_SIZE = builder.comment("Scale of adventure subtitles.").defineInRange("subtitleScale", 1.0, .70, 1.35);
        SUBTITLE_OPACITY = builder.comment("Opacity of the adventure subtitle background.").defineInRange("subtitleOpacity", .28, 0.0, .90);
        HISTORY = builder.comment("Keep a temporary local conversation history.").define("conversationHistory", false);
        AUTHORED_FOG = builder.comment("Apply fog from the current adventure.").define("authoredFog", true);
        VOICE_GAIN = builder.defineInRange("voiceGain", .95, 0., 1.);
        MUSIC_GAIN = builder.defineInRange("musicGain", .45, 0., 1.);
        PORTAL_DETAIL = builder.comment("0 uses the simple portal fallback. 1 and 2 enable animated layers.").defineInRange("portalDetail", 2, 0, 2);
        CLIENT_SPEC = builder.build();
    }

    private final CinematicClient cinematic;
    private final KeyMapping historyKey = new KeyMapping("key.forever_adventures.history", InputConstants.Type.KEYSYM,
        GLFW.GLFW_KEY_F8, "key.categories.forever_adventures");
    private final ArrayDeque<BookNetwork.Caption> history = new ArrayDeque<>();
    private BookNetwork.Objective objective;
    private long objectiveEnds;
    private final ActorModels actorModels = new ActorModels();
    private BookNetwork.Caption caption;
    private long captionEnds;
    private SoundInstance voice;
    private ScoreTrack score;
    private BookNetwork.Atmosphere atmosphere;

    public BookClient(IEventBus bus, ModContainer container) {
        container.registerConfig(ModConfig.Type.CLIENT, CLIENT_SPEC);
        cinematic = new CinematicClient(bus);
        BookNetwork.showCatalog = entries -> Minecraft.getInstance().setScreen(new BookScreen(entries));
        BookNetwork.showShop = ShopScreen::receive;
        bus.addListener(this::registerRenderers);
        bus.addListener(actorModels::register);
        bus.addListener(this::registerHud);
        bus.addListener(this::keys);
        BookNetwork.showObjective = next -> {
            objective = next;
            objectiveEnds = Util.getMillis() + 3_000;
        };
        BookNetwork.showAtmosphere = next -> atmosphere = next;
        BookNetwork.playScore = this::score;
        BookNetwork.showCaption = this::caption;
        BookNetwork.playVoice = this::voice;
        NeoForge.EVENT_BUS.addListener(this::logout);
        NeoForge.EVENT_BUS.addListener(this::checkHistory);
        NeoForge.EVENT_BUS.addListener(this::fogColor);
        NeoForge.EVENT_BUS.addListener(this::fogDistance);
    }

    private void caption(BookNetwork.Caption message) {
        caption = message;
        if (message.ticks() > 0 && HISTORY.get() && !message.equals(history.peekLast())) {
            while (history.size() >= 24) history.removeFirst();
            history.addLast(message);
        }
        captionEnds = Util.getMillis() + Math.clamp(message.ticks(), 0, 600) * 50L;
    }

    private void voice(BookNetwork.VoiceCue message) {
        var manager = Minecraft.getInstance().getSoundManager();
        if (voice != null) manager.stop(voice);
        voice = null;
        caption(message.caption());
        if (message.caption().ticks() <= 0) return;
        if (manager.getSoundEvent(message.sound()) != null) {
            voice = new SimpleSoundInstance(message.sound(), SoundSource.VOICE, VOICE_GAIN.get().floatValue(), 1, RandomSource.create(),
                false, 0, SoundInstance.Attenuation.NONE, 0, 0, 0, true);
            manager.play(voice);
        } else {
            ForeverAdventures.LOG.warn("Missing voiced dialogue asset {}", message.sound());
        }
    }

    private boolean adventureFog() {
        var level = Minecraft.getInstance().level;
        return AUTHORED_FOG.get() && atmosphere != null && atmosphere.far() > 0 && level != null
            && level.dimension().equals(AdventureSessions.DIMENSION);
    }

    private void fogColor(ViewportEvent.ComputeFogColor event) {
        if (!adventureFog() || event.getCamera().getFluidInCamera() != FogType.NONE) return;
        int color = atmosphere.color();
        event.setRed((color >> 16 & 255) / 255f);
        event.setGreen((color >> 8 & 255) / 255f);
        event.setBlue((color & 255) / 255f);
    }

    private void fogDistance(ViewportEvent.RenderFog event) {
        if (!adventureFog() || event.getType() != FogType.NONE || event.getMode() != FogRenderer.FogMode.FOG_TERRAIN) return;
        float far = Math.min(event.getFarPlaneDistance(), atmosphere.far());
        if (far <= 5) return;
        event.setFarPlaneDistance(far);
        event.setNearPlaneDistance(Math.min(far - 1, atmosphere.near()));
        event.setCanceled(true);
    }

    private void score(BookNetwork.ScoreCue cue) {
        if (score != null) score.ending = true;
        if (cue.ending()) {
            score = null;
            return;
        }
        var manager = Minecraft.getInstance().getSoundManager();
        if (manager.getSoundEvent(cue.track()) != null) {
            score = new ScoreTrack(cue.track());
            manager.play(score);
        }
    }

    private final class ScoreTrack extends AbstractTickableSoundInstance {
        private boolean ending;

        ScoreTrack(ResourceLocation id) {
            super(SoundEvent.createVariableRangeEvent(id), SoundSource.MUSIC, RandomSource.create());
            relative = true;
            attenuation = Attenuation.NONE;
            volume = .001f;
        }

        @Override
        public void tick() {
            float desired = ending ? 0 : MUSIC_GAIN.get().floatValue() * (captionEnds > Util.getMillis() ? .35f : 1);
            volume += Math.clamp(desired - volume, -.045f, .035f);
            if (ending && volume <= .001f) stop();
        }
    }

    private void logout(ClientPlayerNetworkEvent.LoggingOut event) {
        if (voice != null) Minecraft.getInstance().getSoundManager().stop(voice);
        voice = null;
        caption = null;
        objective = null;
        history.clear();
        atmosphere = null;
        if (score != null) Minecraft.getInstance().getSoundManager().stop(score);
        score = null;
    }

    private void keys(RegisterKeyMappingsEvent event) { event.register(historyKey); }

    private void checkHistory(ClientTickEvent.Post event) {
        Minecraft game = Minecraft.getInstance();
        while (historyKey.consumeClick()) {
            if (HISTORY.get() && game.player != null && game.screen == null && !cinematic.active()) {
                game.setScreen(new ConversationHistory(List.copyOf(history)));
            }
        }
    }

    private static final class ConversationHistory extends Screen {
        private final List<BookNetwork.Caption> lines;

        private ConversationHistory(List<BookNetwork.Caption> lines) {
            super(Component.literal("Conversation history"));
            this.lines = lines;
        }

        @Override
        public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
            renderBackground(graphics, mouseX, mouseY, partialTick);
            graphics.drawCenteredString(font, title, width / 2, 18, 0xfff1dab6);
            int y = height - 24;
            int lineWidth = Math.min(470, width - 30);
            for (int i = lines.size() - 1; i >= 0 && y > 42; i--) {
                var line = lines.get(i);
                var wrapped = font.split(Component.literal(line.speaker() + " · " + line.line()), lineWidth);
                for (int j = wrapped.size() - 1; j >= 0 && y > 38; j--) {
                    graphics.drawString(font, wrapped.get(j), (width - lineWidth) / 2, y, 0xfff5ede3);
                    y -= 11;
                }
                y -= 4;
            }
            super.render(graphics, mouseX, mouseY, partialTick);
        }
    }

    private void registerHud(RegisterGuiLayersEvent event) {
        event.registerAboveAll(CinematicClient.LETTERBOX, cinematic::drawBars);
        event.registerAboveAll(CinematicClient.CAPTIONS, this::drawCaptions);
        event.registerAboveAll(ForeverAdventures.id("control_prompt"), this::drawControlPrompt);
        event.registerAboveAll(ForeverAdventures.id("adventure_objective"), this::drawObjective);
    }

    private void drawControlPrompt(GuiGraphics graphics, DeltaTracker delta) {
        Minecraft game = Minecraft.getInstance();
        if (game.level == null || game.screen != null || game.options.hideGui
            || !game.level.dimension().equals(AdventureSessions.DIMENSION)
            || !(game.hitResult instanceof net.minecraft.world.phys.BlockHitResult hit)
            || hit.getType() != net.minecraft.world.phys.HitResult.Type.BLOCK) return;
        var block = game.level.getBlockState(hit.getBlockPos());
        if (!AdventureControl.supports(block)) return;
        var text = AdventureControl.prompt(block);
        int x = graphics.guiWidth() / 2;
        int y = graphics.guiHeight() / 2 + 15;
        int width = game.font.width(text) / 2 + 6;
        graphics.fill(x - width, y - 3, x + width, y + 11, 0xe11d202c);
        graphics.drawCenteredString(game.font, text, x, y, AdventureControl.active(block) ? 0xfff4bf65 : 0xffeee8ff);
    }

    private void drawObjective(GuiGraphics graphics, DeltaTracker delta) {
        Minecraft game = Minecraft.getInstance();
        if (game.level == null || game.options.hideGui || cinematic.active() || objective == null
            || !game.level.dimension().equals(AdventureSessions.DIMENSION) || Util.getMillis() >= objectiveEnds) return;
        int width = Math.min(graphics.guiWidth() - 18, 226);
        graphics.drawString(game.font, game.font.plainSubstrByWidth(objective.title(), width), 9, 10, 0xffead0a3);
    }

    private void drawCaptions(GuiGraphics graphics, DeltaTracker delta) {
        Minecraft game = Minecraft.getInstance();
        long now = Util.getMillis();
        if (caption == null || captionEnds <= now || game.player == null || game.options.hideGui && !cinematic.active()) return;
        float scale = SUBTITLE_SIZE.get().floatValue();
        int width = Math.max(60, Math.min(345, (int) ((graphics.guiWidth() - 22) / scale)));
        var lines = game.font.split(Component.literal(caption.line()), width - 12);
        if (lines.isEmpty()) return;
        int pages = (lines.size() + 1) / 2;
        long length = caption.ticks() * 50L;
        long elapsed = Math.max(0, length - (captionEnds - now));
        int first = 2 * Math.min(pages - 1, (int) (elapsed * pages / length));
        int count = Math.min(2, lines.size() - first);
        int floor = graphics.guiHeight() - (cinematic.active() ? Math.max(8, cinematic.inset(graphics.guiHeight()) - 3) : 61);
        var pose = graphics.pose();
        pose.pushPose();
        pose.translate(graphics.guiWidth() / 2f, floor - (12 + count * 10) * scale, 0);
        pose.scale(scale, scale, 1);
        int background = (int) Math.round(SUBTITLE_OPACITY.get() * 255) << 24;
        int actualWidth = game.font.width(caption.speaker());
        for (int i = 0; i < count; i++) actualWidth = Math.max(actualWidth, game.font.width(lines.get(first+i)));
        graphics.fill(-actualWidth / 2 - 6, -3, (actualWidth + 1) / 2 + 6, count * 10 + 12, background);
        graphics.drawCenteredString(game.font, caption.speaker(), 0, 0, 0xffeccb91);
        for (int i = 0; i < count; i++) graphics.drawCenteredString(game.font, lines.get(first+i), 0, 11 + i*10, 0xfff5f1e7);
        pose.popPose();
    }

    private void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(LivingBook.ENTITY.get(), Renderer::new);
        event.registerEntityRenderer(AdventureNpc.TYPE.get(), context -> new ActorRenderer(context, actorModels));
        event.registerEntityRenderer(AdventureNpc.GATE.get(), PortalRenderer::new);
        event.registerEntityRenderer(AdventureNpc.BOLT.get(), context -> new ThrownItemRenderer<>(context, .75f, true));
    }

    private static final class ActorRenderer extends HumanoidMobRenderer<AdventureNpc, HumanoidModel<AdventureNpc>> {
        private final ActorModels models;

        private ActorRenderer(EntityRendererProvider.Context context, ActorModels models) {
            super(context, new CombatModel(context.bakeLayer(ModelLayers.PLAYER), models), .45f);
            this.models = models;
            addLayer(models.layer(this));
            addLayer(new HumanoidArmorLayer<>(this,
                new HumanoidModel<>(context.bakeLayer(ModelLayers.PLAYER_INNER_ARMOR)),
                new HumanoidModel<>(context.bakeLayer(ModelLayers.PLAYER_OUTER_ARMOR)), context.getModelManager()));
        }

        @Override
        public void render(AdventureNpc actor, float yaw, float partial, PoseStack pose, MultiBufferSource buffers, int light) {
            super.render(actor, yaw, partial, pose, buffers, light);
            var game = Minecraft.getInstance();
            var camera = game.getCameraEntity();
            int interest = actor.interest();
            if (game.options.hideGui || interest == 0 || actor.isInvisible() || camera == null || game.player == null
                || camera != game.player || camera.distanceToSqr(actor) > 24 * 24 || !game.player.hasLineOfSight(actor)) return;
            float age = actor.tickCount + partial;
            float fade = Math.clamp((24 - actor.distanceTo(camera)) / 4, 0f, 1f);
            int alpha = (int) (220 * fade);
            if (alpha < 8) return;
            String glyph = interest == 1 ? "!" : interest == 2 ? "?" : "$";
            int color = (alpha << 24) | (interest == 1 ? 0xffd05d : interest == 2 ? 0x94dfed : 0x93e299);
            pose.pushPose();
            pose.translate(0, actor.getBbHeight() + actor.interestHeight() + .09 * Mth.sin(age * .14f), 0);
            pose.mulPose(entityRenderDispatcher.cameraOrientation());
            float scale = .044f + .003f * Mth.sin(age * .13f);
            pose.scale(scale, -scale, scale);
            var matrix = pose.last().pose();
            var font = getFont();
            float x = -font.width(glyph) / 2f;
            int outline = (alpha << 24) | 0x34251b;
            font.drawInBatch8xOutline(Component.literal(glyph).getVisualOrderText(), x, -4,
                color, outline, matrix, buffers, LightTexture.FULL_BRIGHT);
            pose.popPose();
        }

        @Override
        public ResourceLocation getTextureLocation(AdventureNpc actor) {
            return models.texture(actor);
        }
    }

    private static final class CombatModel extends HumanoidModel<AdventureNpc> {
        private final ActorModels models;
        private CombatModel(net.minecraft.client.model.geom.ModelPart root, ActorModels models) {
            super(root);
            this.models = models;
        }

        @Override
        public void prepareMobModel(AdventureNpc actor, float limbSwing, float amount, float frame) {
            super.prepareMobModel(actor, limbSwing, amount, frame);
            rightArmPose = actor.getMainHandItem().isEmpty() ? ArmPose.EMPTY : ArmPose.ITEM;
            leftArmPose = actor.getOffhandItem().isEmpty() ? ArmPose.EMPTY : ArmPose.ITEM;
            if (actor.combatPose() == AdventureCombat.AIM) rightArmPose = ArmPose.BOW_AND_ARROW;
            if (actor.combatPose() == AdventureCombat.GUARD) leftArmPose = ArmPose.BLOCK;
        }

        @Override
        public void setupAnim(AdventureNpc actor, float swing, float amount, float age, float yaw, float pitch) {
            head.resetPose();
            body.resetPose();
            rightArm.resetPose();
            leftArm.resetPose();
            rightLeg.resetPose();
            leftLeg.resetPose();
            super.setupAnim(actor, swing, amount, age, yaw, pitch);
            float strength = switch (actor.combatStyle()) { case 1 -> .7f; case 2 -> 1.15f; default -> 1f; };
            switch (actor.combatPose()) {
                case AdventureCombat.WINDUP -> {
                    rightArm.xRot = -1.85f * strength;
                    rightArm.zRot = -.24f;
                }
                case AdventureCombat.CAST -> {
                    rightArm.xRot = -1.56f * strength;
                    leftArm.xRot = -1.18f * strength;
                    rightArm.zRot = -.35f - .08f * Mth.sin(age * .8f);
                    leftArm.zRot = .35f;
                }
                case AdventureCombat.SIGNAL -> {
                    rightArm.xRot = -2.05f * strength;
                    rightArm.zRot = -.58f;
                    leftArm.xRot = -.9f;
                }
                case AdventureCombat.FLANK -> {
                    rightArm.xRot += .52f;
                    rightArm.yRot -= .35f;
                }
                case AdventureNpc.BOSS_SIT -> {
                    rightLeg.xRot = -1.50f;
                    leftLeg.xRot = -1.50f;
                    rightArm.xRot = -.40f;
                    leftArm.xRot = -.40f;
                }
                case AdventureNpc.BOSS_IMPACT -> {
                    body.xRot = .58f;
                    rightArm.xRot = -.74f;
                    leftArm.xRot = -.74f;
                }
                case AdventureNpc.BOSS_LUNGE -> {
                    body.xRot = .5f;
                    rightArm.xRot = -1.40f;
                    leftArm.xRot = -.6f;
                }
                case AdventureNpc.KNEEL -> {
                    body.xRot = .36f;
                    rightLeg.xRot = -1.3f;
                    leftLeg.xRot = .9f;
                    leftArm.xRot = -.52f;
                }
                case AdventureNpc.TALK -> {
                    rightArm.xRot += -.58f + .12f * Mth.sin(age * .2f);
                    rightArm.zRot = -.22f;
                }
                case AdventureNpc.BOSS_RECOVERY -> {
                    body.xRot = .24f;
                    head.xRot += .22f;
                }
            }
            models.animate(this, actor, age - actor.tickCount);
        }
    }

    private static final class Renderer implements BlockEntityRenderer<LivingBook.Placed> {
        private static final RenderType MATERIAL = RenderType.entityCutoutNoCull(ForeverAdventures.id("textures/entity/living_book.png"));
        private final BookModel model;

        private Renderer(BlockEntityRendererProvider.Context context) {
            model = new BookModel(context.bakeLayer(ModelLayers.BOOK));
        }

        @Override
        public void render(LivingBook.Placed book, float frame, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
            if (book.getLevel() == null) return;
            float time = book.getLevel().getGameTime() % 7200 + frame;
            float turn = time % 104 / 104f;
            pose.pushPose();
            pose.translate(.5, .67 + .075 * Mth.sin(time * .08f), .5);
            pose.mulPose(Axis.YP.rotationDegrees(time * 2));
            pose.mulPose(Axis.ZP.rotationDegrees(72));
            model.setupAnim(time, Mth.clamp((turn - .68f) * 5, 0, 1),
                Mth.clamp((turn - .81f) * 5, 0, 1), .94f);
            model.render(pose, buffers.getBuffer(MATERIAL), LightTexture.FULL_BRIGHT, overlay, -1);
            pose.popPose();
        }
    }
}
