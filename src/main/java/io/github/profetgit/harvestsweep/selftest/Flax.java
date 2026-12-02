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
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/** Scene {@code flax}: the real Supplementaries flax, a two-block crop (needs the addon "supplementaries"). */
final class Flax {
    private static final String[] FAIL = {null};
    private static final AABB ALL = new AABB(-30, Y - 2, -10, 30, Y + 8, 30);
    private static final BlockPos AT = new BlockPos(0, Y + 1, 1);

    private Flax() {
    }

    private static Block block(String path) {
        for (Block b : BuiltInRegistries.BLOCK) if (BuiltInRegistries.BLOCK.getKey(b).toString().equals(path)) return b;
        return null;
    }

    private static Item item(String path) {
        for (Item i : BuiltInRegistries.ITEM) if (BuiltInRegistries.ITEM.getKey(i).toString().equals(path)) return i;
        return null;
    }

    private static BlockState state(Block b, int age, DoubleBlockHalf half) {
        BlockState s = b.defaultBlockState().setValue(BlockStateProperties.DOUBLE_BLOCK_HALF, half);
        for (var p : s.getProperties()) if (p instanceof IntegerProperty ip && p.getName().equals("age")) s = s.setValue(ip, age);
        return s;
    }

    private static int age(BlockState s) {
        for (var p : s.getProperties()) if (p instanceof IntegerProperty ip && p.getName().equals("age")) return s.getValue(ip);
        return -1;
    }

    /** A 9 x 4 patch of flax at {@code age}; from 4 on it has its upper half. */
    private static void field(ServerLevel l, Block b, int age) {
        for (int x = -10; x <= 10; x++) for (int z = 1; z <= 13; z++) {
            l.setBlock(new BlockPos(x, Y + 2, z), Blocks.AIR.defaultBlockState(), 2 | 16);
            l.setBlock(new BlockPos(x, Y + 1, z), Blocks.AIR.defaultBlockState(), 2 | 16);
            l.setBlock(new BlockPos(x, Y, z), Scenarios.farmland(), 2 | 16);
        }
        for (int x = -4; x <= 4; x++) for (int z = 1; z <= 4; z++) {
            l.setBlock(new BlockPos(x, Y + 1, z), state(b, age, DoubleBlockHalf.LOWER), 2 | 16);
            if (age >= 4) l.setBlock(new BlockPos(x, Y + 2, z), state(b, age, DoubleBlockHalf.UPPER), 2 | 16);
        }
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

    private static int have(ServerLevel l, ServerPlayer p, Item item) {
        int n = count(p, item);
        for (ItemEntity e : l.getEntitiesOfClass(ItemEntity.class, ALL)) if (e.getItem().is(item)) n += e.getItem().getCount();
        return n;
    }

    /** Lower halves at age 0 with nothing above, and ripe pairs still whole; anything else is a broken plant. */
    private static String tally(net.minecraft.world.level.Level l, Block b, int[] out) {
        for (int x = -4; x <= 4; x++) for (int z = 1; z <= 4; z++) {
            BlockState low = l.getBlockState(new BlockPos(x, Y + 1, z)), up = l.getBlockState(new BlockPos(x, Y + 2, z));
            if (low.is(b) && age(low) == 0 && up.isAir()) out[0]++;
            else if (low.is(b) && age(low) == 7 && up.is(b)) out[1]++;
            else return "broken plant at " + x + "," + z + ": " + low + " under " + up;
        }
        return null;
    }

    static void add(Script s) {
        s.waitTicks(20);
        s.server(srv -> {
            Block flax = block("supplementaries:flax");
            if (flax == null) {
                FAIL[0] = "Supplementaries is not loaded";
                return;
            }
            Item crop = item("supplementaries:flax"), seeds = item("supplementaries:flax_seeds");
            ServerLevel l = srv.overworld();
            ServerPlayer p = player(srv);
            StringBuilder bad = new StringBuilder();

            reset(srv, new ItemStack(Items.IRON_HOE));
            field(l, flax, 7);
            InteractionResult r = Hook.decide(p, l, AT);
            Sweeps.finishAll(l);
            int[] n = new int[2];
            String broken = tally(l, flax, n);
            if (broken != null) bad.append("hoe: ").append(broken).append("; ");
            if (!r.consumesAction() || n[0] != 10) bad.append("hoe took ").append(n[0]).append(" (").append(r).append("); ");
            // 10 plants: one flax each, 1-3 seeds from the bonus pool each (one seed replants)
            int got = have(l, p, crop), sd = have(l, p, seeds);
            if (got != 10 || sd > 30) bad.append("hoe gave ").append(got).append(" flax, ").append(sd).append(" seeds; ");

            for (int up = 0; up < 2; up++) {
                reset(srv, ItemStack.EMPTY);
                field(l, flax, 7);
                r = Hook.decide(p, l, AT.above(up));
                n = new int[2];
                broken = tally(l, flax, n);
                if (broken != null) bad.append("hand: ").append(broken).append("; ");
                if (!r.consumesAction() || n[0] != 1 || have(l, p, crop) != 1) bad.append(up == 0 ? "hand on lower" : "hand on upper").append(" took ").append(n[0]).append(", flax ").append(have(l, p, crop)).append(" (").append(r).append("); ");
            }

            for (int young : new int[] {2, 5}) {
                reset(srv, new ItemStack(Items.IRON_HOE));
                field(l, flax, young);
                BlockState before = l.getBlockState(AT);
                r = Hook.decide(p, l, AT);
                Sweeps.finishAll(l);
                if (r != InteractionResult.PASS || l.getBlockState(AT) != before) bad.append("unripe age ").append(young).append(" touched (").append(r).append("); ");
            }
            FAIL[0] = bad.isEmpty() ? null : bad.toString();
        });
        s.check("flax/server", mc -> {
            String f = FAIL[0];
            FAIL[0] = null;
            return f;
        });
        for (String style : List.of("pop", "cut")) {
            s.server(srv -> {
                Block flax = block("supplementaries:flax");
                if (flax == null) return;
                Scenarios.cmd(srv, "time set 6000");
                reset(srv, new ItemStack(Items.NETHERITE_HOE));
                field(srv.overworld(), flax, 7);
                player(srv).connection.teleport(0.5, Y + 1, -1.2, 0, 30);
            }).waitTicks(60).run(mc -> {
                io.github.profetgit.harvestsweep.client.ClientConfig.get().harvestAnimation = style;
                Stalks.reset();
                Stalks.started = Stalks.finished = 0;
            });
            s.capture("flax_" + style, 90);
            s.waitTicks(6).run(mc -> mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(AT), Direction.UP, AT, false)));
            s.waitTicks(100).check("flax/client_" + style, mc -> {
                Block flax = block("supplementaries:flax");
                if (flax == null) return "Supplementaries is not loaded";
                int[] n = new int[2];
                String broken = tally(mc.level, flax, n);
                if (broken != null) return broken;
                if (n[0] == 0 || Stalks.started != n[0] * 2 || Stalks.finished != Stalks.started || Stalks.live() != 0) return "replanted " + n[0] + ", stalks " + Stalks.started + "/" + Stalks.finished + " live " + Stalks.live();
                return null;
            });
        }
        s.run(mc -> io.github.profetgit.harvestsweep.client.ClientConfig.get().harvestAnimation = "pop");
    }
}
