package io.github.profetgit.harvestsweep.spike;

import io.github.profetgit.harvestsweep.sweep.Arc;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * M2 spike, approach B (PRD 5.5): server-spawned block_display stalks, the technique Timber uses. After the sweep
 * wave breaks a crop (the wave tick runs first; this listener is registered later), the seedling is swapped for air,
 * a display with the old crop appears, tips over for FALL ticks and is killed; then the seedling grows in as a display
 * and the real block goes back. Only active with -Dharvestsweep.approach=B (test builds). Kept for the evidence.
 */
public final class DisplayStalks {
    static final int HOLD = 1, FALL = 6, GROW = 4;
    private static boolean registered;
    private static int ids;

    private static final class Job {
        final ServerLevel level;
        final BlockPos pos;
        final BlockState old;
        final float lx, lz;
        final long breakTick;
        BlockState seedling;
        long brokeAt = -1;
        final int id = ids++;
        int stage;

        Job(ServerLevel level, BlockPos pos, BlockState old, float lx, float lz, long breakTick) {
            this.level = level;
            this.pos = pos;
            this.old = old;
            this.lx = lx;
            this.lz = lz;
            this.breakTick = breakTick;
        }

        String tag() {
            return "hsd" + id;
        }
    }

    private static final List<Job> JOBS = new ArrayList<>();
    /** Dev counters. */
    public static int spawned, finished, failures;

    private DisplayStalks() {
    }

    public static void onSweep(ServerLevel level, int dir, boolean fromRight, long start, List<BlockPos> positions, int[] ticks) {
        if (!registered) {
            registered = true;
            ServerTickEvents.END_LEVEL_TICK.register(DisplayStalks::tick);
        }
        float rx = -Arc.forwardZ(dir), rz = Arc.forwardX(dir);
        float len = (float) Math.sqrt(rx * rx + rz * rz);
        float s = fromRight ? -1 : 1;
        for (int i = 0; i < positions.size(); i++) {
            BlockPos p = positions.get(i);
            JOBS.add(new Job(level, p, level.getBlockState(p), rx / len * s, rz / len * s, start + ticks[i]));
        }
    }

    private static String num(double d) {
        return String.format(Locale.ROOT, "%.4f", d);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static String stateNbt(BlockState st) {
        StringBuilder sb = new StringBuilder("\"" + net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(st.getBlock()));
        if (!st.getProperties().isEmpty()) {
            sb.append('[');
            boolean first = true;
            for (net.minecraft.world.level.block.state.properties.Property p : st.getProperties()) {
                if (!first) sb.append(',');
                first = false;
                sb.append(p.getName()).append('=').append(p.getName((Comparable) st.getValue(p)));
            }
            sb.append(']');
        }
        return sb.append('"').toString();
    }

    private static void run(ServerLevel l, String c) {
        var s = l.getServer();
        String full = "execute in " + l.dimension().identifier() + " run " + c;
        try {
            s.getCommands().getDispatcher().execute(full, s.createCommandSourceStack().withSuppressedOutput());
        } catch (com.mojang.brigadier.exceptions.CommandSyntaxException e) {
            if (failures++ < 3) io.github.profetgit.harvestsweep.HarvestSweep.LOG.warn("DisplayStalks command failed: {} <- {}", e.getMessage(), full);
        }
    }

    private static String transform(float angle, float lx, float lz, float drop, float scale) {
        Quaternionf q = new Quaternionf().rotationAxis(angle, -lz, 0, lx);
        Vector3f p = new Vector3f(0.5f, 0, 0.5f);
        Vector3f rot = new Vector3f(p).mul(scale).rotate(q);
        float tx = 0.5f - rot.x, ty = -drop - rot.y, tz = 0.5f - rot.z;
        return "{translation:[" + num(tx) + "f," + num(ty) + "f," + num(tz) + "f],left_rotation:[" + num(q.x) + "f," + num(q.y) + "f," + num(q.z) + "f," + num(q.w)
            + "f],scale:[" + num(scale) + "f," + num(scale) + "f," + num(scale) + "f],right_rotation:[0f,0f,0f,1f]}";
    }

    private static void spawn(Job j, BlockState st, String transformation) {
        run(j.level, "summon minecraft:block_display " + (j.pos.getX()) + " " + j.pos.getY() + " " + j.pos.getZ() + " {Tags:[\"" + j.tag() + "\"],block_state:" + stateNbt(st)
            + ",interpolation_duration:0,transformation:" + transformation + "}");
    }

    private static void animate(Job j, int ticks, String transformation) {
        run(j.level, "data merge entity @e[type=minecraft:block_display,tag=" + j.tag() + ",limit=1] {start_interpolation:0,interpolation_duration:" + ticks + ",transformation:" + transformation + "}");
    }

    private static void kill(Job j) {
        run(j.level, "kill @e[type=minecraft:block_display,tag=" + j.tag() + "]");
    }

    private static void tick(ServerLevel level) {
        if (JOBS.isEmpty()) return;
        long now = level.getGameTime();
        Iterator<Job> it = JOBS.iterator();
        while (it.hasNext()) {
            Job j = it.next();
            if (j.level != level) continue;
            if (j.brokeAt < 0) {
                if (now < j.breakTick) continue;
                BlockState cur = level.getBlockState(j.pos);
                if (cur == j.old) {
                    if (now > j.breakTick + 30) it.remove();
                    continue;
                }
                j.seedling = cur;
                j.brokeAt = now;
                level.setBlock(j.pos, Blocks.AIR.defaultBlockState(), 2);
                spawn(j, j.old, transform(0, j.lx, j.lz, 0, 1));
                spawned++;
                continue;
            }
            long t = now - j.brokeAt;
            if (t == HOLD) animate(j, 3, transform((float) Math.toRadians(82 * 0.25), j.lx, j.lz, 0.18f * 0.25f, 1));
            else if (t == HOLD + 3) animate(j, 3, transform((float) Math.toRadians(82), j.lx, j.lz, 0.18f, 0.001f));
            else if (t == HOLD + FALL + 1) {
                kill(j);
                if (!j.seedling.isAir()) {
                    spawn(j, j.seedling, transform(0, j.lx, j.lz, 0, 0.3f));
                    j.stage = 1;
                } else {
                    j.stage = 2;
                }
            } else if (t == HOLD + FALL + 2 && j.stage == 1) animate(j, GROW, transform(0, j.lx, j.lz, 0, 1));
            else if (t >= HOLD + FALL + GROW + 3 || (j.stage == 2 && t > HOLD + FALL + 2)) {
                level.setBlock(j.pos, j.seedling, 2);
                if (j.stage == 1) kill(j);
                finished++;
                it.remove();
            }
        }
    }
}
