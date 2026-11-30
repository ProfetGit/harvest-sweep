package io.github.profetgit.harvestsweep.selftest;

import static io.github.profetgit.harvestsweep.selftest.Scenarios.Y;
import static io.github.profetgit.harvestsweep.selftest.Scenarios.clean;
import static io.github.profetgit.harvestsweep.selftest.Scenarios.count;
import static io.github.profetgit.harvestsweep.selftest.Scenarios.player;
import static io.github.profetgit.harvestsweep.selftest.Scenarios.stand;

import io.github.profetgit.harvestsweep.HarvestSweep;
import io.github.profetgit.harvestsweep.harvest.CropKind;
import io.github.profetgit.harvestsweep.sweep.Hook;
import io.github.profetgit.harvestsweep.sweep.Sweeps;
import io.github.profetgit.harvestsweep.sweep.Tiers;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

/** Scene {@code modded}: other mods' hoes and crops, played by {@link TestMods}. */
final class Modded {
    private static final String[] FAIL = {null};
    private static final AABB ALL = new AABB(-30, Y - 2, -10, 30, Y + 8, 30);
    private static final BlockPos AT = new BlockPos(0, Y + 1, 1);

    private Modded() {
    }

    static void add(Script s) {
        s.waitTicks(20);
        s.server(srv -> {
            StringBuilder bad = new StringBuilder();
            if (TestMods.flax == null) {
                FAIL[0] = "test content not registered (-Dharvestsweep.testmods)";
                return;
            }
            ServerLevel l = srv.overworld();
            ServerPlayer p = player(srv);
            // hoes: found without any tag, sized by material
            ItemStack bronze = new ItemStack(TestMods.bronzeHoe), mythic = new ItemStack(TestMods.mythicHoe), stick = new ItemStack(TestMods.plainHoe);
            if (!Tiers.isHoe(bronze) || !Tiers.isHoe(mythic)) bad.append("modded hoe not a hoe; ");
            if (Tiers.isHoe(stick) || Tiers.isHoe(new ItemStack(Items.NETHERITE_PICKAXE))) bad.append("a non-hoe counts as a hoe; ");
            if (Tiers.of(bronze) != Tiers.IRON) bad.append("bronze row ").append(Tiers.of(bronze)).append("; ");
            if (Tiers.of(mythic) != Tiers.NETHERITE) bad.append("mythic row ").append(Tiers.of(mythic)).append("; ");
            int[][] vanilla = {{Tiers.WOOD}, {Tiers.GOLD}, {Tiers.STONE}, {Tiers.COPPER}, {Tiers.IRON}, {Tiers.DIAMOND}, {Tiers.NETHERITE}};
            Item[] hoes = {Items.WOODEN_HOE, Items.GOLDEN_HOE, Items.STONE_HOE, Items.COPPER_HOE, Items.IRON_HOE, Items.DIAMOND_HOE, Items.NETHERITE_HOE};
            for (int i = 0; i < hoes.length; i++) if (Tiers.of(new ItemStack(hoes[i])) != vanilla[i][0]) bad.append(hoes[i]).append(" row ").append(Tiers.of(new ItemStack(hoes[i]))).append("; ");

            // crop block with its own property: bronze hoe sweeps a row of it (iron size: 5 wide, 2 deep)
            reset(srv, bronze.copy());
            BlockState ripe = ((CropBlock) TestMods.flax).getStateForAge(3);
            field(l, ripe);
            InteractionResult r = Hook.decide(p, l, AT);
            Sweeps.finishAll(l);
            int young = 0;
            for (int x = -4; x <= 4; x++) for (int z = 1; z <= 4; z++) {
                BlockState st = l.getBlockState(new BlockPos(x, Y + 1, z));
                if (!st.is(TestMods.flax)) bad.append("flax hole at ").append(x).append(',').append(z).append("; ");
                else if (((CropBlock) TestMods.flax).getAge(st) == 0) young++;
            }
            if (!r.consumesAction() || young != 10) bad.append("flax sweep took ").append(young).append(" (").append(r).append("); ");
            if (have(l, p, Items.STRING) != 10 || have(l, p, TestMods.flaxSeeds) != 0) bad.append("flax gave ").append(have(l, p, Items.STRING)).append(" string, ").append(have(l, p, TestMods.flaxSeeds)).append(" seeds (want 10, 0); ");
            if (p.getMainHandItem().getDamageValue() != 1) bad.append("bronze hoe wear ").append(p.getMainHandItem().getDamageValue()).append("; ");

            // farmed plant that is no crop block, found by itself; its seed is the drop that places it
            reset(srv, ItemStack.EMPTY);
            BlockState herb = TestMods.herb.defaultBlockState().setValue(TestMods.Herb.AGE, 4);
            field(l, herb);
            r = Hook.decide(p, l, AT);
            BlockState after = l.getBlockState(AT);
            if (!r.consumesAction() || !after.is(TestMods.herb) || after.getValue(TestMods.Herb.AGE) != 0) bad.append("herb pick ").append(after).append("; ");
            if (have(l, p, TestMods.herbItem) != 2) bad.append("herb gave ").append(have(l, p, TestMods.herbItem)).append(" (want 3 - 1 replanted); ");
            // the same plant off farmland is decoration
            l.setBlock(AT.below(), Blocks.GRASS_BLOCK.defaultBlockState(), 2);
            l.setBlock(AT, herb, 2);
            if (CropKind.ripe(l, AT, l.getBlockState(AT))) bad.append("herb on grass counts as ripe; ");

            // own picking: the empty hand is left to the mod, the hoe picks through it and keeps the vine
            reset(srv, ItemStack.EMPTY);
            BlockState vine = ((CropBlock) TestMods.vine).getStateForAge(7);
            field(l, vine);
            r = Hook.decide(p, l, AT);
            if (r != InteractionResult.PASS || l.getBlockState(AT) != vine) bad.append("empty hand on a vine ").append(r).append("; ");
            reset(srv, new ItemStack(Items.IRON_HOE));
            field(l, vine);
            r = Hook.decide(p, l, AT);
            Sweeps.finishAll(l);
            int kept = 0;
            for (int x = -4; x <= 4; x++) for (int z = 1; z <= 4; z++) {
                BlockState st = l.getBlockState(new BlockPos(x, Y + 1, z));
                if (st.is(TestMods.vine) && ((CropBlock) TestMods.vine).getAge(st) == 1) kept++;
            }
            if (!r.consumesAction() || kept != 10 || have(l, p, Items.APPLE) != 10) bad.append("vine sweep kept ").append(kept).append(", apples ").append(have(l, p, Items.APPLE)).append("; ");

            // a modded gourd: only the one on its stem
            reset(srv, ItemStack.EMPTY);
            field(l, Blocks.AIR.defaultBlockState());
            BlockPos loose = new BlockPos(3, Y + 1, 1);
            l.setBlock(loose, TestMods.gourd.defaultBlockState(), 2);
            l.setBlock(AT, TestMods.gourd.defaultBlockState(), 2);
            l.setBlock(AT.south(), TestMods.gourdStem.defaultBlockState().setValue(HorizontalDirectionalBlock.FACING, Direction.NORTH), 2);
            if (!CropKind.ripe(l, AT, l.getBlockState(AT))) bad.append("stemmed gourd not ripe; ");
            if (CropKind.ripe(l, loose, l.getBlockState(loose))) bad.append("loose gourd counts as ripe; ");

            reset(srv, ItemStack.EMPTY);
            field(l, Blocks.AIR.defaultBlockState());
            HarvestSweep.LOG.info("[modded] checked");
            FAIL[0] = bad.isEmpty() ? null : bad.toString();
        });
        s.check("modded/hoes_and_crops", mc -> {
            String f = FAIL[0];
            FAIL[0] = null;
            return f;
        });
    }

