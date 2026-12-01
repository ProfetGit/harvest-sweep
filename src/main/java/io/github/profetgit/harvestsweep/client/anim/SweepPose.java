package io.github.profetgit.harvestsweep.client.anim;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import org.joml.Quaternionf;

/**
 * The first-person hoe sweep (PRD 5.6), a pure function of the tick since the swing started. The hand swings on an arc
 * about the shoulder (yaw) while the hoe tips its blade down into the crops (pitch), so the blade travels across the view
 * at crop height: wind back to the hand's own side with the blade
 * already lowered (so the approach to the crops is sideways, never a stab), cross the first column at the server's contact tick (0.4 S), keep
 * cutting at an even speed until the last column (0.7 S), overshoot a little, then drop under the view and rise
 * back into the rest pose one tick after the swing (the pose stays active for swing + 2 ticks). Keys are joined by
 * cubic Hermite segments, so the speed never jumps. Values are in the item-arm space vanilla uses after its rest
 * transform; tau = 0 and the end are exactly the rest pose. Yaw is negative toward the far side (left for a right hand); positive swings the hand back past the camera.
 */
public final class SweepPose {
    /** Pose values: dx, dy, dz, yaw (about the shoulder), pitch (about the grip, negative tips the head forward), roll. */
    public static final int N = 6;
    // keyed poses for a hand on the right; the left hand mirrors x, yaw and roll
    static final float[] REST = {0, 0, 0, 0, 0, 0};
    static final float[] WIND = {0.02f, -0.04f, -0.08f, 4f, -44f, -7f};
    static final float[] CONTACT = {0.0f, -0.06f, -0.08f, 0f, -44f, -6f};
    static final float[] END = {-0.02f, -0.10f, -0.08f, -37f, -42f, 10f};
    static final float[] OVER = {-0.02f, -0.06f, -0.04f, -44f, -30f, 16f};
    /** The way back passes under the view (like a re-equip), not back across the crops. */
    static final float[] DIP = {0.0f, -0.62f, 0.0f, -16f, -20f, 8f};
    /** The shoulder the hand swings about, relative to the hand. */
    static final float PX = -0.05f, PY = 0.2f, PZ = 1.4f;
    /** How much of the arc's yaw the item turns back at the grip (keeps the hoe's face toward the view). */
    static final float FACE = 0.7f, FACE_FULL = 24f;

    private SweepPose() {
    }

    private static final Quaternionf Q = new Quaternionf();

    /** Writes the pose at tick {@code tau} of a swing of {@code swing} ticks whose blade touches the first crop at tick {@code contact}. */
    public static void at(float tau, float swing, float contact, float[] out) {
        float t1 = Math.max(0.2f, Math.min(0.3f * swing, contact - 0.6f));
        float t2 = Math.max(contact, t1 + 0.15f);
        float t3 = Math.max(0.7f * swing, t2 + 0.3f);
        float t4 = t3 + Math.max(0.3f, 0.15f * swing);
        float t5 = Math.max(swing + 1f, t4 + 0.8f);
        float tm = (t4 + t5) * 0.5f;
        if (tau <= 0f || tau >= t5) {
            System.arraycopy(REST, 0, out, 0, N);
            return;
        }
        for (int i = 0; i < N; i++) {
            // the blade cuts at an even speed from contact to the last column
            float vs = (END[i] - CONTACT[i]) / (t3 - t2);
            float v;
            if (tau < t1) v = hermite(tau, 0f, t1, REST[i], 0f, WIND[i], 0f);
            else if (tau < t2) v = hermite(tau, t1, t2, WIND[i], 0f, CONTACT[i], vs);
            else if (tau < t3) v = hermite(tau, t2, t3, CONTACT[i], vs, END[i], vs);
            else if (tau < t4) v = hermite(tau, t3, t4, END[i], vs, OVER[i], 0f);
            else if (tau < tm) v = hermite(tau, t4, tm, OVER[i], 0f, DIP[i], (REST[i] - OVER[i]) / (t5 - t4));
            else v = hermite(tau, tm, t5, DIP[i], (REST[i] - OVER[i]) / (t5 - t4), REST[i], 0f);
            out[i] = v;
        }
    }

    /** Cubic Hermite between (a, pa, va) and (b, pb, vb), velocities per tick. */
    static float hermite(float t, float a, float b, float pa, float va, float pb, float vb) {
        float h = b - a, s = (t - a) / h, s2 = s * s, s3 = s2 * s;
        return (2 * s3 - 3 * s2 + 1) * pa + (s3 - 2 * s2 + s) * h * va + (-2 * s3 + 3 * s2) * pb + (s3 - s2) * h * vb;
    }

    /** From 1.21.9 to 26.1.2 the hands renderer draws what was submitted before it returns, so a cancel has to do that itself. */
    public static void flushHands() {
        //? if >=1.21.9 <26.2 {
        /*net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getInstance();
        mc.gameRenderer.getFeatureRenderDispatcher().renderAllFeatures();
        mc.renderBuffers().bufferSource().endBatch();
        *///?}
    }

    /** Applies pose values to a pose stack already at the vanilla rest transform of the hand. */
    public static void apply(PoseStack ps, int invert, float[] v) {
        // the arc about the shoulder would bring the hand toward the camera by PZ (1 - cos yaw): pushed back out, so the
        // blade travels on a flat line across the view instead of swinging into the lens at the far end
        float yawR = (float) Math.toRadians(v[3]);
        ps.translate(invert * v[0], v[1], v[2] - PZ * (1f - (float) Math.cos(yawR)));
        if (v[3] != 0f) {
            ps.rotateAround(Q.rotationY((float) Math.toRadians(-invert * v[3])), invert * PX, PY, PZ);
            // the flat item sprite would turn edge-on at the far end of the arc: turn it back toward the view at the grip
            // eased in from the middle (quadratic in yaw), so it adds no forward motion around contact
            float k = Math.min(1f, Math.abs(v[3]) / FACE_FULL);
            ps.rotateDegrees(Axis.YP, -invert * v[3] * FACE * k);
        }
        ps.rotateDegrees(Axis.XP, v[4]);
        ps.rotateDegrees(Axis.ZP, invert * v[5]);
    }
}
