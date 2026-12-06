package com.wrathofnature.client;

import java.util.List;

import org.joml.Matrix4f;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.wrathofnature.DisasterType;
import com.wrathofnature.SyncPayload;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** Draws tornado funnels, tsunami walls and storm cloud decks as animated translucent geometry. */
public final class DisasterRenderer {
    private static final double TAU = Math.PI * 2.0;

    private DisasterRenderer() {}

    public static void render(PoseStack ps, Vec3 cam) {
        long now = System.nanoTime();
        List<ClientState.Vis> list = ClientState.view(now);
        if (list.isEmpty()) return;

        Minecraft mc = Minecraft.getInstance();
        double t = now / 1.0e9;
        double br = brightness(mc);

        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        VertexConsumer vc = buffers.getBuffer(WrathRenderTypes.SMOKE);

        ps.pushPose();
        ps.translate(-cam.x, -cam.y, -cam.z);
        Matrix4f m = ps.last().pose();

        for (ClientState.Vis v : list) {
            SyncPayload.Entry e = v.e;
            if (e.type() < 0 || e.type() >= DisasterType.values().length) continue;
            double px = ClientState.px(v, now);
            double pz = ClientState.pz(v, now);
            double dist = Math.hypot(px - cam.x, pz - cam.z);
            switch (DisasterType.values()[e.type()]) {
                case TORNADO -> { if (dist < 700) tornado(vc, m, e, px, e.y(), pz, t, br); }
                case STORM -> { if (dist < e.radius() + 300) storm(vc, m, e, px, e.y(), pz, t, br); }
                case TSUNAMI -> { if (dist < 900) tsunami(vc, m, e, px, e.y(), pz, t, br); }
                default -> { }
            }
        }

        ps.popPose();
        buffers.endBatch(WrathRenderTypes.SMOKE);
    }

    /** 1.0 at noon down to about 0.22 at midnight, so unlit geometry does not glow in the dark. */
    private static double brightness(Minecraft mc) {
        if (mc.level == null) return 1.0;
        double t = (mc.level.getDayTime() % 24000L) / 24000.0;
        return Mth.clamp(0.6 + 0.5 * Math.cos(TAU * (t - 0.25)), 0.22, 1.0);
    }

    private static void v(VertexConsumer vc, Matrix4f m, double x, double y, double z, int r, int g, int b, int a) {
        vc.addVertex(m, (float) x, (float) y, (float) z).setColor(r, g, b, Mth.clamp(a, 0, 255));
    }

    // ------------------------------------------------------------------ tornado

    private static void tornado(VertexConsumer vc, Matrix4f m, SyncPayload.Entry e, double px, double py, double pz, double t, double br) {
        final int seg = 24;
        final int rings = 22;
        double radius = e.radius();
        double height = e.height();
        if (radius < 0.5 || height < 2.0) return;

        for (int shell = 0; shell < 2; shell++) {
            double scale = shell == 0 ? 1.0 : 0.68;
            double spin = (shell == 0 ? 1.0 : -1.4) * t * (1.5 + 0.25 * e.power());
            int baseAlpha = shell == 0 ? 150 : 115;

            for (int j = 0; j < rings; j++) {
                double f0 = j / (double) rings;
                double f1 = (j + 1) / (double) rings;
                double r0 = radius * scale * (0.16 + 0.84 * Math.pow(f0, 1.55));
                double r1 = radius * scale * (0.16 + 0.84 * Math.pow(f1, 1.55));
                double y0 = py + height * f0;
                double y1 = py + height * f1;
                // the funnel bends and snakes as it rises
                double cx0 = Math.sin(t * 0.9 + f0 * 5.0) * radius * 0.22 * f0;
                double cz0 = Math.cos(t * 0.7 + f0 * 5.5) * radius * 0.22 * f0;
                double cx1 = Math.sin(t * 0.9 + f1 * 5.0) * radius * 0.22 * f1;
                double cz1 = Math.cos(t * 0.7 + f1 * 5.5) * radius * 0.22 * f1;
                double o0 = spin + f0 * 6.0;
                double o1 = spin + f1 * 6.0;
                int[] c0 = shade(f0, br);
                int[] c1 = shade(f1, br);

                for (int i = 0; i < seg; i++) {
                    int i1 = (i + 1) % seg;
                    double a0 = TAU * i / seg;
                    double a1 = TAU * (i + 1) / seg;
                    v(vc, m, px + cx0 + Math.cos(a0 + o0) * r0, y0, pz + cz0 + Math.sin(a0 + o0) * r0, c0[0], c0[1], c0[2], funnelAlpha(baseAlpha, f0, i, j, t));
                    v(vc, m, px + cx0 + Math.cos(a1 + o0) * r0, y0, pz + cz0 + Math.sin(a1 + o0) * r0, c0[0], c0[1], c0[2], funnelAlpha(baseAlpha, f0, i1, j, t));
                    v(vc, m, px + cx1 + Math.cos(a1 + o1) * r1, y1, pz + cz1 + Math.sin(a1 + o1) * r1, c1[0], c1[1], c1[2], funnelAlpha(baseAlpha, f1, i1, j + 1, t));
                    v(vc, m, px + cx1 + Math.cos(a0 + o1) * r1, y1, pz + cz1 + Math.sin(a0 + o1) * r1, c1[0], c1[1], c1[2], funnelAlpha(baseAlpha, f1, i, j + 1, t));
                }
            }
        }

        // dust skirt where the funnel meets the ground
        int dr = (int) (118 * br);
        int dg = (int) (102 * br);
        int db = (int) (84 * br);
        disc(vc, m, px, py + 0.6, pz, radius * 0.5, radius * 2.2, 3, 28, 0.0, dr, dg, db, 120, 0, t, t * 1.2);
        // the parent cloud the funnel hangs from
        int cc = (int) (58 * br);
        disc(vc, m, px, py + height, pz, 0.0, radius * 3.6, 6, 36, 4.0, cc, cc, (int) (66 * br), 200, 30, t, t * 0.5);
    }

