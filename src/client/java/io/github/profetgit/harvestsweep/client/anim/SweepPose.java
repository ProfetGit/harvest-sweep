package io.github.profetgit.harvestsweep.client.anim;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.util.Mth;

/**
 * The first-person hoe sweep (PRD 5.6), a pure function of the tick since the swing started. Offsets are in the
 * item-arm space vanilla uses after its rest transform, so tau = S (or 0) is exactly the rest pose. Timeline in ticks of
 * a swing S ticks long: windup 0..0.3 S (hand draws back to its own side and up), approach to contact at the server's
 * contact tick (0.4 S), a hand-only hold of one tick (a hit stop of the hand, never the camera), the strike across the
 * view to the far side at 0.7 S, then recovery to rest. Sideways is x, forward is -z.
 */
public final class SweepPose {
    // keyed offsets for a hand on the right; the left hand mirrors x, yaw and roll
    static final float X_WIND = 0.05f, X_CONTACT = -0.22f, X_END = -0.95f;
    static final float Y_WIND = 0.04f, Y_CONTACT = 0.02f, Y_END = 0.0f;
    static final float Z_WIND = 0.03f, Z_CONTACT = 0.02f, Z_END = -0.05f;
    static final float YAW_WIND = -4f, YAW_CONTACT = 0f, YAW_END = 4f;
    static final float ROLL_WIND = -8f, ROLL_CONTACT = -2f, ROLL_END = 6f;
    static final float PITCH_WIND = 3f, PITCH_CONTACT = 0f, PITCH_END = -3f;

    private SweepPose() {
    }

    /** Pose values: x, y, z, yaw, roll, pitch. */
    public static final int N = 6;

    public static float hold(float swing) {
        return Math.min(1f, swing / 6f);
    }

    private static float smooth(float x) {
        x = Mth.clamp(x, 0f, 1f);
        return x * x * (3f - 2f * x);
    }

    private static float easeIn(float x) {
        x = Mth.clamp(x, 0f, 1f);
        return x * x * x;
    }

    private static float easeOut(float x) {
        x = Mth.clamp(x, 0f, 1f);
        return 1f - (1f - x) * (1f - x) * (1f - x);
    }

    private static void mix(float[] out, float[] a, float[] b, float k) {
        for (int i = 0; i < N; i++) out[i] = a[i] + (b[i] - a[i]) * k;
    }

    private static final float[] REST = {0, 0, 0, 0, 0, 0};
    private static final float[] WIND = {X_WIND, Y_WIND, Z_WIND, YAW_WIND, ROLL_WIND, PITCH_WIND};
    private static final float[] CONTACT = {X_CONTACT, Y_CONTACT, Z_CONTACT, YAW_CONTACT, ROLL_CONTACT, PITCH_CONTACT};
    private static final float[] END = {X_END, Y_END, Z_END, YAW_END, ROLL_END, PITCH_END};

    /** Writes the pose at tick {@code tau} of a swing of {@code swing} ticks whose blade touches the first crop at tick {@code contact}. */
    public static void at(float tau, float swing, float contact, float[] out) {
        float hold = hold(swing);
        float windEnd = Math.min(0.3f * swing, contact - 0.4f);
        windEnd = Math.max(windEnd, 0.2f);
        float strikeEnd = Math.max(contact + hold + 0.4f, 0.7f * swing);
        strikeEnd = Math.min(strikeEnd, swing - 0.3f);
        if (tau <= 0f) {
            mix(out, REST, REST, 0);
        } else if (tau < windEnd) {
            mix(out, REST, WIND, smooth(tau / windEnd));
        } else if (tau < contact) {
            mix(out, WIND, CONTACT, easeIn((tau - windEnd) / Math.max(0.2f, contact - windEnd)));
        } else if (tau < contact + hold) {
            mix(out, CONTACT, CONTACT, 0);
        } else if (tau < strikeEnd) {
            mix(out, CONTACT, END, easeOut((tau - contact - hold) / Math.max(0.2f, strikeEnd - contact - hold)));
        } else if (tau < swing) {
            mix(out, END, REST, smooth((tau - strikeEnd) / Math.max(0.2f, swing - strikeEnd)));
        } else {
            mix(out, REST, REST, 0);
        }
    }

    /** Applies pose values to a pose stack already at the vanilla rest transform of the hand. */
    public static void apply(PoseStack ps, int invert, float[] v) {
        ps.translate(invert * v[0], v[1], v[2]);
        ps.rotateDegrees(Axis.YP, invert * v[3]);
        ps.rotateDegrees(Axis.ZP, invert * v[4]);
        ps.rotateDegrees(Axis.XP, v[5]);
    }
}
