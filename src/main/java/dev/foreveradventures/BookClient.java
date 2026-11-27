package dev.foreveradventures;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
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
    private final ActorModels actorModels = new ActorModels();
    private BookNetwork.Caption caption;
    private long captionEnds;
    private SoundInstance voice;

    public BookClient(IEventBus bus) {
        BookNetwork.showCatalog = entries -> Minecraft.getInstance().setScreen(new BookScreen(entries));
        BookNetwork.showShop = ShopScreen::receive;
        bus.addListener(this::registerRenderers);
        bus.addListener(actorModels::register);
        bus.addListener(this::registerHud);
        BookNetwork.showCaption = this::caption;
        BookNetwork.playVoice = this::voice;
        NeoForge.EVENT_BUS.addListener(this::logout);
        new CinematicClient(bus);
    }

    private void caption(BookNetwork.Caption message) {
        caption = message;
        captionEnds = Util.getMillis() + Math.clamp(message.ticks(), 0, 600) * 50L;
    }

    private void voice(BookNetwork.VoiceCue message) {
        var manager = Minecraft.getInstance().getSoundManager();
        if (voice != null) manager.stop(voice);
        voice = null;
        caption(message.caption());
        if (message.caption().ticks() <= 0) return;
        if (manager.getSoundEvent(message.sound()) != null) {
            voice = new SimpleSoundInstance(message.sound(), SoundSource.VOICE, .95f, 1, RandomSource.create(),
                false, 0, SoundInstance.Attenuation.NONE, 0, 0, 0, true);
            manager.play(voice);
        } else {
            ForeverAdventures.LOG.warn("Missing voiced dialogue asset {}", message.sound());
        }
    }

    private void logout(ClientPlayerNetworkEvent.LoggingOut event) {
        if (voice != null) Minecraft.getInstance().getSoundManager().stop(voice);
        voice = null;
        caption = null;
    }

    private void registerHud(RegisterGuiLayersEvent event) {
        event.registerAboveAll(ForeverAdventures.id("captions"), this::drawCaptions);
        event.registerAboveAll(ForeverAdventures.id("control_prompt"), this::drawControlPrompt);
    }

    private void drawControlPrompt(GuiGraphics graphics, DeltaTracker delta) {
        Minecraft game = Minecraft.getInstance();
        if (game.level == null || game.screen != null || game.options.hideGui
            || !game.level.dimension().equals(AdventureSessions.DIMENSION)
            || !(game.hitResult instanceof net.minecraft.world.phys.BlockHitResult hit)
            || hit.getType() != net.minecraft.world.phys.HitResult.Type.BLOCK) return;
        var block = game.level.getBlockState(hit.getBlockPos());
        if (!(block.getBlock() instanceof AdventureControl)) return;
        var text = AdventureControl.prompt(block);
        int x = graphics.guiWidth() / 2;
        int y = graphics.guiHeight() / 2 + 15;
        int width = game.font.width(text) / 2 + 6;
        graphics.fill(x - width, y - 3, x + width, y + 11, 0xe11d202c);
        graphics.drawCenteredString(game.font, text, x, y, AdventureControl.active(block) ? 0xfff4bf65 : 0xffeee8ff);
    }

    private void drawCaptions(GuiGraphics graphics, DeltaTracker delta) {
        Minecraft game = Minecraft.getInstance();
        if (caption == null || captionEnds <= Util.getMillis() || game.player == null || game.options.hideGui) return;
        int width = Math.min(355, graphics.guiWidth() - 28);
        var lines = game.font.split(Component.literal(caption.line()), width - 20);
        int center = graphics.guiWidth() / 2;
        int y = Math.max(30, graphics.guiHeight() / 5);
        graphics.fill(center - width / 2, y - 5, center + width / 2, y + (lines.size() + 1) * 10 + 4, 0xd71c1526);
        graphics.drawCenteredString(game.font, caption.speaker(), center, y, 0xffebc387);
        for (var line : lines) {
            y += 10;
            graphics.drawCenteredString(game.font, line, center, y, 0xfff4e9dd);
        }
    }

    private void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(LivingBook.ENTITY.get(), Renderer::new);
        event.registerEntityRenderer(AdventureNpc.TYPE.get(), context -> new ActorRenderer(context, actorModels));
    }

    private static final class ActorRenderer extends HumanoidMobRenderer<AdventureNpc, HumanoidModel<AdventureNpc>> {
        private final ActorModels models;

        private ActorRenderer(EntityRendererProvider.Context context, ActorModels models) {
            super(context, new HumanoidModel<>(context.bakeLayer(ModelLayers.PLAYER)), .45f);
            this.models = models;
            addLayer(models.layer(this));
        }

        @Override
        public ResourceLocation getTextureLocation(AdventureNpc actor) {
            return models.texture(actor);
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
