package io.github.profetgit.harvestsweep.selftest;

import io.github.profetgit.harvestsweep.Config;
import io.github.profetgit.harvestsweep.harvest.CropKind;
import io.github.profetgit.harvestsweep.harvest.Harvester;
import io.github.profetgit.harvestsweep.sweep.Hook;
import io.github.profetgit.harvestsweep.sweep.Sweeps;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.projectile.throwableitemprojectile.ThrownEnderpearl;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CocoaBlock;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.FarmlandBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.NetherWartBlock;
import net.minecraft.world.level.block.SweetBerryBushBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/** The Harvest Sweep scenes (PRD 13, M1): smoke, yield, spam, decor, hands, perf; plus the mp-vanilla client script. */
final class Scenarios {
    static final int Y = 100;
    static final BlockPos CROP = new BlockPos(0, Y + 1, 2);
    private static final AABB ALL = new AABB(-20, Y - 2, -10, 20, Y + 8, 30);
    private static final String[] FAIL = {null};

    private Scenarios() {}

    static void cmd(MinecraftServer s, String c) {
        s.getCommands().performPrefixedCommand(s.createCommandSourceStack(), c);
    }

    static ServerPlayer player(MinecraftServer s) {
        return s.getPlayerList().getPlayers().getFirst();
    }

    static BlockState ripeWheat() {
        return Blocks.WHEAT.defaultBlockState().setValue(CropBlock.AGE, 7);
    }

    static BlockState farmland() {
        return Blocks.FARMLAND.defaultBlockState().setValue(FarmlandBlock.MOISTURE, 7);
    }

    /** Stone walkway z<=0 at Y, farmland field x -10..10, z 1..13 at Y, air above; floor under everything. */
    static void platform(ServerLevel l) {
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        for (int x = -14; x <= 14; x++) {
            for (int z = -8; z <= 20; z++) {
                l.setBlock(m.set(x, Y - 1, z), Blocks.STONE.defaultBlockState(), 2);
                boolean field = Math.abs(x) <= 10 && z >= 1 && z <= 13;
                l.setBlock(m.set(x, Y, z), field ? farmland() : Blocks.STONE.defaultBlockState(), 2);
                for (int y = Y + 1; y <= Y + 6; y++) l.setBlock(m.set(x, y, z), Blocks.AIR.defaultBlockState(), 2);
            }
        }
    }

    static void ripeField(ServerLevel l, BlockState crop) {
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        for (int x = -10; x <= 10; x++) for (int z = 1; z <= 13; z++) l.setBlock(m.set(x, Y + 1, z), crop, 2);
    }

    static void stand(ServerPlayer p) {
        p.connection.teleport(0.5, Y + 1, -0.5, 0, 35);
    }

    static void clean(ServerLevel l) {
        for (ItemEntity e : l.getEntitiesOfClass(ItemEntity.class, ALL)) e.discard();
        for (ThrownEnderpearl e : l.getEntitiesOfClass(ThrownEnderpearl.class, ALL)) e.discard();
    }

    static BlockHitResult hit(BlockPos pos) {
        return new BlockHitResult(Vec3.atCenterOf(pos).add(0, 0.4, 0), Direction.UP, pos, false);
    }

    static int age(ServerLevel l, BlockPos p) {
        BlockState s = l.getBlockState(p);
        return s.getBlock() instanceof CropBlock ? s.getValue(CropBlock.AGE) : -1;
    }

