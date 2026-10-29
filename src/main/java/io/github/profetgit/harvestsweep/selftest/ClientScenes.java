package io.github.profetgit.harvestsweep.selftest;

import com.mojang.blaze3d.vertex.PoseStack;
import io.github.profetgit.harvestsweep.client.Synced;
import io.github.profetgit.harvestsweep.client.anim.FrameProbe;
import io.github.profetgit.harvestsweep.client.anim.Stalks;
import io.github.profetgit.harvestsweep.client.anim.SweepPose;
import io.github.profetgit.harvestsweep.client.anim.Sweeper;
import io.github.profetgit.harvestsweep.sweep.Arc;
import io.github.profetgit.harvestsweep.sweep.Hook;
import io.github.profetgit.harvestsweep.sweep.Sweeps;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/** Scenes that need the real client's eyes (M2-M3): stalks, beat, and the mp-modded client script. Appended to the script by {@link Scenarios#build()}. */
final class ClientScenes {
    private static final int Y = Scenarios.Y;
    private static final BlockPos CLICK = new BlockPos(0, Y + 1, 1);
    private static final AABB ALL = new AABB(-20, Y - 2, -10, 20, Y + 8, 30);

    private ClientScenes() {}

    static void append(Script s, String only) {
        List<String> want = Arrays.asList(only.split(","));
        for (String name : List.of("stalks", "beat")) {
            if (!(only.equals("all") || want.contains(name))) continue;
            switch (name) {
                case "stalks" -> stalks(s);
                case "beat" -> beat(s);
                default -> {
                }
            }
        }
    }