    private static int[] shade(double f, double br) {
        return new int[] {(int) (Mth.lerp(f, 118.0, 62.0) * br), (int) (Mth.lerp(f, 102.0, 64.0) * br), (int) (Mth.lerp(f, 86.0, 72.0) * br)};
    }

    private static int funnelAlpha(int base, double f, int i, int j, double t) {
        double streak = 0.5 + 0.45 * Math.sin(i * 1.9 + t * 6.0 + j * 0.8);
        double a = base * streak * (1.0 - 0.35 * f) * Math.min(1.0, f / 0.07);
        return (int) a;
    }

    // ------------------------------------------------------------------ storm

    private static void storm(VertexConsumer vc, Matrix4f m, SyncPayload.Entry e, double px, double py, double pz, double t, double br) {
        double b = Math.max(0.45, br);
        double cy = py + e.height();
        disc(vc, m, px, cy, pz, 0.0, e.radius(), 14, 48, 18.0, (int) (40 * b), (int) (44 * b), (int) (54 * b), 215, 40, t, t * 0.12);
        disc(vc, m, px, cy + 14.0, pz, 0.0, e.radius() * 1.1, 10, 40, 8.0, (int) (58 * b), (int) (62 * b), (int) (72 * b), 120, 20, t, -t * 0.08);
    }

    // ------------------------------------------------------------------ shared: swirling disc

    private static void disc(VertexConsumer vc, Matrix4f m, double cx, double cy, double cz, double rIn, double rOut,
                             int rings, int seg, double sag, int cr, int cg, int cb, double aIn, double aOut, double t, double spin) {
        for (int k = 0; k < rings; k++) {
            double f0 = k / (double) rings;
            double f1 = (k + 1) / (double) rings;
            double r0 = Mth.lerp(f0, rIn, rOut);
            double r1 = Mth.lerp(f1, rIn, rOut);
            double y0 = cy - sag * (1 - f0) * (1 - f0); // sags in the middle like a wall cloud
            double y1 = cy - sag * (1 - f1) * (1 - f1);
            double al0 = Mth.lerp(f0, aIn, aOut);
            double al1 = Mth.lerp(f1, aIn, aOut);
            for (int i = 0; i < seg; i++) {
                int i1 = (i + 1) % seg;
                double g0 = TAU * i / seg + spin * (1 + f0);
                double g1 = TAU * (i + 1) / seg + spin * (1 + f0);
                double h0 = TAU * i / seg + spin * (1 + f1);
                double h1 = TAU * (i + 1) / seg + spin * (1 + f1);
                v(vc, m, cx + Math.cos(g0) * r0, y0, cz + Math.sin(g0) * r0, cr, cg, cb, (int) (al0 * swirl(i, k, t)));
                v(vc, m, cx + Math.cos(g1) * r0, y0, cz + Math.sin(g1) * r0, cr, cg, cb, (int) (al0 * swirl(i1, k, t)));
                v(vc, m, cx + Math.cos(h1) * r1, y1, cz + Math.sin(h1) * r1, cr, cg, cb, (int) (al1 * swirl(i1, k + 1, t)));
                v(vc, m, cx + Math.cos(h0) * r1, y1, cz + Math.sin(h0) * r1, cr, cg, cb, (int) (al1 * swirl(i, k + 1, t)));
            }
        }
    }

