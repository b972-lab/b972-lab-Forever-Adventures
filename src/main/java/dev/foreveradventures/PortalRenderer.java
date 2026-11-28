package dev.foreveradventures;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;

final class PortalRenderer extends EntityRenderer<PortalVisual> {
    private static final ResourceLocation PIXEL = ForeverAdventures.id("textures/entity/gate_pixel.png");
    private static final RenderType MATERIAL = RenderType.entityTranslucent(PIXEL);

    PortalRenderer(EntityRendererProvider.Context context) { super(context); }

    @Override
    public ResourceLocation getTextureLocation(PortalVisual portal) { return PIXEL; }

    @Override
    public void render(PortalVisual portal, float yaw, float partial, PoseStack matrices, MultiBufferSource buffers, int light) {
        float openness = portal.openness(partial);
        if (openness <= .01f) return;
        float time = (portal.tickCount + partial) * .07f * portal.speed();
        int detail = BookClient.PORTAL_DETAIL.get();
        int theme = portal.theme();
        int segments = detail == 2 ? 40 : detail == 1 ? 24 : 16;
        float scale = portal.scale();
        var consumer = buffers.getBuffer(MATERIAL);
        matrices.pushPose();
        matrices.translate(0, 1.17 * scale, 0);
        if (portal.xAxis()) matrices.mulPose(Axis.YP.rotationDegrees(90));
        matrices.scale(.94f * scale * openness, 1.17f * scale * openness, scale);
        var transform = matrices.last();
        int tint = portal.color();
        for (int n = 0; n < segments; n++) {
            double a = n * Math.TAU / segments;
            double b = (n+1) * Math.TAU / segments;
            float pulse = (float) (.5 + .5 * Math.sin(time * 1.42 + a * (theme == 1 ? 4 : 3)));
            int energy = mix(tint, 0xffffff, .32f + pulse*.28f);
            int dim = mix(tint, theme == 3 ? 0x111631 : 0x101423, .84f);
            ring(consumer, transform, theme, a, b, 0, .92f, -.012f, tint, dim, .96f * openness, .90f * openness);
            ring(consumer, transform, theme, a, b, .89f, .99f, 0, tint, energy, .75f * openness, openness);
            if (detail == 0) continue;
            float depth = (.26f + .055f * pulse) * openness;
            shell(consumer, transform, theme, a, b, 0, depth, energy, dim, openness);
            shell(consumer, transform, theme, a, b, 0, -depth, energy, dim, openness);
            float spiral = .32f + .30f * (float) (.5 + .5 * Math.sin(time * 2.1 - a * (theme == 1 ? 8 : 3)));
            ring(consumer, transform, theme, a, b, spiral, spiral + .20f, .025f,
                energy, tint, (.25f + .43f*pulse) * openness, .15f*openness);
            if (theme == 2 && n % 5 == 0) {
                float spark = .23f + .57f * (float) (.5 + .5 * Math.sin(time * 1.71 + a * 13));
                ring(consumer, transform, theme, a, a + .047, spark, .95f, .039f,
                    energy, tint, .72f * openness, .08f * openness);
            }
            if (detail < 2) continue;
            if (n % 4 == 0) {
                ring(consumer, transform, theme, a, b, .99f, 1.10f + .06f*pulse, .04f,
                    energy, tint, .7f*openness, .16f*openness);
            }
            double orbit = a + time * (theme == 1 ? .28 : .58);
            if (n % 7 == 0) fragments(consumer, transform, orbit, pulse, tint, openness, theme);
        }
        matrices.popPose();
    }

    private static float shape(int theme, double angle) {
        return switch (theme) {
            case 1 -> (float) (.88 / Math.max(Math.abs(Math.cos(angle)), Math.abs(Math.sin(angle))));
            case 2 -> (float) ((1 + .11 * Math.sin(angle * 7) + .066 * Math.sin(angle * 13))
                / (.92 * Math.abs(Math.cos(angle)) + .98 * Math.abs(Math.sin(angle))));
            case 3 -> (float) (1 + .068 * Math.cos(angle * 4));
            case 4 -> (float) (.96 + .08 * Math.sin(angle * 5));
            default -> 1;
        };
    }

    private static int mix(int a, int b, float fraction) {
        int r = (int) ((a >> 16 & 255) * (1 - fraction) + (b >> 16 & 255) * fraction);
        int g = (int) ((a >> 8 & 255) * (1 - fraction) + (b >> 8 & 255) * fraction);
        int blue = (int) ((a & 255) * (1 - fraction) + (b & 255) * fraction);
        return r << 16 | g << 8 | blue;
    }

    private static void ring(VertexConsumer buffer, PoseStack.Pose pose, int theme, double a, double b,
                             float inner, float outer, float z, int near, int far, float alphaNear, float alphaFar) {
        radial(buffer, pose, theme, a, inner, z, near, alphaNear);
        radial(buffer, pose, theme, a, outer, z, far, alphaFar);
        radial(buffer, pose, theme, b, outer, z, far, alphaFar);
        radial(buffer, pose, theme, b, inner, z, near, alphaNear);
    }

    private static void radial(VertexConsumer buffer, PoseStack.Pose pose, int theme, double angle, float radius, float z, int color, float alpha) {
        float scale = shape(theme, angle) * radius;
        vertex(buffer, pose, (float) Math.cos(angle) * scale, (float) Math.sin(angle) * scale, z, color, alpha);
    }

    private static void shell(VertexConsumer buffer, PoseStack.Pose pose, int theme, double a, double b,
                              float face, float depth, int rim, int dim, float open) {
        radial(buffer, pose, theme, a, 1.01f, face, rim, open * .74f);
        radial(buffer, pose, theme, b, 1.01f, face, rim, open * .74f);
        radial(buffer, pose, theme, b, .78f, depth, dim, open * .52f);
        radial(buffer, pose, theme, a, .78f, depth, dim, open * .55f);
    }

    private static void fragments(VertexConsumer buffer, PoseStack.Pose pose, double angle, float pulse, int tint, float open, int theme) {
        float x = (float) Math.cos(angle) * 1.14f * shape(theme, angle);
        float y = (float) Math.sin(angle) * 1.14f * shape(theme, angle);
        float size = .025f + .035f * pulse;
        float alpha = (.35f + pulse*.42f) * open;
        float z = .39f * (float) Math.sin(angle * 3);
        vertex(buffer, pose, x, y + size, z, tint, alpha);
        vertex(buffer, pose, x + size, y, z + size, tint, alpha);
        vertex(buffer, pose, x, y - size, z, tint, alpha);
        vertex(buffer, pose, x - size, y, z - size, tint, alpha);
    }

    private static void vertex(VertexConsumer buffer, PoseStack.Pose pose, float x, float y, float z, int color, float alpha) {
        buffer.addVertex(pose, x, y, z).setColor(color >> 16 & 255, color >> 8 & 255, color & 255, (int)(alpha * 255))
            .setUv(.5f, .5f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(pose, 0, 0, 1);
    }
}
