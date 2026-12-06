package com.wrathofnature.client;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.wrathofnature.DisasterType;
import com.wrathofnature.SyncPayload;

/**
 * Client-side copy of the disasters around the player. Pure data (no Minecraft client classes), so it is safe
 * to reference from the network handler on any side.
 */
public final class ClientState {
    public static final class Vis {
        public final SyncPayload.Entry e;
        public final long recv;

        Vis(SyncPayload.Entry e, long recv) {
            this.e = e;
            this.recv = recv;
        }
    }

    private static final long TTL_NANOS = 4_000_000_000L;
    private static final Map<Integer, Vis> ACTIVE = new HashMap<>();

    private ClientState() {}

    public static void accept(SyncPayload p) {
        long now = System.nanoTime();
        ACTIVE.clear();
        for (SyncPayload.Entry e : p.entries()) ACTIVE.put(e.id(), new Vis(e, now));
    }

    public static void clear() {
        ACTIVE.clear();
    }

    public static boolean isEmpty() {
        return ACTIVE.isEmpty();
    }

    public static List<Vis> view(long now) {
        ACTIVE.values().removeIf(v -> now - v.recv > TTL_NANOS);
        return new ArrayList<>(ACTIVE.values());
    }

    private static double ticksSince(Vis v, long now) {
        return Math.min((now - v.recv) / 50_000_000.0, 4.0);
    }

    public static double px(Vis v, long now) {
        return v.e.x() + v.e.vx() * ticksSince(v, now);
    }

    public static double pz(Vis v, long now) {
        return v.e.z() + v.e.vz() * ticksSince(v, now);
    }

    private static float clamp01(double x) {
        return (float) Math.max(0.0, Math.min(1.0, x));
    }

    /** Camera shake amplitude in degrees at the given position. */
    public static float shake(double cx, double cz, long now) {
        float best = 0f;
        for (Vis v : view(now)) {
            SyncPayload.Entry e = v.e;
            double d = Math.hypot(cx - px(v, now), cz - pz(v, now));
            float a = 0f;
            switch (DisasterType.values()[Math.max(0, Math.min(e.type(), 3))]) {
                case EARTHQUAKE -> a = (float) ((0.25 + 0.35 * e.power()) * e.extra() * Math.pow(clamp01(1.0 - d / (e.radius() * 1.15)), 1.2));
                case TORNADO -> a = (float) (0.35 * e.power() * clamp01(1.0 - d / (e.radius() * 6.0)));
                case TSUNAMI -> a = (float) ((0.2 + 0.15 * e.power()) * clamp01(1.0 - d / (e.extra() * 0.5 + 150.0)));
                default -> { }
            }
            best = Math.max(best, a);
        }
        return best;
    }

    /** {strength 0..1, r, g, b} of the fog the camera is standing in, or null when nothing is near. */
    public static float[] fog(double cx, double cz, long now) {
        float bestF = 0f;
        float[] col = null;
        for (Vis v : view(now)) {
            SyncPayload.Entry e = v.e;
            double d = Math.hypot(cx - px(v, now), cz - pz(v, now));
            float f;
            float[] c;
            switch (DisasterType.values()[Math.max(0, Math.min(e.type(), 3))]) {
                case TORNADO -> { f = clamp01(1.0 - d / (e.radius() * 16.0)); c = new float[] {0.30f, 0.28f, 0.26f}; }
                case STORM -> { f = clamp01((1.0 - d / e.radius()) * 1.4) * 0.9f; c = new float[] {0.20f, 0.23f, 0.27f}; }
                case EARTHQUAKE -> { f = clamp01(1.0 - d / (e.radius() * 1.2)) * e.extra() * 0.55f; c = new float[] {0.46f, 0.40f, 0.32f}; }
                default -> { f = clamp01(1.0 - d / (e.extra() * 0.5 + 120.0)) * 0.35f; c = new float[] {0.35f, 0.42f, 0.48f}; }
            }
            if (f > bestF) {
                bestF = f;
                col = c;
            }
        }
        if (col == null || bestF < 0.01f) return null;
        return new float[] {bestF, col[0], col[1], col[2]};
    }
}