    private static double swirl(int i, int k, double t) {
        return 0.72 + 0.28 * Math.sin(i * 0.9 + k * 0.7 - t * 0.9);
    }

    // ------------------------------------------------------------------ tsunami

    /** Wave profile as {along (in units of thickness/height), up (fraction of height)}; the crest is at index 3. */
    private static final double[][] PROFILE = {
            {0.0, 0.0}, {0.0, 0.35}, {0.0, 0.75}, {0.0, 1.0}, {0.0, 0.97}, {0.0, 0.80}, {0.0, 0.55}, {0.0, 0.25}, {0.0, 0.0}
    };
    /** Offsets along the travel direction, in blocks per unit of wave height / thickness: {perHeight, perThickness}. */
    private static final double[][] ALONG = {
            {0.45, 0.5}, {0.25, 0.5}, {0.08, 0.5}, {0.0, 0.5}, {-0.12, 0.5}, {0.0, -0.1}, {0.0, -0.5}, {-0.2, -0.5}, {-0.35, -0.5}
    };
    private static final int[][] WATER = {
            {18, 74, 128, 205}, {24, 96, 150, 195}, {40, 128, 174, 180}, {225, 240, 250, 235}, {225, 240, 250, 215},
            {50, 130, 175, 175}, {36, 110, 160, 175}, {26, 90, 140, 170}, {20, 70, 120, 120}
    };

    private static void tsunami(VertexConsumer vc, Matrix4f m, SyncPayload.Entry e, double px, double py, double pz, double t, double br) {
        double dx = e.dx();
        double dz = e.dz();
        double width = e.extra();
        double thick = e.radius();
        double height = e.height();
        if (width < 8 || height < 1) return;

        int segs = Mth.clamp((int) (width / 6.0), 16, 48);
        double half = width / 2.0;
        double bright = Math.max(0.5, br);

        for (int s = 0; s < segs; s++) {
            double u0 = -half + width * s / segs;
            double u1 = -half + width * (s + 1) / segs;
            double h0 = waveHeight(u0, half, width, height, t);
            double h1 = waveHeight(u1, half, width, height, t);
            for (int p = 0; p < PROFILE.length - 1; p++) {
                double a0 = ALONG[p][0] * height + ALONG[p][1] * thick;
                double a1 = ALONG[p + 1][0] * height + ALONG[p + 1][1] * thick;
                double y0 = PROFILE[p][1];
                double y1 = PROFILE[p + 1][1];
                double foam0 = 0.85 + 0.15 * Math.sin(u0 * 0.9 + t * 4.0);
                double foam1 = 0.85 + 0.15 * Math.sin(u1 * 0.9 + t * 4.0);
                boolean crest = p == 3 || p == 2;
                wv(vc, m, px, py, pz, dx, dz, a0, u0, y0 * h0, WATER[p], bright, crest ? foam0 : 1.0);
                wv(vc, m, px, py, pz, dx, dz, a0, u1, y0 * h1, WATER[p], bright, crest ? foam1 : 1.0);
                wv(vc, m, px, py, pz, dx, dz, a1, u1, y1 * h1, WATER[p + 1], bright, crest ? foam1 : 1.0);
                wv(vc, m, px, py, pz, dx, dz, a1, u0, y1 * h0, WATER[p + 1], bright, crest ? foam0 : 1.0);
            }
        }
    }

    /** Wave height across its width: ripples along the crest, tapering to nothing at both ends. */
    private static double waveHeight(double u, double half, double width, double height, double t) {
        double ripple = 0.88 + 0.12 * Math.sin(u * 0.21 + t * 1.5) + 0.06 * Math.sin(u * 0.53 - t * 2.1);
        double edge = Mth.clamp((half - Math.abs(u)) / (width * 0.12), 0.0, 1.0);
        return height * ripple * Math.pow(edge, 0.6);
    }

    private static void wv(VertexConsumer vc, Matrix4f m, double px, double py, double pz, double dx, double dz,
                           double along, double across, double up, int[] c, double bright, double alphaMul) {
        double x = px + dx * along - dz * across;
        double z = pz + dz * along + dx * across;
        v(vc, m, x, py + up, z, (int) (c[0] * bright), (int) (c[1] * bright), (int) (c[2] * bright), (int) (c[3] * alphaMul));
    }
}
