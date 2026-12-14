package io.github.profetgit.harvestsweep.selftest;

import static io.github.profetgit.harvestsweep.selftest.Scenarios.Y;
import static io.github.profetgit.harvestsweep.selftest.Scenarios.clean;
import static io.github.profetgit.harvestsweep.selftest.Scenarios.count;
import static io.github.profetgit.harvestsweep.selftest.Scenarios.player;
import static io.github.profetgit.harvestsweep.selftest.Scenarios.stand;

import io.github.profetgit.harvestsweep.client.anim.Stalks;
import io.github.profetgit.harvestsweep.sweep.Hook;
import io.github.profetgit.harvestsweep.sweep.Sweeps;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/** Scene {@code kaleidoscope}: Kaleidoscope Cookery's three-block rice and its self-picking tomato (needs the addon "kaleidoscope"). */
final class Kaleidoscope {
    private static final AABB ALL = new AABB(-30, Y - 2, -10, 30, Y + 8, 30);
    private static final BlockPos AT = new BlockPos(0, Y + 1, 1);
    private static final List<String> BAD = new java.util.ArrayList<>();
    private static int dry;

    private Kaleidoscope() {
    }

    private static Block block(String path) {
        for (Block b : BuiltInRegistries.BLOCK) if (BuiltInRegistries.BLOCK.getKey(b).toString().equals("kaleidoscope_cookery:" + path)) return b;
        return null;
    }

    private static Item item(String path) {
        for (Item i : BuiltInRegistries.ITEM) if (BuiltInRegistries.ITEM.getKey(i).toString().equals("kaleidoscope_cookery:" + path)) return i;
        return null;
    }

    private static BlockState with(BlockState s, String name, int value) {
        for (var p : s.getProperties()) if (p instanceof IntegerProperty ip && p.getName().equals(name)) s = s.setValue(ip, value);
        return s;
    }

    private static int value(BlockState s, String name) {
        for (var p : s.getProperties()) if (p instanceof IntegerProperty ip && p.getName().equals(name)) return s.getValue(ip);
        return -1;
    }

    private static void clear(ServerLevel l) {
        for (int x = -10; x <= 10; x++) for (int z = 0; z <= 13; z++) {
            for (int y = 3; y >= 1; y--) l.setBlock(new BlockPos(x, Y + y, z), Blocks.AIR.defaultBlockState(), 2 | 16);
            l.setBlock(new BlockPos(x, Y, z), z == 0 ? Blocks.STONE.defaultBlockState() : Scenarios.farmland(), 2 | 16);
        }
    }

    /** A 9 x 4 paddy of rice: the base waterlogged, two blocks above it, a stone rim holding the water. */
    private static void paddy(ServerLevel l, int age) {
        clear(l);
        Block rice = block("rice_crop");
        for (int x = -5; x <= 5; x++) for (int z = 0; z <= 5; z++) {
            if (x == -5 || x == 5 || z == 0 || z == 5) {
                l.setBlock(new BlockPos(x, Y + 1, z), Blocks.STONE.defaultBlockState(), 2 | 16);
                continue;
            }
            for (int n = 0; n < 3; n++) {
                BlockState s = with(with(rice.defaultBlockState(), "age", age), "location", n);
                if (n == 0) s = s.setValue(BlockStateProperties.WATERLOGGED, true);
                l.setBlock(new BlockPos(x, Y + 1 + n, z), s, 2 | 16);
            }
        }
    }

    private static void tomatoes(ServerLevel l, int age) {
        clear(l);
        Block b = block("tomato_crop");
        for (int x = -4; x <= 4; x++) for (int z = 1; z <= 4; z++) l.setBlock(new BlockPos(x, Y + 1, z), with(b.defaultBlockState(), "age", age), 2 | 16);
    }

    /** Harvested plants (all three at age 0 over water) and ripe ones; anything else is a broken plant. */
    private static String rice(Level l, int[] out) {
        Block rice = block("rice_crop");
        for (int x = -4; x <= 4; x++) for (int z = 1; z <= 4; z++) {
            int age = -1;
            for (int n = 0; n < 3; n++) {
                BlockState s = l.getBlockState(new BlockPos(x, Y + 1 + n, z));
                if (!s.is(rice) || value(s, "location") != n || n > 0 && value(s, "age") != age || n == 0 && !s.getValue(BlockStateProperties.WATERLOGGED)) {
                    return "broken rice at " + x + "," + z + " block " + n + ": " + s;
                }
                age = value(s, "age");
            }
            if (age == 0) out[0]++;
            else if (age == 7) out[1]++;
            else return "rice at " + x + "," + z + " has age " + age;
        }
        return null;
    }

