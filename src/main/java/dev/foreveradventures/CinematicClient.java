package dev.foreveradventures;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.List;
import java.util.Map;
import net.minecraft.Util;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.DeltaTracker;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.lwjgl.glfw.GLFW;

final class CinematicClient {
    static final ResourceLocation LETTERBOX = ForeverAdventures.id("letterbox");
    static final ResourceLocation CAPTIONS = ForeverAdventures.id("captions");
    private final KeyMapping skip = new KeyMapping("key.forever_adventures.skip_scene", InputConstants.Type.KEYSYM,
        GLFW.GLFW_KEY_BACKSPACE, "key.categories.forever_adventures");
    private ArmorStand viewpoint;
    private ClientLevel world;
    private CameraType priorCamera;
    private List<AdventureCinematics.Frame> frames = List.of();
    private long start;
    private Map<String,Integer> actors = Map.of();
    private Float fov;
    private int barPercent;
    private int fade;
    private boolean enhanced;

    boolean active() { return viewpoint != null; }

    int inset(int height) { return active() ? height * barPercent / 100 : 0; }

    CinematicClient(IEventBus bus) {
        BookNetwork.showCutscene = cut -> receive(cut.frames(), 11, 6, Map.of(), false);
        BookNetwork.showTimeline = cut -> receive(cut.frames(), cut.bars(), cut.fade(), cut.actors(), true);
        bus.addListener(this::keys);
        var clientBus = NeoForge.EVENT_BUS;
        clientBus.addListener(this::frame);
        clientBus.addListener(this::movement);
        clientBus.addListener(this::interaction);
        clientBus.addListener(this::tick);
        clientBus.addListener(this::logout);
        clientBus.addListener(this::hand);
        clientBus.addListener(this::gui);
        clientBus.addListener(this::lens);
    }

    private void keys(RegisterKeyMappingsEvent event) { event.register(skip); }

    private void hand(RenderHandEvent event) {
        if (active()) event.setCanceled(true);
    }

    private void gui(RenderGuiLayerEvent.Pre event) {
        if (active() && !event.getName().equals(CAPTIONS) && !event.getName().equals(LETTERBOX)) event.setCanceled(true);
    }

    private void lens(ViewportEvent.ComputeFov event) {
        if (active() && fov != null) event.setFOV(fov);
    }

    void drawBars(GuiGraphics gui, DeltaTracker tick) {
        if (!active()) return;
        int width = gui.guiWidth();
        int height = gui.guiHeight();
        int size = inset(height);
        gui.fill(0, 0, width, size, 0xff000000);
        gui.fill(0, height - size, width, height, 0xff000000);
        if (fade > 0) {
            double elapsed = (Util.getMillis() - start) / 50d;
            double remaining = frames.getLast().tick() - elapsed;
            int alpha = (int) (255 * Math.clamp(1 - Math.min(elapsed, remaining) / fade, 0, 1));
            if (alpha > 0) gui.fill(0, size, width, height - size, alpha << 24);
        }
    }

    private void receive(List<AdventureCinematics.Frame> scene, int bars, int fadeTicks, Map<String,Integer> tracked, boolean timeline) {
        stop();
        Minecraft game = Minecraft.getInstance();
        if (scene.isEmpty() || game.player == null || game.level == null || game.screen != null
            || !game.level.dimension().equals(AdventureSessions.DIMENSION) || game.getCameraEntity() != game.player) return;
        world = game.level;
        frames = scene;
        actors = tracked;
        barPercent = bars;
        fade = fadeTicks;
        enhanced = timeline;
        priorCamera = game.options.getCameraType();
        game.options.setCameraType(CameraType.FIRST_PERSON);
        viewpoint = new ArmorStand(EntityType.ARMOR_STAND, world);
        update(frames.getFirst());
        start = Util.getMillis();
        game.setCameraEntity(viewpoint);

    }

    private void frame(RenderFrameEvent.Pre event) {
        if (viewpoint == null) return;
        Minecraft game = Minecraft.getInstance();
        double elapsed = (Util.getMillis() - start) / 50d;
        if (game.level != world || game.player == null || game.getCameraEntity() != viewpoint
            || game.screen != null || elapsed >= frames.getLast().tick()
            || viewpoint.distanceToSqr(game.player) > AdventureCinematics.LOCAL_RANGE * AdventureCinematics.LOCAL_RANGE) {
            cancelLocally();
            return;
        }
        update(AdventureCinematics.sample(frames, elapsed));
    }

    private void update(AdventureCinematics.Frame frame) {
        viewpoint.setPos(frame.x(), frame.y() - viewpoint.getEyeHeight(), frame.z());
        float yaw = frame.yaw(), pitch = frame.pitch();
        Integer id = frame.track() == null ? null : actors.get(frame.track());
        if (id != null && world.getEntity(id) instanceof net.minecraft.world.entity.LivingEntity target) {
            Vec3 delta = target.getEyePosition().subtract(frame.eye());
            yaw = (float) Math.toDegrees(Math.atan2(-delta.x, delta.z));
            pitch = (float) Math.toDegrees(-Math.atan2(delta.y, Math.hypot(delta.x, delta.z)));
        }
        fov = frame.fov();
        viewpoint.setXRot(pitch);
        viewpoint.setYRot(yaw);
        viewpoint.setYHeadRot(yaw);
        viewpoint.setOldPosAndRot();
    }

    private void movement(MovementInputUpdateEvent event) {
        if (viewpoint == null) return;
        var input = event.getInput();
        input.leftImpulse = input.forwardImpulse = 0;
        input.up = input.down = input.left = input.right = input.jumping = input.shiftKeyDown = false;
    }

    private void interaction(InputEvent.InteractionKeyMappingTriggered event) {
        if (viewpoint == null) return;
        event.setSwingHand(false);
        event.setCanceled(true);
    }

    private void tick(ClientTickEvent.Post event) {
        while (skip.consumeClick()) cancelLocally();
    }

    private void cancelLocally() {
        if (!active()) return;
        var connection = Minecraft.getInstance().getConnection();
        boolean notify = enhanced && connection != null && net.neoforged.neoforge.network.registration.NetworkRegistry.hasChannel(
            connection, BookNetwork.SkipScene.TYPE.id());
        stop();
        if (notify) PacketDistributor.sendToServer(new BookNetwork.SkipScene());
    }

    private void logout(ClientPlayerNetworkEvent.LoggingOut event) { stop(); }

    private void stop() {
        if (viewpoint == null) return;
        Minecraft game = Minecraft.getInstance();
        if (game.getCameraEntity() == viewpoint && game.player != null) game.setCameraEntity(game.player);
        game.options.setCameraType(priorCamera);
        viewpoint = null;
        world = null;
        frames = List.of();
        actors = Map.of();
        fov = null;
        enhanced = false;
    }
}