    private static void reset(net.minecraft.server.MinecraftServer srv, ItemStack held) {
        ServerLevel l = srv.overworld();
        ServerPlayer p = player(srv);
        p.setGameMode(GameType.SURVIVAL);
        clean(l);
        stand(p);
        p.getInventory().clearContent();
        p.setItemInHand(InteractionHand.MAIN_HAND, held);
        Sweeps.clearCooldown(p);
        Sweeps.clearMessages(p);
    }

    /** A 9 x 4 patch of {@code crop} on farmland in front of the player. */
    private static void field(ServerLevel l, BlockState crop) {
        for (int x = -10; x <= 10; x++) for (int z = 1; z <= 13; z++) {
            l.setBlock(new BlockPos(x, Y + 1, z), Blocks.AIR.defaultBlockState(), 2);
            l.setBlock(new BlockPos(x, Y, z), Scenarios.farmland(), 2);
        }
        for (int x = -4; x <= 4; x++) for (int z = 1; z <= 4; z++) l.setBlock(new BlockPos(x, Y + 1, z), crop, 2);
    }

    private static int have(ServerLevel l, ServerPlayer p, Item item) {
        int n = count(p, item);
        for (ItemEntity e : l.getEntitiesOfClass(ItemEntity.class, ALL)) if (e.getItem().is(item)) n += e.getItem().getCount();
        return n;
    }
}
