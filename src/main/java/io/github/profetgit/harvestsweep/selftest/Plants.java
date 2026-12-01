package io.github.profetgit.harvestsweep.selftest;

import static io.github.profetgit.harvestsweep.selftest.Scenarios.Y;
import static io.github.profetgit.harvestsweep.selftest.Scenarios.clean;
import static io.github.profetgit.harvestsweep.selftest.Scenarios.count;
import static io.github.profetgit.harvestsweep.selftest.Scenarios.hit;
import static io.github.profetgit.harvestsweep.selftest.Scenarios.platform;
import static io.github.profetgit.harvestsweep.selftest.Scenarios.player;
import static io.github.profetgit.harvestsweep.selftest.Scenarios.stand;

import io.github.profetgit.harvestsweep.Config;
import io.github.profetgit.harvestsweep.sweep.Hook;
import io.github.profetgit.harvestsweep.sweep.Sweeps;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CaveVines;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.SweetBerryBushBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

/** Scene {@code tall}: tall plants are cut above their bottom block; berries are left to vanilla. */
final class Plants {
    private static final String[] FAIL = {null};
    private static final AABB ALL = new AABB(-30, Y - 2, -10, 30, Y + 8, 30);

    private Plants() {
    }

    static void add(Script s) {
        s.waitTicks(20);
        step(s, "tall/cane", (l, p, bad) -> {
            row(l, Blocks.SAND, Blocks.SUGAR_CANE.defaultBlockState(), 2, 3);
            for (int x = -4; x <= 4; x++) l.setBlock(new BlockPos(x, Y, 3), Blocks.WATER.defaultBlockState(), 2);
            hold(p, new ItemStack(Items.NETHERITE_HOE));
            // the top block is clicked: the cut is still above the bottom one
            InteractionResult r = click(l, p, new BlockPos(0, Y + 3, 2));
            if (!r.consumesAction()) bad.append("click ").append(r).append("; ");
            for (int x = -3; x <= 3; x++) column(l, bad, x, 2, Blocks.SUGAR_CANE, 1, 3);
            have(l, p, bad, Items.SUGAR_CANE, 14, 14);
            if (p.getMainHandItem().getDamageValue() != 1) bad.append("wear ").append(p.getMainHandItem().getDamageValue()).append("; ");
        });
        step(s, "tall/one_block_stays", (l, p, bad) -> {
            row(l, Blocks.SAND, Blocks.SUGAR_CANE.defaultBlockState(), 2, 1);
            hold(p, new ItemStack(Items.NETHERITE_HOE));
            InteractionResult r = click(l, p, new BlockPos(0, Y + 1, 2));
            if (r != InteractionResult.PASS) bad.append("click ").append(r).append("; ");
            for (int x = -3; x <= 3; x++) column(l, bad, x, 2, Blocks.SUGAR_CANE, 1, 1);
        });
        step(s, "tall/empty_hand", (l, p, bad) -> {
            row(l, Blocks.GRASS_BLOCK, Blocks.BAMBOO.defaultBlockState(), 2, 5);
            hold(p, ItemStack.EMPTY);
            InteractionResult r = click(l, p, new BlockPos(0, Y + 1, 2));
            if (!r.consumesAction()) bad.append("click ").append(r).append("; ");
            column(l, bad, 0, 2, Blocks.BAMBOO, 1, 5);
            column(l, bad, 1, 2, Blocks.BAMBOO, 5, 5);
            have(l, p, bad, Items.BAMBOO, 4, 4);
        });
        step(s, "tall/bamboo_sweep", (l, p, bad) -> {
            row(l, Blocks.GRASS_BLOCK, Blocks.BAMBOO.defaultBlockState(), 2, 5);
            hold(p, new ItemStack(Items.NETHERITE_HOE));
            click(l, p, new BlockPos(0, Y + 3, 2));
            for (int x = -3; x <= 3; x++) column(l, bad, x, 2, Blocks.BAMBOO, 1, 5);
            have(l, p, bad, Items.BAMBOO, 28, 28);
        });
        step(s, "tall/cactus_and_flower", (l, p, bad) -> {
            for (int x = -2; x <= 2; x += 2) {
                l.setBlock(new BlockPos(x, Y, 2), Blocks.SAND.defaultBlockState(), 2);
                for (int h = 1; h <= 3; h++) l.setBlock(new BlockPos(x, Y + h, 2), Blocks.CACTUS.defaultBlockState(), 2);
            }
            l.setBlock(new BlockPos(0, Y + 4, 2), Blocks.CACTUS_FLOWER.defaultBlockState(), 2);
            hold(p, new ItemStack(Items.NETHERITE_HOE));
            click(l, p, new BlockPos(0, Y + 2, 2));
            for (int x = -2; x <= 2; x += 2) column(l, bad, x, 2, Blocks.CACTUS, 1, 4);
            have(l, p, bad, Items.CACTUS, 6, 6);
            have(l, p, bad, Items.CACTUS_FLOWER, 1, 1);
        });
        step(s, "tall/switched_off", (l, p, bad) -> {
            Config.get().bamboo = false;
            row(l, Blocks.GRASS_BLOCK, Blocks.BAMBOO.defaultBlockState(), 2, 4);
            hold(p, new ItemStack(Items.NETHERITE_HOE));
            InteractionResult r = click(l, p, new BlockPos(0, Y + 2, 2));
            if (r != InteractionResult.PASS) bad.append("click ").append(r).append("; ");
            for (int x = -3; x <= 3; x++) column(l, bad, x, 2, Blocks.BAMBOO, 4, 4);
        });
        step(s, "tall/defaults", (l, p, bad) -> {
            defaults();
            row(l, Blocks.GRASS_BLOCK, Blocks.BAMBOO.defaultBlockState(), 2, 4);
            for (int h = 1; h <= 3; h++) {
                l.setBlock(new BlockPos(5, Y, 2), Blocks.SAND.defaultBlockState(), 2);
                l.setBlock(new BlockPos(5, Y + h, 2), Blocks.CACTUS.defaultBlockState(), 2);
            }
            hold(p, new ItemStack(Items.NETHERITE_HOE));
            for (BlockPos at : new BlockPos[] {new BlockPos(0, Y + 2, 2), new BlockPos(5, Y + 2, 2)}) {
                InteractionResult r = click(l, p, at);
                if (r != InteractionResult.PASS) bad.append("click ").append(at.toShortString()).append(' ').append(r).append("; ");
            }
            for (int x = -3; x <= 3; x++) column(l, bad, x, 2, Blocks.BAMBOO, 4, 4);
            column(l, bad, 5, 2, Blocks.CACTUS, 3, 3);
            if (!Config.get().sugarCane) bad.append("sugar cane is off by default; ");
        });
        step(s, "tall/berries_left_to_vanilla", (l, p, bad) -> {
            row(l, Blocks.GRASS_BLOCK, bush(3), 2, 1);
            l.setBlock(new BlockPos(0, Y + 5, 3), Blocks.STONE.defaultBlockState(), 2);
            l.setBlock(new BlockPos(0, Y + 4, 3), Blocks.CAVE_VINES.defaultBlockState().setValue(CaveVines.BERRIES, true), 2);
            for (ItemStack held : new ItemStack[] {ItemStack.EMPTY, new ItemStack(Items.NETHERITE_HOE)}) {
                hold(p, held);
                for (BlockPos at : new BlockPos[] {new BlockPos(0, Y + 1, 2), new BlockPos(0, Y + 4, 3)}) {
                    InteractionResult r = click(l, p, at);
                    if (r != InteractionResult.PASS) bad.append(held.isEmpty() ? "hand " : "hoe ").append(at.toShortString()).append(' ').append(r).append(" (vanilla picks it); ");
                }
            }
            for (int x = -3; x <= 3; x++) expect(l, bad, new BlockPos(x, Y + 1, 2), bush(3));
            if (!l.getBlockState(new BlockPos(0, Y + 4, 3)).getValue(CaveVines.BERRIES)) bad.append("glow berries picked; ");
        });
        step(s, "tall/mixed_field", (l, p, bad) -> {
            for (int x = -3; x <= -1; x++) l.setBlock(new BlockPos(x, Y + 1, 2), Scenarios.ripeWheat(), 2);
            for (int x = 1; x <= 2; x++) {
                l.setBlock(new BlockPos(x, Y, 2), Blocks.SAND.defaultBlockState(), 2);
                for (int h = 1; h <= 3; h++) l.setBlock(new BlockPos(x, Y + h, 2), Blocks.SUGAR_CANE.defaultBlockState(), 2);
                l.setBlock(new BlockPos(x, Y, 3), Blocks.WATER.defaultBlockState(), 2);
            }
            hold(p, new ItemStack(Items.NETHERITE_HOE));
            click(l, p, new BlockPos(-1, Y + 1, 2));
            for (int x = -3; x <= -1; x++) expect(l, bad, new BlockPos(x, Y + 1, 2), Blocks.WHEAT.defaultBlockState().setValue(CropBlock.AGE, 0));
            for (int x = 1; x <= 2; x++) column(l, bad, x, 2, Blocks.SUGAR_CANE, 1, 3);
        });
        s.server(srv -> {
            defaults();
            platform(srv.overworld());
        }).waitTicks(5);
    }

