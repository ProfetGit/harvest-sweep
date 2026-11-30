package io.github.profetgit.harvestsweep.client.anim;

import java.util.ArrayList;
import java.util.List;

/**
 * The motion of a harvested crop as pure functions of the ticks since its cut, shared by the world renderer
 * ({@link Stalks}) and the settings previews.
 */
public final class Curves {
    public static final float GROW = 4f, HANDOFF = 2f;
    /** Cut: stubble height, how far the piece slides along the blade, the lying base height; ticks of the phases after landing. */
    public static final float STUB = 0.16f, SLIDE = 0.32f, LAND_Y = 0.08f, SETTLE = 2.5f, LIE = 0.5f, SINK = 2f, GROW_OVERLAP = 1.5f;
    public static final float LAND = (float) Math.toRadians(84), BOUNCE = (float) Math.toRadians(9);
    private static final float TOPPLE_STEP = 0.05f;
    private static final float[] TOPPLE;
    private static final float LAND_T;
    /** Ticks from the cut until the cut piece is gone (without the per-stalk delay). */
    public static final float CUT_END;

    static {
        // theta'' = K sin(theta) + a little constant push, from the blade's kick w0; tabulated until it lies on the ground
        float k = 0.15f, w = 0.2f, th = 0f, dt = 0.005f, t = 0f;
        List<Float> tab = new ArrayList<>();
        tab.add(0f);
        float next = TOPPLE_STEP;
        while (th < LAND) {
            w += (k * (float) Math.sin(th) + 0.02f) * dt;
            th += w * dt;
            t += dt;
            if (t >= next) {
                tab.add(Math.min(th, LAND));
                next += TOPPLE_STEP;
            }
        }
        tab.add(LAND);
        TOPPLE = new float[tab.size()];
        for (int i = 0; i < TOPPLE.length; i++) TOPPLE[i] = tab.get(i);
        LAND_T = t;
        CUT_END = LAND_T + SETTLE + LIE + SINK;
    }

    /** Pop: ticks to the bottom of the dip, to the top of the jump (the burst), and until the piece is gone. */
    public static final float DIP_T = 1.2f, BURST_T = 3.4f, POP_END = 5.6f;
    /** Berries: ticks to the bottom of the squeeze, to the top of the bounce, and until the bush is still. */
    public static final float BUSH_DIP = 2.0f, BUSH_UP = 4.5f, BUSH_END = 9.0f;

    /** A picked bush: squeezed, springs past its size and settles. One scale for every axis. */
    public static float bush(float t, float strength) {
        float dip = Math.min(0.15f, 0.15f * strength), swell = Math.min(0.15f, 0.15f * strength);
        if (t <= 0f || t >= BUSH_END) return 1f;
        if (t < BUSH_DIP) return 1f - dip * easeOut(t / BUSH_DIP);
        if (t < BUSH_UP) return lerp(1f - dip, 1f + swell, easeOut((t - BUSH_DIP) / (BUSH_UP - BUSH_DIP)));
        return lerp(1f + swell, 1f, smooth((t - BUSH_UP) / (BUSH_END - BUSH_UP)));
    }

    /** How far (radians) a picked plant swings from the blade's blow, dying away; 0 again at {@link #BUSH_END}. */
    public static float sway(float t, float strength) {
        if (t <= 0f || t >= BUSH_END) return 0f;
        float k = 1f - t / BUSH_END;
        return (float) Math.sin(t / BUSH_END * Math.PI * 3.0) * k * Math.min(1.3f, strength);
    }

    /** The seedling starts growing this many ticks after the cut. */
    public static final float POP_GROW_START = 3.0f;

    private Curves() {
    }

    public static float smooth(float x) {
        x = Math.max(0, Math.min(1, x));
        return x * x * (3 - 2 * x);
    }

