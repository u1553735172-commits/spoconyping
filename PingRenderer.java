package pl.kping;

import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;

public class PingRenderer {
    static void render(WorldRenderContext ctx) {
        MinecraftClient mc = MinecraftClient.getInstance();
        MatrixStack ms = ctx.matrixStack();
        VertexConsumerProvider consumers = ctx.consumers();
        if (mc.world == null || ms == null || consumers == null) return;
        String dim = mc.world.getRegistryKey().getValue().toString();
        Vec3d cam = ctx.camera().getPos();
        int rgb = KPing.config.color;

        for (KPing.Ping p : KPing.PINGS.values()) {
            if (!p.dim().equals(dim)) continue;
            double dx = p.x() - cam.x, dy = p.y() - cam.y, dz = p.z() - cam.z;
            double dist = Math.sqrt(dx * dx + dy * dy + dz * dz);
            double flat = Math.sqrt(dx * dx + dz * dz);
            // daleki ping rysujemy blizej w tym samym kierunku, zeby nie zniknal
            double k = flat > 96 ? 96 / flat : 1;

            ms.push();
            ms.translate(dx * k, dy * k, dz * k);
            VertexConsumer v = consumers.getBuffer(RenderLayer.getDebugQuads());
            Matrix4f m = ms.peek().getPositionMatrix();
            if (KPing.config.beacon) {
                box(v, m, 0.15f, 320, 0xE0000000 | rgb);
                box(v, m, 0.35f, 320, 0x50000000 | rgb);
            } else {
                ring(v, m, 0.7f, 1.0f, 0xE0000000 | rgb);
                ring(v, m, 0f, 0.25f, 0xC0000000 | rgb);
            }
            ms.pop();

            double near = dist > 12 ? 12 / dist : 1;
            ms.push();
            ms.translate(dx * near, dy * near + 0.6, dz * near);
            ms.multiply(ctx.camera().getRotation());
            float s = 0.025f * (float) Math.max(1, Math.min(dist, 12) / 6);
            ms.scale(s, -s, s);
            TextRenderer tr = mc.textRenderer;
            String far = dist >= 1000 ? String.format(java.util.Locale.ROOT, "%.1f km", dist / 1000) : (int) dist + " m";
            String[] lines = {p.name().toUpperCase(java.util.Locale.ROOT), far};
            for (int i = 0; i < lines.length; i++) {
                tr.draw(lines[i], -tr.getWidth(lines[i]) / 2f, i * 10 - 10, i == 0 ? 0xFF000000 | rgb : 0xFFFFFFFF, false,
                        ms.peek().getPositionMatrix(), consumers, TextRenderer.TextLayerType.SEE_THROUGH, 0x90000000, 0xF000F0);
            }
            ms.pop();
        }
        if (consumers instanceof VertexConsumerProvider.Immediate im) im.draw();
    }

    private static void quad(VertexConsumer v, Matrix4f m, int c, float... a) {
        for (int i = 0; i < 12; i += 3) v.vertex(m, a[i], a[i + 1], a[i + 2]).color(c);
    }

    private static void box(VertexConsumer v, Matrix4f m, float r, float h, int c) {
        quad(v, m, c, -r, 0, -r,  -r, h, -r,   r, h, -r,   r, 0, -r);
        quad(v, m, c,  r, 0,  r,   r, h,  r,  -r, h,  r,  -r, 0,  r);
        quad(v, m, c, -r, 0,  r,  -r, h,  r,  -r, h, -r,  -r, 0, -r);
        quad(v, m, c,  r, 0, -r,   r, h, -r,   r, h,  r,   r, 0,  r);
    }

    private static void ring(VertexConsumer v, Matrix4f m, float in, float out, int c) {
        float y = 0.03f;
        for (int i = 0; i < 32; i++) {
            float a = (float) (i * Math.PI / 16), b = (float) ((i + 1) * Math.PI / 16);
            float ax = (float) Math.cos(a), az = (float) Math.sin(a), bx = (float) Math.cos(b), bz = (float) Math.sin(b);
            quad(v, m, c, ax * in, y, az * in,  bx * in, y, bz * in,  bx * out, y, bz * out,  ax * out, y, az * out);
        }
    }
}
