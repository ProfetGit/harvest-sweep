package io.github.profetgit.harvestsweep.client.anim;

import java.util.ArrayList;
import java.util.List;

/** Dev probe for the tests: CPU time of each client frame (runTick) while recording, split by whether stalks were drawn. Idle outside the tests. */
public final class FrameProbe {
    public static final List<Long> WITH = new ArrayList<>(), WITHOUT = new ArrayList<>();
    public static boolean recording;
    private static long t0;

    private FrameProbe() {
    }

    public static void start() {
        if (recording) t0 = System.nanoTime();
    }

    public static void end() {
        if (!recording) return;
        long dt = System.nanoTime() - t0;
        List<Long> l = Stalks.drawn > 0 ? WITH : WITHOUT;
        if (l.size() < 20000) l.add(dt);
    }

    public static void begin() {
        WITH.clear();
        WITHOUT.clear();
        recording = true;
    }

    public static void stop() {
        recording = false;
    }

    public static double medianMs(List<Long> l) {
        if (l.isEmpty()) return 0;
        List<Long> c = new ArrayList<>(l);
        c.sort(null);
        return c.get(c.size() / 2) / 1e6;
    }
}