    private static void arm(ServerPlayer p, ServerLevel l) {
        io.github.profetgit.harvestsweep.Config c = io.github.profetgit.harvestsweep.Config.get(), d = new io.github.profetgit.harvestsweep.Config();
        c.width = d.width.clone();
        c.depth = d.depth.clone();
        c.yRange = d.yRange;
        c.cooldownTicks = d.cooldownTicks;
        c.maxCropsPerSweep = d.maxCropsPerSweep;
        c.arcOrigin = d.arcOrigin;
        c.strikeStart = d.strikeStart;
        c.strikeEnd = d.strikeEnd;
        c.sweep = c.single = true;
        p.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
        Scenarios.clean(l);
        p.connection.teleport(0.5, Y + 1, -2.2, 0, 26);
        p.getInventory().clearContent();
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.NETHERITE_HOE));
        Sweeps.clearCooldown(p);
    }

    private static boolean click(Minecraft mc) {
        try {
            var m = Minecraft.class.getDeclaredMethod("startUseItem");
            m.setAccessible(true);
            m.invoke(mc);
            return true;
        } catch (ReflectiveOperationException e) {
            SelfTest.record("click_method", false, e.toString());
            return false;
        }
    }

    private static void aim(Minecraft mc, BlockPos at) {
        Vec3 eye = mc.player.getEyePosition();
        Vec3 t = Vec3.atCenterOf(at).add(0, 0.2, 0);
        double dx = t.x - eye.x, dy = t.y - eye.y, dz = t.z - eye.z;
        mc.player.setYRot((float) Math.toDegrees(Math.atan2(-dx, dz)));
        mc.player.setXRot((float) -Math.toDegrees(Math.atan2(dy, Math.hypot(dx, dz))));
    }

    private static void say(Minecraft mc, String command) {
        mc.player.connection.sendCommand(command);
    }

    private static void resetProbes() {
        Stalks.started = Stalks.finished = Stalks.drawFrames = Stalks.seedlingViolations = Stalks.maxDrawn = 0;
        Stalks.drawNanos = 0;
        Stalks.firstStartTick = Stalks.lastFinishTick = -1;
        Stalks.START_TICKS.clear();
        Stalks.FRAME_NANOS.clear();
        Sweeper.clicks = Sweeper.predictedSweeps = Sweeper.confirmedCells = Sweeper.revertedCells = 0;
        Sweeper.lastClickTick = Sweeper.lastContactTick = Sweeper.lastFirstStalkTick = -1;
    }

    // ---------------------------------------------------------------------------------------------------- stalks

    /** Three netherite sweeps of a ripe wheat field at golden hour, every rendered frame saved for wb img flicker. */
    private static void stalks(Script s) {
        String approach = Stalks.APPROACH;
        s.server(srv -> {
            Scenarios.cmd(srv, "time set 11500");
            arm(Scenarios.player(srv), srv.overworld());
            Scenarios.ripeField(srv.overworld(), Scenarios.ripeWheat());
        }).waitTicks(60);
        for (int i = -1; i < 3; i++) {
            int n = i;
            boolean warm = i < 0;
            s.run(mc -> {
                FrameProbe.begin();
                resetProbes();
            });
            if (!warm) s.capture("stalks_" + approach + "_" + n, 150);
            s.server(srv -> {
                ServerPlayer p = Scenarios.player(srv);
                Sweeps.clearCooldown(p);
                Hook.decide(p, srv.overworld(), CLICK);
            }).waitTicks(3).server(srv -> {
                if (approach.equals("B")) {
                    int d = srv.overworld().getEntities(net.minecraft.world.entity.EntityTypes.BLOCK_DISPLAY, ALL, e -> true).size();
                    SelfTest.record("stalks/B/" + n + "/displays_alive_at_3_ticks", d >= 10, d + " block_display entities, spawned " + io.github.profetgit.harvestsweep.spike.DisplayStalks.spawned
                        + ", command failures " + io.github.profetgit.harvestsweep.spike.DisplayStalks.failures);
                }
            }).each(47, mc -> mc.particleEngine.clearParticles());
            if (warm) {
                s.server(srv -> Scenarios.ripeField(srv.overworld(), Scenarios.ripeWheat())).waitTicks(20);
                continue;
            }
            s.check("stalks/" + approach + "/" + n + "/count", mc -> {
                FrameProbe.stop();
                SelfTest.record("stalks/" + approach + "/" + n + "/frame_ms_detail", true, String.format("median frame CPU %.3f ms with stalks (%d frames), %.3f ms without (%d frames)",
                    FrameProbe.medianMs(FrameProbe.WITH), FrameProbe.WITH.size(), FrameProbe.medianMs(FrameProbe.WITHOUT), FrameProbe.WITHOUT.size()));
                if (approach.equals("B")) return null;
                return Stalks.started >= 10 && Stalks.finished == Stalks.started && Stalks.live() == 0 ? null
                    : "started " + Stalks.started + " finished " + Stalks.finished + " live " + Stalks.live() + " payload cells " + Stalks.lastPayloadCells;
            });
            s.check("stalks/" + approach + "/" + n + "/no_seedling_under_stalk", mc -> approach.equals("B") || Stalks.seedlingViolations == 0 ? null
                : Stalks.seedlingViolations + " draws with a block under a falling stalk");
            s.check("stalks/" + approach + "/" + n + "/submit_ms", mc -> {
                if (approach.equals("B") || Stalks.FRAME_NANOS.isEmpty()) return null;
                List<Long> f = new ArrayList<>(Stalks.FRAME_NANOS);
                f.sort(null);
                double med = f.get(f.size() / 2) / 1e6, p95 = f.get((int) (f.size() * 0.95)) / 1e6;
                SelfTest.record("stalks/" + approach + "/" + n + "/submit_ms_detail", true,
                    String.format("%d frames drew stalks, max %d at once, submit median %.3f ms p95 %.3f ms max %.3f ms", f.size(), Stalks.maxDrawn, med, p95, f.get(f.size() - 1) / 1e6));
                return p95 <= 0.5 ? null : String.format("submit p95 %.3f ms over 0.5", p95);
            });
            s.server(srv -> Scenarios.ripeField(srv.overworld(), Scenarios.ripeWheat())).waitTicks(20);
        }
    }

    // ---------------------------------------------------------------------------------------------------- beat

    /** The hoe head's velocity at contact in the view's own axes: sideways against forward, from the pose function the renderer uses. */
    static double sidewaysOverForward(float swing, float contact) {
        double worst = Double.MAX_VALUE;
        for (Vector3f point : new Vector3f[] {new Vector3f(0.0f, 0.35f, 0f), new Vector3f(0.0f, -0.1f, 0f), new Vector3f(0.2f, 0.3f, 0f)}) {
            Vector3f a = at(swing, contact, contact - 0.09f, point), b = at(swing, contact, contact - 0.01f, point);
            double vx = Math.abs(b.x - a.x), vz = Math.abs(b.z - a.z);
            worst = Math.min(worst, vx / Math.max(vz, 1e-6));
        }
        return worst;
    }

    private static Vector3f at(float swing, float contact, float tau, Vector3f point) {
        float[] v = new float[SweepPose.N];
        SweepPose.at(tau, swing, contact, v);
        PoseStack ps = new PoseStack();
        SweepPose.apply(ps, 1, v);
        return ps.last().pose().transformPosition(new Vector3f(point), new Vector3f());
    }

    /**
     * Timings of PRD pillar 2 in the real client for Haste 0-5 and Mining Fatigue 0-3: the swing length, contact at 0.4 S, the
     * wave inside the strike window and never shorter than 3 ticks, everything finished within 1.5 s; and the pose's sideways
     * against forward travel at contact. Haste N means amplifier N-1, 0 none.
     */
    private static void beat(Script s) {
        List<String[]> combos = new ArrayList<>();
        for (int h = 0; h <= 5; h++) combos.add(new String[] {"haste" + h, h == 0 ? "" : "haste " + (h - 1)});
        for (int f = 1; f <= 3; f++) combos.add(new String[] {"fatigue" + f, "mining_fatigue " + (f - 1)});
        s.server(srv -> {
            Scenarios.cmd(srv, "time set 11500");
            arm(Scenarios.player(srv), srv.overworld());
        }).waitTicks(40);
        for (String[] combo : combos) {
            int[] expected = {0};
            s.server(srv -> {
                ServerPlayer p = Scenarios.player(srv);
                Scenarios.cmd(srv, "effect clear @a");
                if (!combo[1].isEmpty()) Scenarios.cmd(srv, "effect give @a minecraft:" + combo[1].split(" ")[0] + " 999 " + combo[1].split(" ")[1] + " true");
                arm(p, srv.overworld());
                Scenarios.ripeField(srv.overworld(), Scenarios.ripeWheat());
                expected[0] = Sweeps.swingTicks(p, p.getMainHandItem());
            }).waitTicks(14).run(mc -> {
                aim(mc, CLICK);
                resetProbes();
            }).waitTicks(2);
            if (combo[0].equals("haste0") || combo[0].equals("fatigue2")) s.capture("beat_" + combo[0], 60);
            s.run(mc -> {
                if (click(mc)) io.github.profetgit.harvestsweep.HarvestSweep.LOG.info("beat {} click at client tick {}", combo[0], Stalks.ticks());
            }).each(44, mc -> mc.particleEngine.clearParticles());
            s.check("beat/" + combo[0], mc -> {
                int S = expected[0];
                int click = Sweeper.lastClickTick;
                if (click < 0) return "no predicted sweep (clicks " + Sweeper.clicks + ", synced " + (Synced.get() != null) + ")";
                int contact = Arc.contactTick(S, 0.4);
                int len = Arc.waveTicks(S, 0.4, 0.7);
                List<Integer> st = new ArrayList<>(Stalks.START_TICKS);
                st.sort(null);
                if (st.size() < 10 || st.size() != Stalks.lastPayloadCells) return "only " + st.size() + " stalks started, payload had " + Stalks.lastPayloadCells;
                int first = st.getFirst() - click, last = st.getLast() - click;
                StringBuilder bad = new StringBuilder();
                if ((int) Sweeper.lastSwing != S) bad.append("client swing ").append(Sweeper.lastSwing).append(" != server ").append(S).append("; ");
                if (Math.abs(contact - 0.4 * S) > 0.5 && contact != 1) bad.append("contact ").append(contact).append(" not 0.4 S of ").append(S).append("; ");
                if (Math.abs(first - contact) > 1) bad.append("first stalk ").append(first).append(" ticks after the click, contact ").append(contact).append("; ");
                if (len < 3) bad.append("wave ").append(len).append(" ticks (<3); ");
                if (last - first + 1 > len + 1) bad.append("wave spans ").append(last - first + 1).append(" > ").append(len).append(" ticks; ");
                int done = Stalks.lastFinishTick - click;
                if (done > 30) bad.append("stalks finished ").append(done).append(" ticks after the click (>30); ");
                if (Stalks.finished != Stalks.started || Stalks.live() != 0) bad.append("started ").append(Stalks.started).append(" finished ").append(Stalks.finished).append("; ");
                if (Stalks.seedlingViolations != 0) bad.append(Stalks.seedlingViolations).append(" seedling draws under a stalk; ");
                if (Sweeper.revertedCells != 0) bad.append(Sweeper.revertedCells).append(" stalks reverted; ");
                SelfTest.record("beat/" + combo[0] + "/detail", bad.length() == 0, String.format("S=%d contact=%d (0.4S=%.1f) wave %d ticks, stalks started +%d..+%d, all done +%d ticks (%.2f s), %d stalks, %d confirmed",
                    S, contact, 0.4 * S, len, first, last, done, done / 20.0, st.size(), Sweeper.confirmedCells));
                return bad.length() == 0 ? null : bad.toString();
            });
        }
        s.run(mc -> {
        }).server(srv -> Scenarios.cmd(srv, "effect clear @a"));
        for (int S : new int[] {1, 2, 3, 4, 5, 6, 7, 8, 10, 12}) {
            int contact = Arc.contactTick(S, 0.4);
            s.check("beat/pose_sideways_over_forward_S" + S, mc -> {
                double r = sidewaysOverForward(S, contact);
                SelfTest.record("beat/pose_sideways_over_forward_S" + S + "/detail", r >= 3, String.format("%.1f x at contact tick %d", r, contact));
                return r >= 3 ? null : String.format("sideways/forward %.2f < 3", r);
            });
        }
        s.check("beat/pose_hold_is_hand_only", mc -> {
            float[] a = new float[SweepPose.N], b = new float[SweepPose.N];
            SweepPose.at(2f, 6, 2, a);
            SweepPose.at(2.9f, 6, 2, b);
            return Arrays.equals(a, b) ? null : "pose moves during the hold";
        });
    }

    // ---------------------------------------------------------------------------------------------------- mp-modded

    private static final BlockPos MP_CROP = new BlockPos(0, Y + 1, 1);

    /**
     * The modded client of dev/server/mp.py --mode mp-modded: three sweeps from a real click, with the proxy's latency. It checks
     * what the sweeper sees: the prediction ran, the first stalk moved at most one tick after its own blade contact, the server's
     * payload confirmed every cell, no stalk was reverted or doubled, the final field is right, and the held item never dipped.
     */
    static Script multiplayer() {
        Script s = new Script();
        float[] minHeight = {9f};
        float[] swingProgress = {0f};
        boolean[] restarted = {false};
        float[] rot = {0f, 0f};
        boolean[] rotMoved = {false};
        s.until("join", 2400, mc -> mc.player != null && mc.level != null && mc.gui.screen() == null).waitTicks(40);
        s.run(mc -> io.github.profetgit.harvestsweep.HarvestSweep.LOG.info("HS-MP modded ready"));
        s.until("platform", 2400, mc -> mc.level.getBlockState(new BlockPos(0, Y - 1, 0)).is(Blocks.STONE) && mc.level.getBlockState(MP_CROP).is(Blocks.WHEAT));
        s.until("config sync", 600, mc -> Synced.get() != null);
        for (int n = 0; n < 3; n++) {
            int round = n;
            s.run(mc -> {
                say(mc, "item replace entity @s weapon.mainhand with minecraft:netherite_hoe");
                say(mc, "item replace entity @s weapon.offhand with minecraft:air");
                say(mc, "tp @s 0.5 " + (Y + 1) + " -0.5 0 35");
                say(mc, "fill -10 " + (Y + 1) + " 1 10 " + (Y + 1) + " 13 minecraft:wheat[age=7]");
            }).waitTicks(30).run(mc -> aim(mc, MP_CROP)).waitTicks(6).run(mc -> {
                resetProbes();
                minHeight[0] = 9f;
                swingProgress[0] = 0f;
                restarted[0] = false;
                rot[0] = mc.player.getXRot();
                rot[1] = mc.player.getYRot();
                rotMoved[0] = false;
                click(mc);
            }).each(50, mc -> {
                try {
                    var f = mc.player.firstPersonHandsAndItems().getClass().getDeclaredField("mainHandHeight");
                    f.setAccessible(true);
                    minHeight[0] = Math.min(minHeight[0], f.getFloat(mc.player.firstPersonHandsAndItems()));
                } catch (ReflectiveOperationException e) {
                    minHeight[0] = -1f;
                }
                float p = mc.player.getSwingAnimation(0f);
                if (p + 0.001f < swingProgress[0] && swingProgress[0] < 0.9f) restarted[0] = true;
                swingProgress[0] = p;
                if (Math.abs(mc.player.getXRot() - rot[0]) > 0.01f || Math.abs(mc.player.getYRot() - rot[1]) > 0.01f) rotMoved[0] = true;
                mc.particleEngine.clearParticles();
            }).check("mp/modded/sweep" + round, mc -> {
                int click = Sweeper.lastClickTick;
                if (click < 0) return "no prediction ran (clicks " + Sweeper.clicks + ")";
                int contact = Sweeper.lastContactTick - click;
                List<Integer> st = new ArrayList<>(Stalks.START_TICKS);
                st.sort(null);
                int first = st.isEmpty() ? -99 : st.getFirst() - click;
                int gone = 0;
                for (int x = -3; x <= 3; x++) for (int z = 1; z <= 3; z++) {
                    BlockState b = mc.level.getBlockState(new BlockPos(x, Y + 1, z));
                    if (b.is(Blocks.WHEAT) && b.getValue(CropBlock.AGE) == 0) gone++;
                }
                StringBuilder bad = new StringBuilder();
                if (first - contact > 1 || first < contact) bad.append("first stalk +").append(first).append(" ticks vs contact +").append(contact).append("; ");
                if (Sweeper.confirmedCells < 21) bad.append("confirmed ").append(Sweeper.confirmedCells).append("/21; ");
                if (Sweeper.revertedCells != 0) bad.append("reverted ").append(Sweeper.revertedCells).append("; ");
                if (Stalks.started != 21 || Stalks.finished != 21 || Stalks.live() != 0) bad.append("stalks started ").append(Stalks.started).append(" finished ").append(Stalks.finished).append("; ");
                if (gone != 21) bad.append("field has ").append(gone).append("/21 seedlings; ");
                if (Stalks.seedlingViolations != 0) bad.append(Stalks.seedlingViolations).append(" seedling draws under a stalk; ");
                if (minHeight[0] < 0.999f) bad.append("held item dipped to ").append(minHeight[0]).append("; ");
                if (restarted[0]) bad.append("own swing restarted; ");
                if (rotMoved[0]) bad.append("camera moved; ");
                SelfTest.record("mp/modded/sweep" + round + "/detail", bad.length() == 0, String.format("click tick %d, contact +%d, first stalk +%d, %d confirmed, %d reverted, min hand height %.3f, %d stalks", click, contact, first,
                    Sweeper.confirmedCells, Sweeper.revertedCells, minHeight[0], st.size()));
                return bad.length() == 0 ? null : bad.toString();
            });
        }
        // a sweep the server refuses (switched off after the client synced its config): the predicted stalks must rise back and the ripe field return
        s.run(mc -> {
            say(mc, "harvestsweep tune sweep false");
            say(mc, "item replace entity @s weapon.mainhand with minecraft:netherite_hoe");
            say(mc, "tp @s 0.5 " + (Y + 1) + " -0.5 0 35");
            say(mc, "fill -10 " + (Y + 1) + " 1 10 " + (Y + 1) + " 13 minecraft:wheat[age=7]");
        }).waitTicks(40).run(mc -> aim(mc, MP_CROP)).waitTicks(6).run(mc -> {
            resetProbes();
            click(mc);
        }).each(60, mc -> mc.particleEngine.clearParticles()).check("mp/modded/refused_sweep_reverts", mc -> {
            int ripe = 0;
            for (int x = -3; x <= 3; x++) for (int z = 1; z <= 3; z++) {
                BlockState b = mc.level.getBlockState(new BlockPos(x, Y + 1, z));
                if (b.is(Blocks.WHEAT) && b.getValue(CropBlock.AGE) == 7) ripe++;
            }
            StringBuilder bad = new StringBuilder();
            if (Sweeper.predictedSweeps != 1) bad.append("no prediction (").append(Sweeper.predictedSweeps).append("); ");
            if (Sweeper.revertedCells != 21) bad.append("reverted ").append(Sweeper.revertedCells).append("/21; ");
            if (ripe != 21) bad.append("only ").append(ripe).append("/21 ripe crops are back; ");
            if (Stalks.live() != 0) bad.append(Stalks.live()).append(" stalks still live; ");
            SelfTest.record("mp/modded/refused_sweep_reverts/detail", bad.length() == 0, ripe + "/21 ripe again, " + Sweeper.revertedCells + " reverted, " + Stalks.started + " stalks started");
            return bad.length() == 0 ? null : bad.toString();
        }).run(mc -> say(mc, "harvestsweep tune sweep true")).waitTicks(30);
        s.run(mc -> io.github.profetgit.harvestsweep.HarvestSweep.LOG.info("HS-MP modded done"));
        return s;
    }
}