    private static void defaults() {
        Config c = Config.get(), d = new Config();
        c.sugarCane = d.sugarCane;
        c.cactus = d.cactus;
        c.bamboo = d.bamboo;
    }

    private interface Case {
        void run(ServerLevel l, ServerPlayer p, StringBuilder bad);
    }

    private static void step(Script s, String name, Case c) {
        s.server(srv -> {
            ServerLevel l = srv.overworld();
            ServerPlayer p = player(srv);
            Config.get().sugarCane = Config.get().cactus = Config.get().bamboo = true;
            platform(l);
            p.setGameMode(GameType.SURVIVAL);
            clean(l);
            stand(p);
            p.getInventory().clearContent();
            for (int x = -10; x <= 10; x++) for (int z = 1; z <= 13; z++) l.setBlock(new BlockPos(x, Y + 1, z), Blocks.AIR.defaultBlockState(), 2);
            StringBuilder bad = new StringBuilder();
            c.run(l, p, bad);
            FAIL[0] = bad.isEmpty() ? null : bad.toString();
        }).waitTicks(8);
        s.check(name, mc -> {
            String f = FAIL[0];
            FAIL[0] = null;
            return f;
        });
    }

    private static BlockState bush(int age) {
        return Blocks.SWEET_BERRY_BUSH.defaultBlockState().setValue(SweetBerryBushBlock.AGE, age);
    }