    /** Picked tomatoes stay at age 5 (the mod's own pick), untouched ones at 7. */
    private static String tomato(Level l, int[] out) {
        Block b = block("tomato_crop");
        for (int x = -4; x <= 4; x++) for (int z = 1; z <= 4; z++) {
            BlockState s = l.getBlockState(new BlockPos(x, Y + 1, z));
            int age = value(s, "age");
            if (s.is(b) && age == 5) out[0]++;
            else if (!s.is(b) || age != 7) return "tomato at " + x + "," + z + " is " + s + " (want age 5 picked, or 7)";
        }
        return null;
    }

    private static void reset(net.minecraft.server.MinecraftServer srv, ItemStack held) {
        ServerPlayer p = player(srv);
        p.setGameMode(GameType.SURVIVAL);
        clean(srv.overworld());
        stand(p);
        p.getInventory().clearContent();
        p.setItemInHand(InteractionHand.MAIN_HAND, held);
        Sweeps.clearCooldown(p);
        Sweeps.clearMessages(p);
    }

    private static int have(ServerLevel l, ServerPlayer p, String path) {
        Item item = item(path);
        int n = count(p, item);
        for (ItemEntity e : l.getEntitiesOfClass(ItemEntity.class, ALL)) if (e.getItem().is(item)) n += e.getItem().getCount();
        return n;
    }

