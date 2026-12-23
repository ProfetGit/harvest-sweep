package io.github.profetgit.harvestsweep.selftest;

import com.mojang.blaze3d.vertex.PoseStack;
import io.github.profetgit.harvestsweep.client.ClientConfig;
import io.github.profetgit.harvestsweep.client.Synced;
import io.github.profetgit.profetsettings.Preview;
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
        for (String name : List.of("stalks", "popstalks", "plants", "single", "ui", "beat", "combat", "cutlab")) {
            if (!(only.equals("all") && !name.equals("cutlab") && !name.equals("combat") || want.contains(name))) continue;
            switch (name) {
                case "stalks" -> stalks(s, "cut");
                case "popstalks" -> stalks(s, "pop");
                case "plants" -> plants(s);
                case "single" -> single(s);
                case "ui" -> ui(s);
                case "beat" -> beat(s);
                case "combat" -> combat(s);
                case "cutlab" -> cutlab(s);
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
        ((io.github.profetgit.harvestsweep.mixin.MinecraftAccessor) mc).harvestsweep$startUseItem();
        return true;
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
    private static void stalks(Script s, String style) {
        String approach = Stalks.APPROACH.equals("A") && style.equals("pop") ? "pop" : Stalks.APPROACH;
        s.run(mc -> ClientConfig.get().harvestAnimation = style);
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
            s.check("stalks/" + approach + "/" + n + "/shader_ids", mc -> {
                if (approach.equals("B")) return null;
                if (io.github.profetgit.harvestsweep.client.compat.Iris.broken()) return "shader mod installed, but this version of it is not hooked into";
                if (!io.github.profetgit.harvestsweep.client.compat.Iris.shaders()) return null;
                if (io.github.profetgit.harvestsweep.client.compat.Iris.tagged == 0) return "shader pack on, but no crop copy got its block id";
                return Stalks.shadowDraws > 0 ? null : "shader pack on, but no crop copy was drawn in the shadow pass";
            });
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
        s.run(mc -> ClientConfig.get().harvestAnimation = new ClientConfig().harvestAnimation);
    }

    // ---------------------------------------------------------------------------------------------------- plants

    /** Real clicks on tall plants in both looks, every frame saved: the animations and their clean end. */
    private static void plants(Script s) {
        for (String style : List.of("pop", "cut")) {
            for (String take : List.of("tall")) {
                String name = "plants_" + take + "_" + style;
                BlockPos at = new BlockPos(0, Y + 2, 2);
                s.run(mc -> ClientConfig.get().harvestAnimation = style);
                s.server(srv -> {
                    ServerLevel l = srv.overworld();
                    Scenarios.cmd(srv, "time set 6000");
                    Scenarios.platform(l);
                    arm(Scenarios.player(srv), l);
                    // cactus and bamboo start off: the scene shows them, so it switches them on and tells the client
                    io.github.profetgit.harvestsweep.Config.get().cactus = io.github.profetgit.harvestsweep.Config.get().bamboo = true;
                    io.github.profetgit.harvestsweep.net.ConfigPayload.broadcast(srv);
                    for (int x = -10; x <= 10; x++) for (int z = 1; z <= 13; z++) l.setBlock(new BlockPos(x, Y + 1, z), Blocks.AIR.defaultBlockState(), 2);
                    {
                        for (int x = -3; x <= -1; x++) {
                            l.setBlock(new BlockPos(x, Y, 2), Blocks.SAND.defaultBlockState(), 2);
                            for (int h = 1; h <= 3; h++) l.setBlock(new BlockPos(x, Y + h, 2), Blocks.SUGAR_CANE.defaultBlockState(), 2);
                            l.setBlock(new BlockPos(x, Y, 3), Blocks.WATER.defaultBlockState(), 2);
                        }
                        for (int x = 0; x <= 1; x++) {
                            l.setBlock(new BlockPos(x, Y, 2), Blocks.GRASS_BLOCK.defaultBlockState(), 2);
                            for (int h = 1; h <= 5; h++) l.setBlock(new BlockPos(x, Y + h, 2), Blocks.BAMBOO.defaultBlockState(), 2);
                        }
                        l.setBlock(new BlockPos(3, Y, 2), Blocks.SAND.defaultBlockState(), 2);
                        for (int h = 1; h <= 3; h++) l.setBlock(new BlockPos(3, Y + h, 2), Blocks.CACTUS.defaultBlockState(), 2);
                        l.setBlock(new BlockPos(3, Y + 4, 2), Blocks.CACTUS_FLOWER.defaultBlockState(), 2);
                    }
                    // the bushes in front were the click target; the plants at z 2 need a closer stand to be in reach
                    Scenarios.player(srv).connection.teleport(0.5, Y + 1, -1.2, 0, 22);
                }).waitTicks(60);
                s.run(mc -> {
                    resetProbes();
                    aim(mc, at);
                }).waitTicks(5);
                s.capture(name, 90);
                s.run(ClientScenes::click).waitTicks(80);
                s.check("plants/" + take + "/" + style, mc -> {
                    int want = 3 * 2 + 2 * 4 + 3;
                    boolean ok = Stalks.started == want && Stalks.finished == want && Stalks.live() == 0 && Sweeper.revertedCells == 0 && Stalks.seedlingViolations == 0;
                    for (int x = -3; x <= 3 && ok; x++) {
                        ok = (x == 2 || !mc.level.getBlockState(new BlockPos(x, Y + 1, 2)).isAir()) && mc.level.getBlockState(new BlockPos(x, Y + 2, 2)).isAir();
                    }
                    return ok ? null : "stalks " + Stalks.started + "/" + Stalks.finished + " (want " + want + ") live " + Stalks.live() + " reverted " + Sweeper.revertedCells
                        + " under " + Stalks.seedlingViolations + ", or the client's blocks differ";
                });
            }
        }
        s.run(mc -> ClientConfig.get().harvestAnimation = new ClientConfig().harvestAnimation);
        s.server(srv -> {
            io.github.profetgit.harvestsweep.Config.get().cactus = io.github.profetgit.harvestsweep.Config.get().bamboo = false;
            io.github.profetgit.harvestsweep.net.ConfigPayload.broadcast(srv);
            Scenarios.platform(srv.overworld());
        }).waitTicks(5);
    }

    // ---------------------------------------------------------------------------------------------------- single

    /** A hand pick with a real right-click: the crop animates (one stalk, a pop sound) and the hoe pose stays off. */
    private static void single(Script s) {
        for (String style : List.of("pop", "cut", "off")) {
            s.server(srv -> {
                ServerPlayer p = Scenarios.player(srv);
                Scenarios.cmd(srv, "time set 11500");
                arm(p, srv.overworld());
                p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
                Scenarios.ripeField(srv.overworld(), Scenarios.ripeWheat());
            }).waitTicks(30).run(mc -> {
                ClientConfig.get().harvestAnimation = style;
                aim(mc, CLICK);
                resetProbes();
                Stalks.popSounds = 0;
            }).waitTicks(3);
            s.capture("single_" + style, 40);
            s.run(mc -> {
                mc.hitResult = new net.minecraft.world.phys.BlockHitResult(Vec3.atCenterOf(CLICK), net.minecraft.core.Direction.UP, CLICK, false);
                click(mc);
            }).waitTicks(30).check("single/" + style, mc -> {
                int want = style.equals("off") ? 0 : 1, pops = style.equals("pop") ? 1 : 0;
                BlockState b = mc.level.getBlockState(CLICK);
                if (Stalks.started != want || Stalks.finished != want || Stalks.live() != 0) return "stalks started " + Stalks.started + " finished " + Stalks.finished + ", wanted " + want;
                if (Stalks.popSounds != pops) return "pop sounds " + Stalks.popSounds + ", wanted " + pops;
                if (Sweeper.poseActive()) return "hoe pose active on a hand pick";
                return b.is(Blocks.WHEAT) && b.getValue(CropBlock.AGE) == 0 ? null : "block is " + b;
            });
        }
        s.run(mc -> ClientConfig.get().harvestAnimation = new ClientConfig().harvestAnimation);
    }

    // ---------------------------------------------------------------------------------------------------- combat

    /** Third-person sweeps with Better Combat installed (addon bettercombat): without and with its body animation. */
    private static void combat(Script s) {
        for (boolean on : new boolean[] {false, true}) {
            s.server(srv -> {
                Scenarios.cmd(srv, "time set 6000");
                arm(Scenarios.player(srv), srv.overworld());
                Scenarios.ripeField(srv.overworld(), Scenarios.ripeWheat());
            }).waitTicks(40).run(mc -> {
                io.github.profetgit.harvestsweep.client.compat.BetterCombat.enabled = on;
                io.github.profetgit.harvestsweep.client.compat.BetterCombat.played = 0;
                mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_BACK);
                aim(mc, CLICK);
            }).waitTicks(10).capture("combat_" + (on ? "after" : "before"), 60);
            s.run(ClientScenes::click).waitTicks(45).check("combat/" + (on ? "slash_played" : "off"), mc -> {
                int n = io.github.profetgit.harvestsweep.client.compat.BetterCombat.played;
                if (!io.github.profetgit.harvestsweep.client.compat.BetterCombat.present()) return "Better Combat not found";
                return n == (on ? 1 : 0) ? null : "played " + n;
            });
        }
        s.run(mc -> mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON));
    }

    // ---------------------------------------------------------------------------------------------------- ui

    private static io.github.profetgit.profetsettings.ProfetSettingsScreen hub(Minecraft mc) {
        return (io.github.profetgit.profetsettings.ProfetSettingsScreen) mc.gui.screen();
    }

    private static void shot(Script s, String name) {
        s.run(mc -> SelfTest.startCapture(name, 1)).waitTicks(3);
    }

    private static void preview(Script s, String key, String kind, String suffix, int... times) {
        s.run(mc -> {
            mc.gui.setScreen(io.github.profetgit.profetsettings.ProfetSettings.screen(null, "harvestsweep"));
            Preview.debugTime = times[0];
        }).waitTicks(20).run(mc -> hub(mc).debugRevealRow(key)).waitTicks(4).run(mc -> {
            int[] p = hub(mc).debugPoint(key, key.startsWith("depth") || key.equals("popStrength") ? 0.5f : -1f);
            hub(mc).debugHover(p[0], p[1]);
        }).waitTicks(12).check("ui/" + key + "_shows_" + kind + suffix, mc -> kind.equals(hub(mc).debugPreviewKind()) ? null : "preview " + hub(mc).debugPreviewKind());
        for (int t : times) {
            s.run(mc -> Preview.debugTime = t).waitTicks(3);
            shot(s, "ui-" + key + suffix + "-" + t);
        }
    }

    /** The settings page on the shared screen: rows, previews at fixed moments, a change that saves and reaches the server. */
    private static void ui(Script s) {
        // the page picture of the newest rows (dev/page/settings-screen.png)
        s.run(mc -> mc.gui.setScreen(io.github.profetgit.profetsettings.ProfetSettings.screen(null, "harvestsweep"))).waitTicks(20)
            .run(mc -> hub(mc).debugRevealRow("noTrample")).waitTicks(4).run(mc -> {
                int[] p = hub(mc).debugPoint("cropXp", -1f);
                hub(mc).debugHover(p[0], p[1]);
            }).waitTicks(12);
        shot(s, "ui-page");
        s.server(srv -> arm(Scenarios.player(srv), srv.overworld())).waitTicks(10);
        preview(s, "harvestAnimation", "harvest", "", 0, 650, 850, 880, 920, 950, 980, 1010, 1040, 1080, 1150, 1250, 2600, 3150);
        s.run(mc -> ClientConfig.get().harvestAnimation = "cut");
        preview(s, "harvestAnimation", "harvest", "-cut", 850, 950, 1050, 1200);
        s.run(mc -> ClientConfig.get().harvestAnimation = "off");
        preview(s, "harvestAnimation", "harvest", "-off", 850, 950, 1050);
        s.run(mc -> ClientConfig.get().harvestAnimation = "pop");
        preview(s, "popStrength", "pop", "", 920, 1000);
        s.run(mc -> ClientConfig.get().popStrength = 150);
        preview(s, "popStrength", "pop", "-150", 920, 1000);
        s.run(mc -> ClientConfig.get().popStrength = 100);
        preview(s, "single", "hand", "", 0, 760, 840, 900, 1100);
        s.run(mc -> io.github.profetgit.harvestsweep.Config.get().single = false);
        preview(s, "single", "hand", "-off", 900);
        s.run(mc -> {
            io.github.profetgit.harvestsweep.Config.get().single = true;
            io.github.profetgit.harvestsweep.Config.get().sweep = false;
        });
        preview(s, "sweep", "harvest", "-off", 880);
        preview(s, "width5", "reach5", "-sweepoff", 900);
        s.run(mc -> io.github.profetgit.harvestsweep.Config.get().sweep = true);
        preview(s, "width5", "reach5", "", 0, 920, 1000, 1500);
        preview(s, "arcOrigin", "origin", "", 100, 600, 880, 1500);
        s.run(mc -> io.github.profetgit.harvestsweep.Config.get().arcOrigin = "feet");
        preview(s, "arcOrigin", "origin", "-feet", 880, 1500);
        s.run(mc -> io.github.profetgit.harvestsweep.Config.get().arcOrigin = "clicked");
        preview(s, "depth1", "reach1", "", 0, 1000);
        preview(s, "width6", "reach6", "", 1500);
        preview(s, "width7", "reach7", "", 1500);
        // a real change through the screen's own setting: saved, and the playing client's synced rules follow
        s.run(mc -> {
            Preview.debugTime = -1;
            var mod = hub(mc).debugSelected();
            mod.find("width5").put(4);
            mod.onChange.run();
        }).waitTicks(10).check("ui/change_syncs", mc -> Synced.get() != null && Synced.get().width()[4] == 9 ? null
            : "synced width " + (Synced.get() == null ? "none" : String.valueOf(Synced.get().width()[4])));
        s.run(mc -> {
            var mod = hub(mc).debugSelected();
            mod.resetAll();
            mod.onChange.run();
            mc.gui.setScreen(null);
        }).waitTicks(10).check("ui/reset_restores", mc -> Synced.get().width()[4] == 7 ? null : "synced width " + Synced.get().width()[4]);
    }

    // ---------------------------------------------------------------------------------------------------- cutlab

    /**
     * Polish lab (dev only, not in "all"): a real netherite click on ripe wheat at golden hour, filmed in first person and from
     * a side camera (an invisible armor stand the view switches to right after the click), 90 frames each from 2 ticks
     * before the click. Takes: cut_fp, cut_side.
     */
    private static void cutlab(Script s) {
        // pose stills: the hand frozen at tau 0..6 (step 0.5) of a 6-tick swing, 2 ticks each (6 frames), take "poses"
        s.server(srv -> arm(Scenarios.player(srv), srv.overworld())).waitTicks(10).run(mc -> {
            aim(mc, CLICK);
            mc.gui.hud.getChat().clearMessages(true);
        });
        s.run(mc -> {
            Sweeper.devStep = 0.25f;
            Sweeper.devTau = 0f;
        });
        s.capture("poses", 30);
        s.waitTicks(12);
        s.run(mc -> Sweeper.devStep = 0f);
        s.run(mc -> Sweeper.devTau = Float.NaN);
        for (String take : List.of("fp", "side", "top")) {
            s.server(srv -> {
                Scenarios.cmd(srv, "time set 11500");
                Scenarios.cmd(srv, "kill @e[type=armor_stand]");
                arm(Scenarios.player(srv), srv.overworld());
                Scenarios.ripeField(srv.overworld(), Scenarios.ripeWheat());
                if (!take.equals("fp")) {
                    String pos = take.equals("side") ? "-3.0 " + (Y + 3.0) + " -3.4 {Rotation:[-30f,20f]," : "0.5 " + (Y + 5.2) + " -1.6 {Rotation:[0f,58f],";
                    Scenarios.cmd(srv, "summon armor_stand " + pos + "Invisible:1b,NoGravity:1b,Marker:1b}");
                }
            }).waitTicks(30).run(mc -> {
                mc.gui.hud.getChat().clearMessages(true);
                mc.setCameraEntity(mc.player);
                aim(mc, CLICK);
                resetProbes();
                if (!take.equals("fp")) {
                    if (!mc.gui.hud.isHidden()) mc.gui.hud.toggle();
                    for (var e : mc.level.entitiesForRendering()) {
                        if (e instanceof net.minecraft.world.entity.decoration.ArmorStand) mc.setCameraEntity(e);
                    }
                }
            }).waitTicks(10);
            s.capture("cut_" + take, 90);
            s.waitTicks(2).run(mc -> {
                // the click is the player's own, aimed at the clicked crop whatever the camera looks at
                mc.hitResult = new net.minecraft.world.phys.BlockHitResult(Vec3.atCenterOf(CLICK), net.minecraft.core.Direction.UP, CLICK, false);
                click(mc);
            }).waitTicks(32).run(mc -> {
                mc.setCameraEntity(mc.player);
                if (mc.gui.hud.isHidden()) mc.gui.hud.toggle();
            });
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

    /** The posed hoe reaches the screen: one frozen pose, shot with the hoe in hand and with the hand empty, must differ. */
    private static void hoeDrawn(Script s) {
        int[][] shots = new int[2][];
        s.server(srv -> {
            Scenarios.cmd(srv, "time set 6000");
            arm(Scenarios.player(srv), srv.overworld());
            Scenarios.ripeField(srv.overworld(), Scenarios.ripeWheat());
        }).waitTicks(80);
        for (int i = 0; i < 2; i++) {
            int n = i;
            s.run(mc -> {
                aim(mc, CLICK);
                Sweeper.devStep = 0f;
                Sweeper.devTau = 2.5f;
                mc.particleEngine.clearParticles();
            }).waitTicks(10).run(mc -> SelfTest.grab(mc, img -> {
                try (img) {
                    // right of and below the crosshair, above the hotbar: where the blade is at this moment
                    int w = img.getWidth(), h = img.getHeight(), x0 = w * 3 / 20, x1 = w * 19 / 20, y0 = h * 7 / 20, y1 = h * 4 / 5;
                    int[] out = new int[(x1 - x0) * (y1 - y0)];
                    for (int y = y0, k = 0; y < y1; y++) for (int x = x0; x < x1; x++) out[k++] = img.getPixel(x, y);
                    shots[n] = out;
                }
            })).until("hoe shot " + n, 200, mc -> shots[n] != null);
            if (i == 0) s.server(srv -> Scenarios.player(srv).setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY)).waitTicks(20);
        }
        s.check("beat/hoe_drawn", mc -> {
            int changed = 0;
            for (int k = 0; k < shots[0].length; k++) {
                int a = shots[0][k], b = shots[1][k];
                if (Math.abs((a & 255) - (b & 255)) > 24 || Math.abs((a >> 8 & 255) - (b >> 8 & 255)) > 24 || Math.abs((a >> 16 & 255) - (b >> 16 & 255)) > 24) changed++;
            }
            double part = changed / (double) shots[0].length;
            Sweeper.devTau = Float.NaN;
            SelfTest.record("beat/hoe_drawn/detail", part >= 0.01, String.format("%.2f%% of the view changes with the hoe in hand (limit 1%%)", part * 100));
            return part >= 0.01 ? null : String.format("the hoe is not on screen (%.2f%% of the view changes)", part * 100);
        });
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
        hoeDrawn(s);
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
        // the blade keeps travelling from the first column to the last: no frozen pose inside the wave (a hold desynced it)
        s.check("beat/pose_blade_moves_through_wave", mc -> {
            for (int S : new int[] {1, 2, 3, 4, 6, 8, 12}) {
                int contact = Arc.contactTick(S, 0.4);
                float end = Math.max(0.7f * S, contact + 0.3f);
                Vector3f head = new Vector3f(0.0f, 0.35f, 0f);
                Vector3f prev = at(S, contact, contact, head);
                for (float t = contact + 0.1f; t <= end + 1e-3f; t += 0.1f) {
                    Vector3f p = at(S, contact, t, head);
                    if (p.distance(prev) < 0.004f) return String.format("S=%d: blade still at tick %.1f (contact %d, last column %.1f)", S, t, contact, end);
                    prev = p;
                }
            }
            return null;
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
            // commands can reach the server seconds late (seen 2026-10-29: ~4 s, auth server answering 401): the tp goes last with a
            // yaw unique to the round, and the click waits until that yaw is back, so the hoe, field and position are all set
            float yaw = 0.5f + round;
            s.run(mc -> {
                say(mc, "item replace entity @s weapon.mainhand with minecraft:netherite_hoe");
                say(mc, "item replace entity @s weapon.offhand with minecraft:air");
                say(mc, "fill -10 " + (Y + 1) + " 1 10 " + (Y + 1) + " 13 minecraft:wheat[age=7]");
                say(mc, "tp @s 0.5 " + (Y + 1) + " -0.5 " + yaw + " 35");
            }).until("round " + round + " setup", 600, mc -> Math.abs(mc.player.getYRot() - yaw) < 0.01f && mc.player.getMainHandItem().is(Items.NETHERITE_HOE)
                && mc.level.getBlockState(MP_CROP).is(Blocks.WHEAT) && mc.level.getBlockState(MP_CROP).getValue(CropBlock.AGE) == 7)
                .waitTicks(10).run(mc -> aim(mc, MP_CROP)).waitTicks(6).run(mc -> {
                resetProbes();
                minHeight[0] = 9f;
                swingProgress[0] = 0f;
                restarted[0] = false;
                rot[0] = mc.player.getXRot();
                rot[1] = mc.player.getYRot();
                rotMoved[0] = false;
                click(mc);
            }).each(50, mc -> {
                //? if >=26.1 {
                try {
                    var f = mc.player.firstPersonHandsAndItems().getClass().getDeclaredField("mainHandHeight");
                    f.setAccessible(true);
                    minHeight[0] = Math.min(minHeight[0], f.getFloat(mc.player.firstPersonHandsAndItems()));
                } catch (ReflectiveOperationException e) {
                    minHeight[0] = -1f;
                }
                //?} else
                /*minHeight[0] = Math.min(minHeight[0], ((io.github.profetgit.harvestsweep.mixin.HandHeightAccessor) mc.gameRenderer.itemInHandRenderer).harvestsweep$mainHandHeight());*/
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
            say(mc, "fill -10 " + (Y + 1) + " 1 10 " + (Y + 1) + " 13 minecraft:wheat[age=7]");
            say(mc, "tp @s 0.5 " + (Y + 1) + " -0.5 9.5 35");
        }).until("refused round setup", 600, mc -> Math.abs(mc.player.getYRot() - 9.5f) < 0.01f && mc.player.getMainHandItem().is(Items.NETHERITE_HOE)
            && mc.level.getBlockState(MP_CROP).is(Blocks.WHEAT) && mc.level.getBlockState(MP_CROP).getValue(CropBlock.AGE) == 7)
            .waitTicks(10).run(mc -> aim(mc, MP_CROP)).waitTicks(6).run(mc -> {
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
