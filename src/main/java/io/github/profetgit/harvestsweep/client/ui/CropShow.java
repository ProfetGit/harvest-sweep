package io.github.profetgit.harvestsweep.client.ui;

import io.github.profetgit.harvestsweep.client.anim.Curves;
import java.util.Random;
import net.minecraft.resources.Identifier;

/** One preview crop's whole story: ripe, harvested in the chosen style (or as vanilla does it), replanted, grown again. */
final class CropShow {
    static final float MS = 50;
    /** The loop: ripe again from GROW_BACK on, so it closes without a cut. */
    static final float PERIOD = 3200, GROW_BACK = 2300, RIPE_AGAIN = 2900;

    private static final Identifier[] STAGES = new Identifier[8];

    static {
        for (int i = 0; i < 8; i++) STAGES[i] = FieldStage.block("wheat_stage" + i);
    }

    private final float[] pose = new float[4];

    /**
     * Queues the crop at (x, z) at loop time {@code now} (ms), harvested at {@code at} ms (never if negative).
     * {@code style}: "pop", "cut" or "off" (vanilla: the block just becomes a seedling).
     */
    void crop(FieldStage f, double x, double z, float now, float at, String style, float strength, long seed) {
        if (at < 0 || now < at) {
            f.crop(STAGES[7], x, z, 1, 1, 0, 0, 0, 0, 0, 0);
            return;
        }
        if (now >= GROW_BACK) {
            float k = Math.min(1f, (now - GROW_BACK) / (RIPE_AGAIN - GROW_BACK));
            int stage = Math.min(7, (int) (k * 8));
            float within = k >= 1 ? 1 : k * 8 - (int) (k * 8);
            float bump = k >= 1 ? 1f : 0.9f + 0.1f * Curves.easeOutBack(within);
            f.crop(STAGES[stage], x, z, bump, bump, 0, 0, 0, 0, 0, 0);
            return;
        }
        Random r = new Random(seed);
        float t = (now - at) / MS;
        if (style.equals("off")) {
            f.crop(STAGES[0], x, z, 1, 1, 0, 0, 0, 0, 0, 0);
            return;
        }
        float delay = r.nextFloat() * 0.6f;
        float spin = (float) Math.toRadians((r.nextFloat() - 0.5f) * 40f);
        float tp = Math.max(0f, t - delay);
        boolean pop = style.equals("pop");
        float growStart = delay + (pop ? Curves.POP_GROW_START : Curves.CUT_END - Curves.GROW_OVERLAP);
        if (t >= growStart) {
            float s = 0.25f + 0.75f * Curves.easeOutBack(Math.min(1f, (t - growStart) / Curves.GROW));
            f.crop(STAGES[0], x, z, s, s, 0, 0, 0, 0, 0, 0);
        }
        if (pop) {
            if (tp < Curves.POP_END) {
                Curves.pop(tp, strength, pose);
                f.crop(STAGES[7], x, z, pose[0], pose[0], pose[1], spin * Curves.smooth((tp - Curves.DIP_T) / Curves.BURST_T), 0, 0, 0, 0);
            }
            return;
        }
        float stub = Curves.STUB;
        if (t >= growStart) stub *= 1f - Curves.smooth((t - growStart) / (Curves.GROW * 0.75f));
        f.crop(STAGES[7], x, z, 1, stub, 0, 0, 0, 0, 0, 0);
        if (tp < Curves.CUT_END) {
            Curves.cut(tp, 0.75f + r.nextFloat() * 0.5f, pose);
            float sc = pose[3];
            // the same fall direction rule as in the world: along the blade, a little away
            f.crop(STAGES[7], x, z, sc, sc * (1f - Curves.STUB), Curves.STUB + pose[2], spin, pose[0], -0.93f, -0.37f, pose[1]);
        }
    }

    /** The crop's flying bits, drawn after the crops: the pop's ring, the cut's chaff, or vanilla's five block bits. */
    void bits(FieldStage f, double x, double z, float now, float at, String style, float strength, long seed) {
        if (at < 0 || now < at) return;
        boolean pop = style.equals("pop"), off = style.equals("off");
        Random r = new Random(seed * 31 + 7);
        float delay = off ? 0 : new Random(seed).nextFloat() * 0.6f;
        float t = (now - at) / MS - delay - (pop ? Curves.BURST_T : 0);
        if (t < 0 || t > 14) return;
        // the pop: a puff and a quick ring of small crumbs, gone in under half a second
        if (pop) f.puff(x, 0.75 + 0.35 * strength, z, t / 7f);
        int n = pop ? 8 : off ? 5 : 3;
        double turn = r.nextDouble() * Math.PI * 2;
        for (int i = 0; i < n; i++) {
            double px, py, pz, vx, vy, vz;
            if (pop) {
                double a = turn + i * Math.PI * 2 / n, out = (0.08 + r.nextDouble() * 0.04) * strength;
                px = x + Math.cos(a) * 0.15;
                py = 0.75 + 0.35 * strength + (r.nextDouble() - 0.5) * 0.25;
                pz = z + Math.sin(a) * 0.15;
                vx = Math.cos(a) * out;
                vy = 0.09 + r.nextDouble() * 0.06;
                vz = Math.sin(a) * out;
            } else {
                px = x + (r.nextDouble() - 0.5) * 0.5;
                py = off ? 0.2 + r.nextDouble() * 0.5 : Curves.STUB + 0.1 + r.nextDouble() * 0.6;
                pz = z + (r.nextDouble() - 0.5) * 0.5;
                double v = 0.08 + r.nextDouble() * 0.08;
                vx = off ? (r.nextDouble() - 0.5) * 0.12 : -0.93 * v;
                vy = 0.06 + r.nextDouble() * 0.06;
                vz = off ? (r.nextDouble() - 0.5) * 0.12 : -0.37 * v;
            }
            float life = pop ? 6 + r.nextInt(4) : 7 + r.nextInt(6);
            if (t >= life) continue;
            for (int k = 0; k < (int) t; k++) {
                vy -= 0.04;
                px += vx;
                py = Math.max(0, py + vy);
                pz += vz;
                vx *= 0.9;
                vy *= 0.98;
                vz *= 0.9;
            }
            double part = t - (int) t;
            px += vx * part;
            py = Math.max(0, py + (vy - 0.04) * part);
            pz += vz * part;
            f.bit(STAGES[7], px, py, pz, pop ? 3f + r.nextFloat() * 1.2f : 3.6f + r.nextFloat() * 1.8f, 4 + r.nextInt(8), 8 + r.nextInt(4), (life - t) / 3f);
        }
    }
}