    /** A whole right-click as the server runs it: the mod's hook, then the block's own use. */
    private static void click(net.minecraft.server.MinecraftServer srv, BlockPos at) {
        ServerPlayer p = player(srv);
        p.gameMode.useItemOn(p, srv.overworld(), p.getMainHandItem(), InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(at), Direction.UP, at, false));
    }

    private static boolean loaded() {
        return block("rice_crop") != null;
    }

    private static void report(Script s, String name) {
        s.check(name, mc -> {
            String f = loaded() ? BAD.isEmpty() ? null : String.join("; ", BAD) : "Kaleidoscope Cookery is not loaded";
            BAD.clear();
            return f;
        });
    }

    static void add(Script s) {
        s.waitTicks(20);
        for (int level = 0; level < 2; level++) {
            int up = level;
            s.server(srv -> {
                if (!loaded()) return;
                ServerLevel l = srv.overworld();
                reset(srv, new ItemStack(Items.IRON_HOE));
                paddy(l, 7);
                Hook.decide(player(srv), l, AT.above(up));
                Sweeps.finishAll(l);
                int[] n = new int[2];
                String broken = rice(l, n);
                if (broken != null) BAD.add(broken);
                int got = have(l, player(srv), "rice_panicle");
                if (n[0] < 10 || got < 2 * n[0] || got > 4 * n[0]) BAD.add("replanted " + n[0] + ", panicles " + got + ", last message " + Sweeps.lastMessageKey);
            });
            report(s, "kaleidoscope/rice_hoe_block" + up);
        }
        for (int level = 0; level < 3; level++) {
            int up = level;
            s.waitTicks(5).server(srv -> {
                if (!loaded()) return;
                ServerLevel l = srv.overworld();
                reset(srv, ItemStack.EMPTY);
                paddy(l, 7);
                click(srv, AT.above(up));
                int[] n = new int[2];
                String broken = rice(l, n);
                if (broken != null) BAD.add(broken);
                int got = have(l, player(srv), "rice_panicle");
                if (n[0] != 1 || got < 2 || got > 4) BAD.add("replanted " + n[0] + ", panicles " + got);
            });
            report(s, "kaleidoscope/rice_hand_block" + up);
        }
        s.waitTicks(5).server(srv -> {
            if (!loaded()) return;
            ServerLevel l = srv.overworld();
            reset(srv, new ItemStack(Items.IRON_HOE));
            paddy(l, 3);
            Hook.decide(player(srv), l, AT.above());
            Sweeps.finishAll(l);
            for (int n = 0; n < 3; n++) if (value(l.getBlockState(AT.above(n)), "age") != 3) BAD.add("young rice touched: " + l.getBlockState(AT.above(n)));
        });
        report(s, "kaleidoscope/rice_young");
        s.server(srv -> {
            if (!loaded()) return;
            ServerLevel l = srv.overworld();
            reset(srv, new ItemStack(Items.IRON_HOE));
            tomatoes(l, 7);
            Hook.decide(player(srv), l, AT);
            Sweeps.finishAll(l);
            int[] n = new int[1];
            String broken = tomato(l, n);
            if (broken != null) BAD.add(broken);
            int got = have(l, player(srv), "tomato");
            if (n[0] < 10 || got != n[0]) BAD.add("picked " + n[0] + ", tomatoes " + got + ", seeds " + have(l, player(srv), "tomato_seed"));
        });
        report(s, "kaleidoscope/tomato_hoe");
        for (String held : new String[] {"", "tomato_seed"}) {
            s.waitTicks(5).server(srv -> {
                if (!loaded()) return;
                ServerLevel l = srv.overworld();
                reset(srv, held.isEmpty() ? ItemStack.EMPTY : new ItemStack(item(held)));
                tomatoes(l, 7);
                click(srv, AT);
                int[] n = new int[1];
                String broken = tomato(l, n);
                if (broken != null) BAD.add(broken);
                int got = have(l, player(srv), "tomato");
                // the mod's own pick leaves the tomato on the ground
                if (n[0] != 1 || got != 1) BAD.add("picked " + n[0] + ", tomatoes " + got);
            });
            report(s, "kaleidoscope/tomato_" + (held.isEmpty() ? "hand" : "seed_in_hand"));
        }
        for (String[] run : new String[][] {{"rice", "pop"}, {"rice", "cut"}, {"tomato", "pop"}}) {
            boolean isRice = run[0].equals("rice");
            String name = run[0] + "_" + run[1];
            BlockPos at = isRice ? AT.above() : AT;
            s.waitTicks(40).server(srv -> {
                if (!loaded()) return;
                Scenarios.cmd(srv, "time set 6000");
                reset(srv, new ItemStack(Items.NETHERITE_HOE));
                if (isRice) paddy(srv.overworld(), 7);
                else tomatoes(srv.overworld(), 7);
                player(srv).connection.teleport(0.5, isRice ? Y + 2 : Y + 1, isRice ? 0.3 : -1.8, 0, isRice ? 40 : 36);
            }).waitTicks(60).run(mc -> {
                io.github.profetgit.harvestsweep.client.ClientConfig.get().harvestAnimation = run[1];
                Stalks.reset();
                Stalks.started = Stalks.finished = Stalks.fruitPops = 0;
                dry = 0;
            });
            s.capture(name, 90);
            s.waitTicks(6).run(mc -> mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(at), Direction.UP, at, false)));
            s.each(100, mc -> {
                if (!isRice || !loaded()) return;
                for (int x = -4; x <= 4; x++) for (int z = 1; z <= 4; z++) if (mc.level.getFluidState(new BlockPos(x, Y + 1, z)).isEmpty()) dry++;
            });
            s.check("kaleidoscope/client_" + name, mc -> {
                if (!loaded()) return "Kaleidoscope Cookery is not loaded";
                int[] n = new int[2];
                String broken = isRice ? rice(mc.level, n) : tomato(mc.level, n);
                if (broken != null) return broken;
                if (isRice && (n[0] == 0 || Stalks.started != n[0] * 3 || Stalks.finished != Stalks.started || Stalks.live() != 0)) {
                    return "replanted " + n[0] + ", stalks " + Stalks.started + "/" + Stalks.finished + " live " + Stalks.live();
                }
                if (dry != 0) return "the paddy showed dry " + dry + " block-ticks";
                if (!isRice && (n[0] < 10 || Stalks.started != 0 || Stalks.fruitPops < n[0])) return "picked " + n[0] + ", stalks " + Stalks.started + ", fruit hops " + Stalks.fruitPops;
                return null;
            });
        }
        s.run(mc -> io.github.profetgit.harvestsweep.client.ClientConfig.get().harvestAnimation = "pop");
    }
}