    public static float easeOutBack(float x) {
        x = Math.max(0, Math.min(1, x));
        float c1 = 1.4f, c3 = c1 + 1f;
        return 1f + c3 * (x - 1) * (x - 1) * (x - 1) + c1 * (x - 1) * (x - 1);
    }

    private static float easeOut(float x) {
        x = Math.max(0, Math.min(1, x));
        return 1f - (1 - x) * (1 - x) * (1 - x);
    }

    private static float lerp(float a, float b, float t) {
        return a + (b - a) * t;
    }

    /**
     * The popping crop {@code t} ticks after the cut: ducks into the soil, jumps while swelling a little, then bursts,
     * shrinking about its middle. Writes {scale, rise in blocks}; scale 0 = gone. One scale for every axis, so the
     * crop's pixels stay square.
     */
    public static void pop(float t, float strength, float[] out) {
        pop(t, strength, 1, out);
    }

    /** The same pop for a column {@code height} blocks tall, moving as one piece. */
    public static void pop(float t, float strength, int height, float[] out) {
        float dip = Math.min(0.15f, 0.12f * strength), swell = Math.min(0.15f, 0.12f * strength), rise = 0.6f * strength;
        float scale, up;
        if (t <= 0f) {
            scale = 1f;
            up = 0f;
        } else if (t < DIP_T) {
            float u = easeOut(t / DIP_T);
            scale = 1f - dip * u;
            up = -0.08f * strength * u;
        } else if (t < BURST_T) {
            float u = (t - DIP_T) / (BURST_T - DIP_T);
            scale = lerp(1f - dip, 1f + swell, easeOut(u));
            up = lerp(-0.08f * strength, rise, easeOut(u));
        } else if (t < POP_END) {
            float u = (t - BURST_T) / (POP_END - BURST_T);
            float full = 1f + swell;
            scale = full * (1f - u * u);
            // shrinks toward its own middle, not toward its base, still drifting up
            up = rise + 0.15f * strength * u + (full - scale) * (0.4f + 0.15f * (height - 1));
        } else {
            scale = up = 0f;
        }
        out[0] = scale;
        out[1] = up;
    }

    /** Topple angle at {@code t} ticks after the cut: the blade's kick, then gravity about the base, one bounce, settled. */
    public static float topple(float t) {
        if (t <= 0f) return 0f;
        if (t < LAND_T) {
            float f = t / TOPPLE_STEP;
            int i = (int) f;
            return TOPPLE[i] + (TOPPLE[i + 1] - TOPPLE[i]) * (f - i);
        }
        float u = (t - LAND_T) / SETTLE;
        if (u >= 1f) return LAND;
        // rebound off the ground: up a few degrees, back down, a smaller second tap
        float b = (float) Math.sin(Math.PI * Math.min(1f, u * 1.55f)) * BOUNCE;
        if (u * 1.55f > 1f) b = (float) Math.sin(Math.PI * (u * 1.55f - 1f) / 0.55f) * BOUNCE * 0.25f;
        return LAND - b;
    }

    /**
     * The cut piece {@code t} ticks after the cut: kicked along the blade, topples from its cut, bounces once, settles
     * and sinks away. Writes {lean radians, slide blocks, lift above the cut in blocks, scale}.
     */
    public static void cut(float t, float slideMul, float[] out) {
        float base;
        if (t < LAND_T) base = STUB + (LAND_Y - STUB) * smooth(t / LAND_T) + 0.05f * (float) Math.sin(Math.PI * Math.min(1f, t / LAND_T));
        else base = LAND_Y;
        float sink = 0f, sc = 1f;
        float sinkStart = LAND_T + SETTLE + LIE;
        if (t > sinkStart) {
            float k = Math.min(1f, (t - sinkStart) / SINK);
            float e = k * k;
            sink = 0.3f * e;
            sc = 1f - e;
        }
        out[0] = topple(t);
        out[1] = SLIDE * slideMul * (1f - (float) Math.exp(-t / 1.6f));
        out[2] = base - sink - STUB;
        out[3] = sc;
    }
}