    /** Seven plants, {@code height} blocks tall, in a row across the view at depth {@code z}, on {@code soil}. */
    private static void row(ServerLevel l, Block soil, BlockState plant, int z, int height) {
        for (int x = -3; x <= 3; x++) {
            l.setBlock(new BlockPos(x, Y, z), soil.defaultBlockState(), 2);
            for (int h = 1; h <= height; h++) l.setBlock(new BlockPos(x, Y + h, z), plant, 2);
        }
    }

    private static void hold(ServerPlayer p, ItemStack held) {
        p.setItemInHand(InteractionHand.MAIN_HAND, held);
        Sweeps.clearCooldown(p);
    }

    private static InteractionResult click(ServerLevel l, ServerPlayer p, BlockPos at) {
        InteractionResult r = Hook.decide(p, l, at);
        Sweeps.finishAll(l);
        return r;
    }

    /** Exactly the bottom {@code left} blocks of the column remain, up to {@code was}. */
    private static void column(ServerLevel l, StringBuilder bad, int x, int z, Block plant, int left, int was) {
        for (int h = 1; h <= was; h++) {
            BlockState at = l.getBlockState(new BlockPos(x, Y + h, z));
            if (h <= left ? !at.is(plant) : !at.isAir()) bad.append(x).append(',').append(h).append(" is ").append(at.getBlock()).append("; ");
        }
    }

    private static void expect(ServerLevel l, StringBuilder bad, BlockPos at, BlockState want) {
        if (l.getBlockState(at) != want) bad.append(at.toShortString()).append(" is ").append(l.getBlockState(at)).append("; ");
    }

    private static void have(ServerLevel l, ServerPlayer p, StringBuilder bad, net.minecraft.world.item.Item item, int min, int max) {
        int got = count(p, item);
        int ground = l.getEntitiesOfClass(ItemEntity.class, ALL, e -> e.getItem().is(item)).stream().mapToInt(e -> e.getItem().getCount()).sum();
        if (got < min || got > max || ground != 0) bad.append(item).append(": ").append(got).append(" in inventory, ").append(ground).append(" on the ground, want ").append(min).append('-').append(max).append("; ");
    }
}