    static int count(ServerPlayer p, net.minecraft.world.item.Item item) {
        int n = 0;
        for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
            ItemStack st = p.getInventory().getItem(i);
            if (st.is(item)) n += st.getCount();
        }
        return n;
    }

    static Script build() {
        Script s = new Script();
        s.run(mc -> mc.createWorldOpenFlows().createFreshLevel("hstest-" + System.currentTimeMillis(),
                new LevelSettings("hstest", GameType.SURVIVAL,
                    new LevelSettings.DifficultySettings(Difficulty.PEACEFUL, false, false), true, WorldDataConfiguration.DEFAULT),
                new WorldOptions(42L, false, false), WorldPresets::createTestWorldDimensions, mc.gui.screen()))
            .until("world to load", 2400, mc -> mc.player != null && mc.level != null && mc.gui.screen() == null)
            .waitTicks(40)
            .check("world loaded", mc -> mc.player.isAlive() ? null : "player not alive");
        s.server(srv -> {
            cmd(srv, "gamerule random_tick_speed 0");
            cmd(srv, "gamerule advance_time false");
            cmd(srv, "gamerule keep_inventory true");
            cmd(srv, "time set 6000");
            cmd(srv, "forceload add -16 -16 16 24");
        }).until("platform chunks to be full", 1200, mc -> {
            ServerLevel l = mc.getSingleplayerServer().overworld();
            for (int[] c : new int[][] {{-14, -8}, {14, -8}, {-14, 20}, {14, 20}, {0, 0}}) if (!l.hasChunkAt(new BlockPos(c[0], Y, c[1]))) return false;
            return true;
        }).server(srv -> {
            platform(srv.overworld());
            stand(player(srv));
        }).waitTicks(60);
        String only = System.getProperty("harvestsweep.selftest.scenes", "all");
        for (String name : List.of("smoke", "yield", "spam", "decor", "hands", "perf", "crops", "modes", "drops", "inventory", "tick", "config", "feedback", "perf20", "modded", "tall", "flax", "tomato", "kaleidoscope")) {
            if (!(only.equals("all") ? !name.equals("smoke") : Arrays.asList(only.split(",")).contains(name))) continue;
            switch (name) {
                case "smoke" -> smoke(s);
                case "yield" -> yieldScene(s);
                case "spam" -> spam(s);
                case "decor" -> decor(s);
                case "hands" -> hands(s);
                case "perf" -> perf(s);
                case "crops", "modes", "drops", "inventory", "tick", "config", "feedback", "perf20" -> Breadth.add(s, name);
                case "modded" -> Modded.add(s);
                case "flax" -> Flax.add(s);
                case "tomato" -> Tomato.add(s);
                case "kaleidoscope" -> Kaleidoscope.add(s);
                case "tall" -> Plants.add(s);
                default -> {
                }
            }
        }
        ClientScenes.append(s, only);
        return s;
    }

    private static void report(Script s, String name) {
        s.check(name, mc -> {
            String f = FAIL[0];
            FAIL[0] = null;
            return f;
        });
    }

    // ---------------------------------------------------------------------------------------------------- smoke

    private static void smoke(Script s) {
        s.server(srv -> {
            ServerLevel l = srv.overworld();
            ServerPlayer p = player(srv);
            clean(l);
            stand(p);
            p.getInventory().clearContent();
            ripeField(l, ripeWheat());
            InteractionResult r = Hook.decide(p, l, CROP);
            boolean ok = r instanceof InteractionResult.Success su && su.swingSource() == InteractionResult.SwingSource.SERVER_ONLY
                && age(l, CROP) == 0 && age(l, CROP.east()) == 7;
            FAIL[0] = ok ? null : "single harvest: result " + r + ", age " + age(l, CROP) + ", neighbour " + age(l, CROP.east());
        }).waitTicks(5);
        report(s, "smoke/single_harvest");
        s.server(srv -> {
            ServerLevel l = srv.overworld();
            ServerPlayer p = player(srv);
            Sweeps.clearCooldown(p);
            p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.NETHERITE_HOE));
            int before = Sweeps.sweepsStarted;
            BlockPos click = new BlockPos(0, Y + 1, 1);
            InteractionResult r = Hook.decide(p, l, click);
            FAIL[0] = Sweeps.sweepsStarted == before + 1 && r.consumesAction() ? null : "sweep did not start: " + r;
        }).waitTicks(12);
        s.server(srv -> {
            ServerLevel l = srv.overworld();
            int taken = 0;
            for (int x = -3; x <= 3; x++) for (int z = 1; z <= 3; z++) if (age(l, new BlockPos(x, Y + 1, z)) == 0) taken++;
            if (FAIL[0] == null && taken != 21) {
                StringBuilder map = new StringBuilder();
                for (int z = 1; z <= 3; z++) {
                    map.append(" z").append(z).append(':');
                    for (int x = -3; x <= 3; x++) map.append(age(l, new BlockPos(x, Y + 1, z)));
                }
                ServerPlayer pp = player(srv);
                FAIL[0] = "sweep took " + taken + " of 21 crops" + map + " yaw " + pp.getYRot() + " pos " + pp.position() + " pitch " + pp.getXRot();
            }
            ServerPlayer p = player(srv);
            if (FAIL[0] == null && count(p, Items.WHEAT) < 20) {
                int ground = 0;
                for (ItemEntity e : srv.overworld().getEntitiesOfClass(ItemEntity.class, ALL)) ground += e.getItem().getCount();
                FAIL[0] = "only " + count(p, Items.WHEAT) + " wheat arrived; ground items " + ground + "; inventory " + p.getInventory().getNonEquipmentItems();
            }
            if (FAIL[0] == null && Sweeps.pendingWaves(l) != 0) FAIL[0] = "wave still pending";
        });
        report(s, "smoke/netherite_sweep");
        s.server(srv -> {
            ServerLevel l = srv.overworld();
            ServerPlayer p = player(srv);
            StringBuilder bad = new StringBuilder();
            BlockPos a = new BlockPos(0, Y + 1, 1), b = new BlockPos(2, Y + 1, 1);
            l.setBlock(a, Blocks.WHEAT.defaultBlockState().setValue(CropBlock.AGE, 2), 2);
            l.setBlock(b, Blocks.CARROTS.defaultBlockState(), 2);
            srv.getCommands().performPrefixedCommand(p.createCommandSourceStack(), "harvestsweep grow 3");
            if (age(l, a) != 7 || age(l, b) != 7) bad.append("grow left ").append(age(l, a)).append('/').append(age(l, b)).append("; ");
            cmd(srv, "harvestsweep tune width.5 9");
            if (Config.get().width[4] != 9) bad.append("tune width.5 9 -> ").append(Config.get().width[4]).append("; ");
            cmd(srv, "harvestsweep tune width.5 4");
            if (Config.get().width[4] != 3) bad.append("tune width.5 4 not clamped to 3: ").append(Config.get().width[4]).append("; ");
            cmd(srv, "harvestsweep tune cooldown 77");
            if (Config.get().cooldownTicks != 77) bad.append("tune cooldown; ");
            cmd(srv, "harvestsweep tune cooldown 999");
            if (Config.get().cooldownTicks != 200) bad.append("cooldown not clamped to 200: ").append(Config.get().cooldownTicks).append("; ");
            cmd(srv, "harvestsweep reload");
            if (Config.get().width[4] != 3 || Config.get().cooldownTicks != 200) bad.append("reload lost the tuned values (they are saved); ");
            cmd(srv, "harvestsweep tune width.5 7");
            cmd(srv, "harvestsweep tune cooldown 10");
            if (Config.get().width[4] != 7 || Config.get().cooldownTicks != 10) bad.append("reset failed; ");
            FAIL[0] = bad.isEmpty() ? null : bad.toString();
        });
        report(s, "smoke/commands");
    }

    // ---------------------------------------------------------------------------------------------------- yield

    record Kind(String name, Supplier<BlockState> ripe, Supplier<BlockState> floor) {}

    static final List<Kind> KINDS = List.of(
        new Kind("wheat", Scenarios::ripeWheat, Scenarios::farmland),
        new Kind("carrots", () -> Blocks.CARROTS.defaultBlockState().setValue(CropBlock.AGE, 7), Scenarios::farmland),
        new Kind("potatoes", () -> Blocks.POTATOES.defaultBlockState().setValue(CropBlock.AGE, 7), Scenarios::farmland),
        new Kind("beetroots", () -> Blocks.BEETROOTS.defaultBlockState().setValue(net.minecraft.world.level.block.BeetrootBlock.AGE, 3), Scenarios::farmland),
        new Kind("nether_wart", () -> Blocks.NETHER_WART.defaultBlockState().setValue(NetherWartBlock.AGE, 3), () -> Blocks.SOUL_SAND.defaultBlockState()),
        new Kind("cocoa", () -> Blocks.COCOA.defaultBlockState().setValue(CocoaBlock.AGE, 2).setValue(HorizontalDirectionalBlock.FACING, Direction.NORTH),
            () -> Blocks.JUNGLE_LOG.defaultBlockState()),
        new Kind("melon", Blocks.MELON::defaultBlockState, Scenarios::farmland),
        new Kind("pumpkin", Blocks.PUMPKIN::defaultBlockState, Scenarios::farmland));

    private static final int N = 1000;
    /** Where the yield scene breaks things: off the field, so its fixtures (logs, stems) never touch it. */
    static final BlockPos PAD = new BlockPos(6, Y + 1, -4);
    private static final BlockPos PAD2 = new BlockPos(-6, Y + 1, -4);

    private static void yieldScene(Script s) {
        s.server(srv -> {
            ServerLevel l = srv.overworld();
            ServerPlayer p = player(srv);
            p.getInventory().clearContent();
            StringBuilder bad = new StringBuilder(), means = new StringBuilder();
            ItemStack fortune = new ItemStack(Items.NETHERITE_HOE);
            fortune.enchant(l.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.FORTUNE), 3);
            for (Kind k : KINDS) {
                for (ItemStack tool : new ItemStack[] {ItemStack.EMPTY, fortune}) {
                    if (tool == fortune && !(k.name().equals("wheat") || k.name().equals("carrots") || k.name().equals("melon"))) continue;
                    String name = k.name() + (tool.isEmpty() ? "" : "+fortune3");
                    List<Map<String, Integer>> ours = new ArrayList<>(), base = new ArrayList<>();
                    BlockPos pos = PAD;
                    for (int i = 0; i < N; i++) {
                        set(l, pos, k);
                        Harvester.Result r = Harvester.harvest(l, p, pos, tool);
                        if (r.outcome() != Harvester.Outcome.OK) {
                            bad.append(name).append(" harvest ").append(i).append(" -> ").append(r.outcome()).append("; ");
                            break;
                        }
                        ours.add(tally(r.items()));
                        if (i == 0 && CropKind.replants(k.ripe().get())) {
                            BlockState after = l.getBlockState(pos);
                            if (!(after.getBlock() == k.ripe().get().getBlock() && !CropKind.ripe(l, pos, after))) bad.append(name).append(" not replanted unripe; ");
                        }
                        // vanilla roll for the same state and tool, seed removed like the replant does
                        set(l, pos, k);
                        List<ItemStack> drops = new ArrayList<>(Block.getDrops(k.ripe().get(), l, pos, null, p, tool));
                        if (CropKind.replants(k.ripe().get())) {
                            net.minecraft.world.item.Item seed = k.ripe().get().getCloneItemStack(l, pos, false).getItem();
                            for (ItemStack d : drops) if (d.is(seed) && !d.isEmpty()) { d.shrink(1); break; }
                        }
                        base.add(tally(drops));
                    }
                    String d = compare(name, ours, base);
                    if (d != null) bad.append(d).append("; ");
                    double[] mean = stats(ours, "*");
                    means.append(String.format("%s %.2f ", name, mean[0]));
                    if (mean[0] <= 0) bad.append(name).append(" yields nothing; ");
                }
            }
            io.github.profetgit.harvestsweep.HarvestSweep.LOG.info("[yield] mean items per harvest: {}", means);
            FAIL[0] = bad.isEmpty() ? null : bad.toString();
        });
        report(s, "yield/within_4_sigma");
        s.server(srv -> {
            ServerLevel l = srv.overworld();
            ServerPlayer p = player(srv);
            clean(l);
            p.getInventory().clearContent();
            BlockPos pos = PAD2;
            set(l, pos, KINDS.getFirst());
            BlockState pre = l.getBlockState(pos);
            Harvester.Result r = Harvester.harvest(l, p, pos, ItemStack.EMPTY);
            int expected = 0;
            for (ItemStack it : r.items()) expected += it.getCount();
            Harvester.deliver(l, p, pos, r.items(), true);
            int got = 0;
            for (int i = 0; i < p.getInventory().getContainerSize(); i++) got += p.getInventory().getItem(i).getCount();
            for (ItemEntity e : l.getEntitiesOfClass(ItemEntity.class, ALL)) got += e.getItem().getCount();
            FAIL[0] = got == expected && expected > 0 ? null : "delivered " + got + " of " + expected + " (" + r.outcome() + ", before " + pre + ", now " + l.getBlockState(pos) + ", below " + l.getBlockState(pos.below()) + ", ripe " + CropKind.ripe(l, pos, pre) + ")";
            p.getInventory().clearContent();
            clean(l);
        });
        report(s, "yield/delivery_complete");
        s.server(srv -> {
            ServerLevel l = srv.overworld();
            ServerPlayer p = player(srv);
            p.getInventory().clearContent();
            BlockPos pos = PAD2;
            StringBuilder bad = new StringBuilder();
            set(l, pos, KINDS.getFirst());
            cmd(srv, "gamerule block_drops false");
            Harvester.Result none = Harvester.harvest(l, p, pos, ItemStack.EMPTY);
            if (none.outcome() != Harvester.Outcome.NO_SEED) bad.append("block_drops false and no seed -> ").append(none.outcome()).append("; ");
            else if (CropKind.ripe(l, pos, l.getBlockState(pos)) == false) bad.append("crop taken without a seed to replant; ");
            p.getInventory().add(new ItemStack(Items.WHEAT_SEEDS, 3));
            Harvester.Result inv = Harvester.harvest(l, p, pos, ItemStack.EMPTY);
            if (inv.outcome() != Harvester.Outcome.OK || !inv.items().isEmpty()) bad.append("block_drops false with seeds: ").append(inv.outcome()).append(inv.items()).append("; ");
            if (count(p, Items.WHEAT_SEEDS) != 2) bad.append("seed not taken from inventory (").append(count(p, Items.WHEAT_SEEDS)).append("); ");
            cmd(srv, "gamerule block_drops true");
            FAIL[0] = bad.isEmpty() ? null : bad.toString();
        });
        report(s, "yield/no_hole_without_seed");
    }

    static void set(ServerLevel l, BlockPos pos, Kind k) {
        l.setBlock(pos.below(), k.floor().get(), 2);
        if (k.name().equals("cocoa")) {
            l.setBlock(pos.below(), Blocks.STONE.defaultBlockState(), 2);
            l.setBlock(pos.north(), Blocks.JUNGLE_LOG.defaultBlockState(), 2);
            l.setBlock(pos, k.ripe().get(), 2);
        } else if (k.name().equals("melon") || k.name().equals("pumpkin")) {
            boolean melon = k.name().equals("melon");
            l.setBlock(pos.west(), (melon ? Blocks.ATTACHED_MELON_STEM : Blocks.ATTACHED_PUMPKIN_STEM).defaultBlockState()
                .setValue(HorizontalDirectionalBlock.FACING, Direction.EAST), 2);
            l.setBlock(pos.west().below(), farmland(), 2);
            l.setBlock(pos, k.ripe().get(), 2);
        } else {
            l.setBlock(pos, k.ripe().get(), 2);
        }
    }

    private static Map<String, Integer> tally(List<ItemStack> items) {
        Map<String, Integer> m = new HashMap<>();
        for (ItemStack it : items) if (!it.isEmpty()) m.merge(it.getItem().toString(), it.getCount(), Integer::sum);
        return m;
    }

    /** Mean per item (and total) of ours vs a fresh vanilla sample: |z| must stay under 4. */
    private static String compare(String name, List<Map<String, Integer>> a, List<Map<String, Integer>> b) {
        java.util.Set<String> keys = new java.util.TreeSet<>();
        a.forEach(m -> keys.addAll(m.keySet()));
        b.forEach(m -> keys.addAll(m.keySet()));
        keys.add("*");
        StringBuilder out = new StringBuilder();
        for (String k : keys) {
            double[] sa = stats(a, k), sb = stats(b, k);
            double se = Math.sqrt(sa[1] / a.size() + sb[1] / b.size());
            double diff = Math.abs(sa[0] - sb[0]);
            double z = se == 0 ? (diff == 0 ? 0 : 99) : diff / se;
            if (z > 4) out.append(String.format("%s %s mean %.3f vs vanilla %.3f (z %.1f) ", name, k, sa[0], sb[0], z));
        }
        return out.isEmpty() ? null : out.toString();
    }

    private static double[] stats(List<Map<String, Integer>> list, String key) {
        double sum = 0, sq = 0;
        for (Map<String, Integer> m : list) {
            double v = key.equals("*") ? m.values().stream().mapToInt(Integer::intValue).sum() : m.getOrDefault(key, 0);
            sum += v;
            sq += v * v;
        }
        double n = list.size(), mean = sum / n;
        return new double[] {mean, Math.max(0, sq / n - mean * mean)};
    }

    // ---------------------------------------------------------------------------------------------------- spam

    private static void spam(Script s) {
        int[] base = new int[2];
        s.server(srv -> {
            ServerLevel l = srv.overworld();
            ServerPlayer p = player(srv);
            clean(l);
            stand(p);
            p.getInventory().clearContent();
            ripeField(l, ripeWheat());
            cmd(srv, "harvestsweep tune cooldown 0");
            Sweeps.clearCooldown(p);
            ItemStack hoe = new ItemStack(Items.NETHERITE_HOE);
            p.setItemInHand(InteractionHand.MAIN_HAND, hoe);
            base[0] = Sweeps.harvestedTotal;
            base[1] = Sweeps.sweepsStarted;
            for (int i = 0; i < 20; i++) {
                Sweeps.clearCooldown(p);
                p.gameMode.useItemOn(p, l, hoe, InteractionHand.MAIN_HAND, hit(new BlockPos(0, Y + 1, 1)));
            }
        }).waitTicks(14);
        s.server(srv -> {
            ServerLevel l = srv.overworld();
            ServerPlayer p = player(srv);
            int taken = 0, wrong = 0;
            StringBuilder where = new StringBuilder();
            for (int x = -10; x <= 10; x++) for (int z = 1; z <= 13; z++) {
                boolean inBand = Math.abs(x) <= 3 && z >= 1 && z <= 3;
                int a = age(l, new BlockPos(x, Y + 1, z));
                if (inBand && a == 0) taken++;
                else if (inBand || a != 7) {
                    wrong++;
                    where.append(x).append(',').append(z).append('=').append(a).append(' ');
                }
            }
            String f = null;
            if (Sweeps.sweepsStarted - base[1] != 1) f = (Sweeps.sweepsStarted - base[1]) + " sweeps started for 20 clicks";
            else if (taken != 21 || wrong != 0) f = taken + " of 21 taken, " + wrong + " cells wrong: " + where;
            else if (Sweeps.harvestedTotal - base[0] != 21) f = (Sweeps.harvestedTotal - base[0]) + " harvests for 21 crops";
            else if (p.getMainHandItem().getDamageValue() != 1) f = "hoe damage " + p.getMainHandItem().getDamageValue() + " for one sweep";
            FAIL[0] = f;
            cmd(srv, "harvestsweep tune cooldown 10");
        });
        report(s, "spam/each_crop_once");
        // death in the middle of a wave: the rest lands as plain ground items, nothing in the dead player's hands
        s.server(srv -> {
            ServerLevel l = srv.overworld();
            ServerPlayer p = player(srv);
            clean(l);
            p.getInventory().clearContent();
            ripeField(l, ripeWheat());
            Sweeps.clearCooldown(p);
            ItemStack hoe = new ItemStack(Items.NETHERITE_HOE);
            p.setItemInHand(InteractionHand.MAIN_HAND, hoe);
            p.gameMode.useItemOn(p, l, hoe, InteractionHand.MAIN_HAND, hit(new BlockPos(0, Y + 1, 1)));
            p.kill(l);
        }).waitTicks(12);
        s.server(srv -> {
            ServerLevel l = srv.overworld();
            ServerPlayer p = player(srv);
            int ground = 0, taken = 0;
            for (ItemEntity e : l.getEntitiesOfClass(ItemEntity.class, ALL)) ground += e.getItem().getCount();
            for (int x = -3; x <= 3; x++) for (int z = 1; z <= 3; z++) if (age(l, new BlockPos(x, Y + 1, z)) == 0) taken++;
            String f = null;
            if (ground == 0) f = "no ground items after the player died mid-wave";
            else if (taken != 21) f = "wave left " + (21 - taken) + " crops standing";
            else if (Sweeps.pendingWaves(l) != 0) f = "wave still pending";
            FAIL[0] = f;
            clean(l);
        });
        report(s, "spam/death_mid_wave");
        s.run(mc -> {
            if (mc.player.isDeadOrDying() || mc.gui.screen() instanceof net.minecraft.client.gui.screens.DeathScreen) mc.player.respawn();
        }).until("respawn", 400, mc -> mc.player != null && mc.player.isAlive() && mc.gui.screen() == null).waitTicks(20)
            .server(srv -> {
                player(srv).getInventory().clearContent();
                stand(player(srv));
            }).waitTicks(10);
    }

    // ---------------------------------------------------------------------------------------------------- decor

    private static void decor(Script s) {
        Map<BlockPos, BlockState> before = new HashMap<>();
        s.server(srv -> {
            ServerLevel l = srv.overworld();
            ServerPlayer p = player(srv);
            clean(l);
            stand(p);
            p.getInventory().clearContent();
            ripeField(l, ripeWheat());
            BlockState grass = Blocks.GRASS_BLOCK.defaultBlockState();
            List<BlockState> decor = List.of(
                Blocks.PUMPKIN.defaultBlockState(),
                Blocks.CARVED_PUMPKIN.defaultBlockState(),
                Blocks.MELON.defaultBlockState(),
                Blocks.JACK_O_LANTERN.defaultBlockState(),
                Blocks.POPPY.defaultBlockState(),
                Blocks.SWEET_BERRY_BUSH.defaultBlockState().setValue(SweetBerryBushBlock.AGE, 2),
                Blocks.SWEET_BERRY_BUSH.defaultBlockState().setValue(SweetBerryBushBlock.AGE, 1),
                Blocks.TORCHFLOWER.defaultBlockState(),
                Blocks.TORCHFLOWER_CROP.defaultBlockState(),
                Blocks.WHEAT.defaultBlockState().setValue(CropBlock.AGE, 4),
                Blocks.CARROTS.defaultBlockState().setValue(CropBlock.AGE, 6),
                Blocks.SHORT_GRASS.defaultBlockState(),
                Blocks.FERN.defaultBlockState(),
                Blocks.BAMBOO.defaultBlockState());
            int i = 0;
            for (BlockState d : decor) {
                int x = -3 + (i % 7), z = 3 + (i / 7);
                BlockPos pos = new BlockPos(x, Y + 1, z);
                l.setBlock(pos.below(), grass, 2);
                l.setBlock(pos, d, 2);
                i++;
            }
            for (int x = -6; x <= 6; x++) for (int z = 0; z <= 8; z++) {
                BlockPos pos = new BlockPos(x, Y + 1, z);
                before.put(pos, l.getBlockState(pos));
                before.put(pos.below(), l.getBlockState(pos.below()));
            }
            Sweeps.clearCooldown(p);
            ItemStack hoe = new ItemStack(Items.NETHERITE_HOE);
            p.setItemInHand(InteractionHand.MAIN_HAND, hoe);
            p.gameMode.useItemOn(p, l, hoe, InteractionHand.MAIN_HAND, hit(new BlockPos(0, Y + 1, 2)));
        }).waitTicks(14);
        s.server(srv -> {
            ServerLevel l = srv.overworld();
            StringBuilder bad = new StringBuilder();
            int taken = 0;
            for (Map.Entry<BlockPos, BlockState> e : before.entrySet()) {
                BlockState was = e.getValue(), now = l.getBlockState(e.getKey());
                boolean ripeWas = was.is(Blocks.WHEAT) && was.getValue(CropBlock.AGE) == 7 && Math.abs(e.getKey().getX()) <= 3
                    && e.getKey().getZ() >= 2 && e.getKey().getZ() <= 4;
                if (ripeWas) {
                    if (now.is(Blocks.WHEAT) && now.getValue(CropBlock.AGE) == 0) taken++;
                    else bad.append(e.getKey().toShortString()).append(" ripe wheat is ").append(now).append("; ");
                } else if (now != was) {
                    bad.append(e.getKey().toShortString()).append(' ').append(was).append(" -> ").append(now).append("; ");
                }
            }
            if (taken == 0) bad.append("nothing was harvested; ");
            FAIL[0] = bad.isEmpty() ? null : bad.toString();
        });
        report(s, "decor/untouched");
    }

    // ---------------------------------------------------------------------------------------------------- hands

    private enum H {
        EMPTY(() -> ItemStack.EMPTY), HOE(() -> new ItemStack(Items.IRON_HOE)), BREAD(() -> new ItemStack(Items.BREAD, 8)),
        SHIELD(() -> new ItemStack(Items.SHIELD)), PEARL(() -> new ItemStack(Items.ENDER_PEARL, 8)),
        COBBLE(() -> new ItemStack(Items.COBBLESTONE, 8)), TORCH(() -> new ItemStack(Items.TORCH, 8)),
        BONE_MEAL(() -> new ItemStack(Items.BONE_MEAL, 8)), SEEDS(() -> new ItemStack(Items.WHEAT_SEEDS, 8)),
        CARROT(() -> new ItemStack(Items.CARROT, 8));

        final Supplier<ItemStack> make;

        H(Supplier<ItemStack> make) {
            this.make = make;
        }
    }

    /** What one simulated right-click did. */
    private record Obs(boolean harvested, boolean swing, boolean using, boolean pearl, boolean placed, int offCount, int mainCount, int food) {}

    private static Obs click(MinecraftServer srv, H main, H off, boolean sneak, GameType mode) {
        ServerLevel l = srv.overworld();
        ServerPlayer p = player(srv);
        clean(l);
        p.stopUsingItem();
        p.getInventory().clearContent();
        p.setGameMode(mode);
        stand(p);
        p.setShiftKeyDown(sneak);
        p.getFoodData().setFoodLevel(10);
        l.setBlock(CROP.above(), Blocks.AIR.defaultBlockState(), 2);
        l.setBlock(CROP, ripeWheat(), 2);
        p.setItemInHand(InteractionHand.MAIN_HAND, main.make.get());
        p.setItemInHand(InteractionHand.OFF_HAND, off.make.get());
        Sweeps.clearCooldown(p);
        BlockHitResult hit = hit(CROP);
        InteractionResult r1 = p.gameMode.useItemOn(p, l, p.getMainHandItem(), InteractionHand.MAIN_HAND, hit);
        // a vanilla client predicted PASS: it uses the main item, then repeats the click with the offhand
        if (!p.getMainHandItem().isEmpty()) p.gameMode.useItem(p, l, p.getMainHandItem(), InteractionHand.MAIN_HAND);
        p.gameMode.useItemOn(p, l, p.getOffhandItem(), InteractionHand.OFF_HAND, hit);
        if (!p.getOffhandItem().isEmpty()) p.gameMode.useItem(p, l, p.getOffhandItem(), InteractionHand.OFF_HAND);
        Sweeps.finishAll(l);
        Obs o = new Obs(age(l, CROP) == 0, r1 instanceof InteractionResult.Success su && su.swingSource() == InteractionResult.SwingSource.SERVER_ONLY,
            p.isUsingItem(), !l.getEntitiesOfClass(ThrownEnderpearl.class, ALL).isEmpty(), !l.getBlockState(CROP.above()).isAir(),
            p.getOffhandItem().getCount(), p.getMainHandItem().getCount(), p.getFoodData().getFoodLevel());
        p.stopUsingItem();
        p.setShiftKeyDown(false);
        p.setGameMode(GameType.SURVIVAL);
        return o;
    }

    private static void hands(Script s) {
        s.server(srv -> {
            ServerLevel l = srv.overworld();
            StringBuilder bad = new StringBuilder();
            int cases = 0;
            // baseline: the mod switched off, i.e. what vanilla does with the same clicks
            Map<String, Obs> vanilla = new HashMap<>();
            Config cfg = Config.get();
            cfg.single = false;
            cfg.sweep = false;
            for (H m : H.values()) for (H o : H.values()) vanilla.put(m + "/" + o, click(srv, m, o, false, GameType.SURVIVAL));
            Obs vSneak = click(srv, H.EMPTY, H.BREAD, true, GameType.SURVIVAL);
            Obs vSpec = click(srv, H.EMPTY, H.BREAD, false, GameType.SPECTATOR);
            cfg.single = true;
            cfg.sweep = true;
            for (H m : H.values()) {
                for (H o : H.values()) {
                    cases++;
                    Obs got = click(srv, m, o, false, GameType.SURVIVAL);
                    boolean farm = m == H.SEEDS || m == H.CARROT;
                    boolean ours = m == H.EMPTY || m == H.HOE || farm;
                    String id = m + "/" + o;
                    if (ours) {
                        // table: empty or a farm item -> single (or the offhand hoe sweeps), hoe -> sweep; the follow-up is refused
                        boolean ok = got.harvested() && got.swing() && !got.using() && !got.pearl() && !got.placed()
                            && (o == H.SEEDS || got.offCount() == o.make.get().getCount()) && got.food() == 10;
                        if (!ok) bad.append(id).append(" should harvest, swing, and leave the offhand alone: ").append(got).append("; ");
                    } else if (!got.equals(vanilla.get(id))) {
                        bad.append(id).append(" differs from vanilla: ").append(got).append(" vs ").append(vanilla.get(id)).append("; ");
                    }
                }
            }
            // switched off, a held seed or carrot is vanilla again; a melon or sugar cane never counts them as a free hand
            cfg.farmItems = false;
            for (H m : new H[] {H.SEEDS, H.CARROT}) {
                cases++;
                Obs got = click(srv, m, H.EMPTY, false, GameType.SURVIVAL);
                if (got.harvested() || !got.equals(vanilla.get(m + "/" + H.EMPTY))) bad.append("farm items off, ").append(m).append(": ").append(got).append("; ");
            }
            cfg.farmItems = true;
            for (ItemStack held : new ItemStack[] {new ItemStack(Items.WHEAT_SEEDS), new ItemStack(Items.SUGAR_CANE)}) {
                for (BlockState plant : new BlockState[] {Blocks.MELON.defaultBlockState(), Blocks.SUGAR_CANE.defaultBlockState()}) {
                    cases++;
                    if (CropKind.handFree(held, plant, true)) bad.append(held).append(" counts as a free hand on ").append(plant).append("; ");
                }
            }
            cases += 3;
            Obs sneak = click(srv, H.EMPTY, H.BREAD, true, GameType.SURVIVAL);
            if (!sneak.equals(vSneak) || sneak.harvested()) bad.append("sneak: ").append(sneak).append(" vs ").append(vSneak).append("; ");
            Obs sneakHoe = click(srv, H.HOE, H.EMPTY, true, GameType.SURVIVAL);
            if (sneakHoe.harvested()) bad.append("sneak with a hoe harvested; ");
            Obs spec = click(srv, H.EMPTY, H.BREAD, false, GameType.SPECTATOR);
            if (!spec.equals(vSpec) || spec.harvested()) bad.append("spectator: ").append(spec).append(" vs ").append(vSpec).append("; ");
            Obs adv = click(srv, H.EMPTY, H.BREAD, false, GameType.ADVENTURE);
            if (adv.harvested() || adv.using()) bad.append("adventure: ").append(adv).append("; ");
            // creative: harvests and replants, no drops
            ServerPlayer p = player(srv);
            Obs cre = click(srv, H.EMPTY, H.EMPTY, false, GameType.CREATIVE);
            if (!cre.harvested() || !l.getEntitiesOfClass(ItemEntity.class, ALL).isEmpty()) bad.append("creative: ").append(cre).append(" ground items ").append(l.getEntitiesOfClass(ItemEntity.class, ALL).size()).append("; ");
            // unripe crop is vanilla
            p.setGameMode(GameType.SURVIVAL);
            l.setBlock(CROP, Blocks.WHEAT.defaultBlockState().setValue(CropBlock.AGE, 3), 2);
            p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            InteractionResult r = p.gameMode.useItemOn(p, l, ItemStack.EMPTY, InteractionHand.MAIN_HAND, hit(CROP));
            if (r.consumesAction() || age(l, CROP) != 3) bad.append("unripe crop was touched: ").append(r).append("; ");
            // a spectator's click does not leak into the guard window either
            Sweeps.clearCooldown(p);
            clean(l);
            p.getInventory().clearContent();
            FAIL[0] = bad.isEmpty() ? null : (cases + " cases: " + bad);
            HANDS_CASES[0] = cases;
        }).waitTicks(5);
        report(s, "hands/table");
    }

    private static final int[] HANDS_CASES = {0};

    // ---------------------------------------------------------------------------------------------------- perf

    private static void perf(Script s) {
        List<Double> samples = new ArrayList<>();
        int total = 80, warm = 20;
        int[] done = {0};
        s.server(srv -> {
            ServerLevel l = srv.overworld();
            ServerPlayer p = player(srv);
            clean(l);
            stand(p);
            p.getInventory().clearContent();
            cmd(srv, "gamerule block_drops false");
            p.getInventory().add(new ItemStack(Items.WHEAT_SEEDS, 64));
        });
        for (int i = 0; i < total; i++) {
            s.server(srv -> {
                ServerLevel l = srv.overworld();
                ServerPlayer p = player(srv);
                clean(l);
                for (int x = -3; x <= 3; x++) for (int z = 1; z <= 3; z++) l.setBlock(new BlockPos(x, Y + 1, z), ripeWheat(), 2);
                p.getInventory().clearContent();
                ItemStack hoe = new ItemStack(Items.NETHERITE_HOE);
                p.setItemInHand(InteractionHand.MAIN_HAND, hoe);
                p.getInventory().add(new ItemStack(Items.WHEAT_SEEDS, 64));
                Sweeps.clearCooldown(p);
                InteractionResult pr = p.gameMode.useItemOn(p, l, hoe, InteractionHand.MAIN_HAND, hit(new BlockPos(0, Y + 1, 1)));
                if (done[0] == 0) io.github.profetgit.harvestsweep.HarvestSweep.LOG.info("[perf] click -> {} check {} state {} pos {} shift {} mode {}", pr, Harvester.check(l, p, new BlockPos(0, Y + 1, 1)),
                    l.getBlockState(new BlockPos(0, Y + 1, 1)), p.position(), p.isShiftKeyDown(), p.gameMode());
                Sweeps.lastWaveNanos = 0;
                Sweeps.totalWaveNanos = 0;
                Sweeps.waveTicks = 0;
                done[0]++;
            }).waitTicks(6).server(srv -> {
                if (done[0] > warm && Sweeps.waveTicks > 0) samples.add(Sweeps.totalWaveNanos / 1e6 / Sweeps.waveTicks);
                if (done[0] == 1) io.github.profetgit.harvestsweep.HarvestSweep.LOG.info("[perf] first sweep: started {} waveTicks {} pending {} wheat {}", Sweeps.sweepsStarted, Sweeps.waveTicks, Sweeps.pendingWaves(srv.overworld()), age(srv.overworld(), new BlockPos(0, Y + 1, 1)));
            });
        }
        s.server(srv -> {
            cmd(srv, "gamerule block_drops true");
            samples.sort(null);
            double median = samples.isEmpty() ? 99 : samples.get(samples.size() / 2);
            double p95 = samples.isEmpty() ? 99 : samples.get((int) (samples.size() * 0.95));
            SelfTest.record("perf/netherite_sweep_ms_per_wave_tick", median <= 0.2,
                String.format("median %.3f ms, p95 %.3f ms over %d sweeps (limit 0.2)", median, p95, samples.size()));
        });
    }

    // ---------------------------------------------------------------------------------------------------- multiplayer

    private static final BlockPos MP_CROP = new BlockPos(0, Y + 1, 1);
    private static boolean click(Minecraft mc) {
        ((io.github.profetgit.harvestsweep.mixin.MinecraftAccessor) mc).harvestsweep$startUseItem();
        return true;
    }

    private static void say(Minecraft mc, String command) {
        mc.player.connection.sendCommand(command);
    }

    private static void aim(Minecraft mc, BlockPos at) {
        Vec3 eye = mc.player.getEyePosition();
        Vec3 t = Vec3.atCenterOf(at).add(0, 0.2, 0);
        double dx = t.x - eye.x, dy = t.y - eye.y, dz = t.z - eye.z;
        mc.player.setYRot((float) Math.toDegrees(Math.atan2(-dx, dz)));
        mc.player.setXRot((float) -Math.toDegrees(Math.atan2(dy, Math.hypot(dx, dz))));
    }

    /**
     * The client of dev/server/mp.py: it clicks the way a player's client does (Minecraft.startUseItem on the crosshair
     * target) and reports what it saw. It never sends anything a vanilla client would not: the mod's client side is an empty stub.
     */
    static Script multiplayer(String role) {
        if (role.equals("modded")) return ClientScenes.multiplayer();
        Script s = new Script();
        int[] ticks = {0};
        boolean[] swung = {false};
        int[] fed = {20};
        s.until("join", 2400, mc -> mc.player != null && mc.level != null && mc.gui.screen() == null).waitTicks(40);
        s.run(mc -> io.github.profetgit.harvestsweep.HarvestSweep.LOG.info("HS-MP {} ready", role));
        s.until("platform", 2400, mc -> mc.level.getBlockState(new BlockPos(0, Y - 1, 0)).is(Blocks.STONE) && mc.level.getBlockState(MP_CROP).is(Blocks.WHEAT));
        List<String[]> rounds = List.of(
            new String[] {"single_offhand_block", "item replace entity @s weapon.mainhand with minecraft:air|item replace entity @s weapon.offhand with minecraft:cobblestone 8", "single"},
            new String[] {"single_offhand_food", "item replace entity @s weapon.mainhand with minecraft:air|item replace entity @s weapon.offhand with minecraft:bread 8|effect give @s minecraft:hunger 1 0 true", "single"},
            new String[] {"sweep_offhand_pearl", "item replace entity @s weapon.mainhand with minecraft:netherite_hoe|item replace entity @s weapon.offhand with minecraft:ender_pearl 8", "sweep"},
            new String[] {"single_offhand_shield", "item replace entity @s weapon.mainhand with minecraft:air|item replace entity @s weapon.offhand with minecraft:shield", "single"},
            // last: it leaves the player hungry. Beetroot is food the client eats through a second packet
            new String[] {"single_main_beetroot", "item replace entity @s weapon.mainhand with minecraft:beetroot 8|item replace entity @s weapon.offhand with minecraft:air|difficulty easy|effect give @s minecraft:hunger 4 255 true", "single"});
        for (String[] r : rounds) {
            boolean sweep = r[2].equals("sweep");
            BlockPos crop = sweep ? MP_CROP.east(0) : MP_CROP;
            s.run(mc -> {
                for (String c : r[1].split("\\|")) say(mc, c);
                say(mc, "tp @s 0.5 " + (Y + 1) + " -0.5 0 35");
                say(mc, "fill -10 " + (Y + 1) + " 1 10 " + (Y + 1) + " 13 minecraft:wheat[age=7]");
                swung[0] = false;
            })
                // the hunger effect has to eat through the saturation peaceful left behind
                .waitTicks(r[0].equals("single_main_beetroot") ? 100 : 20).run(mc -> aim(mc, crop)).waitTicks(4)
                .run(mc -> {
                    io.github.profetgit.harvestsweep.HarvestSweep.LOG.info("HS-MP click: hit {} crop {} pos {} rot {}/{} main {} off {}", mc.hitResult instanceof BlockHitResult bh ? bh.getBlockPos() + " " + mc.level.getBlockState(bh.getBlockPos()) : String.valueOf(mc.hitResult), mc.level.getBlockState(MP_CROP), mc.player.position(),
                        mc.player.getYRot(), mc.player.getXRot(), mc.player.getMainHandItem(), mc.player.getOffhandItem());
                    fed[0] = mc.player.getFoodData().getFoodLevel();
                    // the button stays down, so an eat the server accepted would run to its end
                    if (r[0].equals("single_main_beetroot")) mc.options.keyUse.setDown(true);
                    click(mc);
                })
                .each(r[0].equals("single_main_beetroot") ? 42 : 24, mc -> {
                    if (mc.player.isSwinging()) swung[0] = true;
                })
                .check("mp/" + role + "/" + r[0], mc -> {
                    var l = mc.level;
                    var inv = mc.player.getInventory();
                    int gone = 0, total = 0;
                    for (int x = -3; x <= 3; x++) for (int z = 1; z <= 3; z++) {
                        total++;
                        BlockState st = l.getBlockState(new BlockPos(x, Y + 1, z));
                        if (st.is(Blocks.WHEAT) && st.getValue(CropBlock.AGE) == 0) gone++;
                    }
                    if (!sweep && !(l.getBlockState(MP_CROP).getValue(CropBlock.AGE) == 0)) return "crop not harvested (" + l.getBlockState(MP_CROP) + ")";
                    if (sweep && gone < 21) return "sweep took only " + gone + "/" + total;
                    if (!swung[0]) return "own arm never swung";
                    if (!l.getBlockState(MP_CROP.above()).isAir()) return "offhand block was placed above the crop";
                    boolean held = r[0].equals("single_main_beetroot");
                    if (held) mc.options.keyUse.setDown(false);
                    // holding the button, the next click on the replanted crop may eat: vanilla's own behaviour
                    if (!held && mc.player.isUsingItem()) return "client is using the offhand item";
                    if (mc.player.getFoodData().getFoodLevel() != 20 && r[0].contains("food")) return "food changed " + mc.player.getFoodData().getFoodLevel();
                    if (r[0].equals("single_main_beetroot")) {
                        ItemStack beets = mc.player.getMainHandItem();
                        if (fed[0] >= 20) return "the player was not hungry, the round proves nothing";
                        if (mc.player.getFoodData().getFoodLevel() > fed[0]) return "ate the held beetroot: food " + fed[0] + " -> " + mc.player.getFoodData().getFoodLevel();
                        if (!beets.is(Items.BEETROOT) || beets.getCount() != 8) return "main hand is " + beets + ", expected 8 beetroot";
                    }
                    ItemStack off = mc.player.getOffhandItem();
                    if (!off.isEmpty() && off.getCount() != 8 && !off.is(Items.SHIELD)) return "offhand stack is " + off.getCount() + ", expected 8";
                    return null;
                });
        }
        s.run(mc -> io.github.profetgit.harvestsweep.HarvestSweep.LOG.info("HS-MP {} done", role));
        return s;
    }
}
