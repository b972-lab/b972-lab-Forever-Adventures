package dev.foreveradventures;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.List;
import net.minecraft.Util;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.network.chat.Component;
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
    private final KeyMapping skip = new KeyMapping("key.forever_adventures.skip_scene", InputConstants.Type.KEYSYM,
        GLFW.GLFW_KEY_BACKSPACE, "key.categories.forever_adventures");
    private ArmorStand viewpoint;
    private ClientLevel world;
    private CameraType priorCamera;
    private List<AdventureCinematics.Frame> frames = List.of();
    private long start;

    CinematicClient(IEventBus bus) {
        BookNetwork.showCutscene = this::receive;
        bus.addListener(this::keys);
        var clientBus = NeoForge.EVENT_BUS;
        clientBus.addListener(this::frame);
        clientBus.addListener(this::movement);
        clientBus.addListener(this::interaction);
        clientBus.addListener(this::tick);
        clientBus.addListener(this::logout);
    }

    private void keys(RegisterKeyMappingsEvent event) { event.register(skip); }

    private void receive(BookNetwork.Cutscene cutscene) {
        stop();
        Minecraft game = Minecraft.getInstance();
        if (cutscene.frames().isEmpty() || game.player == null || game.level == null || game.screen != null
            || !game.level.dimension().equals(AdventureSessions.DIMENSION) || game.getCameraEntity() != game.player) return;
        world = game.level;
        frames = cutscene.frames();
        priorCamera = game.options.getCameraType();
        game.options.setCameraType(CameraType.FIRST_PERSON);
        viewpoint = new ArmorStand(EntityType.ARMOR_STAND, world);
        update(frames.getFirst());
        start = Util.getMillis();
        game.setCameraEntity(viewpoint);
        game.player.displayClientMessage(Component.translatable("text.forever_adventures.skip_scene", skip.getTranslatedKeyMessage()), true);
    }

    private void frame(RenderFrameEvent.Pre event) {
        if (viewpoint == null) return;
        Minecraft game = Minecraft.getInstance();
        double elapsed = (Util.getMillis() - start) / 50d;
        if (game.level != world || game.player == null || game.getCameraEntity() != viewpoint
            || game.screen != null || elapsed >= frames.getLast().tick()
            || viewpoint.distanceToSqr(game.player) > AdventureCinematics.LOCAL_RANGE * AdventureCinematics.LOCAL_RANGE) {
            stop();
            return;
        }
        update(AdventureCinematics.sample(frames, elapsed));
    }

    private void update(AdventureCinematics.Frame frame) {
        viewpoint.setPos(frame.x(), frame.y() - viewpoint.getEyeHeight(), frame.z());
        viewpoint.setXRot(frame.pitch());
        viewpoint.setYRot(frame.yaw());
        viewpoint.setYHeadRot(frame.yaw());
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
        while (skip.consumeClick()) stop();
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
    }
}
