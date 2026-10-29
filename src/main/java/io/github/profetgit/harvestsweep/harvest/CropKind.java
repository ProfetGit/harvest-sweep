package io.github.profetgit.harvestsweep.harvest;

import io.github.profetgit.harvestsweep.HarvestSweep;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.AttachedStemBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CocoaBlock;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.NetherWartBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.block.state.properties.Property;

/** Which blocks are harvestable crops, when they are ripe and what they turn into (PRD section 5.3). */
public final class CropKind {
    public static final TagKey<Block> HARVESTABLE = TagKey.create(Registries.BLOCK, HarvestSweep.id("harvestable"));
    public static final TagKey<Block> EXCLUDED = TagKey.create(Registries.BLOCK, HarvestSweep.id("excluded"));

    private CropKind() {
    }

    private static boolean isFruit(BlockState s) {
        return s.is(Blocks.MELON) || s.is(Blocks.PUMPKIN);
    }

    private static IntegerProperty ageOf(BlockState s) {
        for (Property<?> p : s.getProperties()) {
            if (p instanceof IntegerProperty ip && p.getName().equals("age")) return ip;
        }
        return null;
    }

    /** A block the mod may ever harvest. */
    public static boolean supported(BlockState s) {
        if (s.is(EXCLUDED) || s.is(Blocks.TORCHFLOWER_CROP)) return false;
        if (s.getBlock() instanceof CropBlock || s.getBlock() instanceof NetherWartBlock || s.getBlock() instanceof CocoaBlock) return true;
        if (isFruit(s)) return true;
        return s.is(HARVESTABLE) && ageOf(s) != null;
    }

    private static int maxAge(IntegerProperty p) {
        int max = 0;
        for (int v : p.getPossibleValues()) max = Math.max(max, v);
        return max;
    }

    /** Fruit blocks are ripe only while a stem is attached to them. */
    public static boolean hasAttachedStem(Level level, BlockPos pos, BlockState fruit) {
        Block stem = fruit.is(Blocks.MELON) ? Blocks.ATTACHED_MELON_STEM : Blocks.ATTACHED_PUMPKIN_STEM;
        for (Direction d : Direction.Plane.HORIZONTAL) {
            BlockState n = level.getBlockState(pos.relative(d));
            if (n.is(stem) && n.getValue(HorizontalDirectionalBlock.FACING) == d.getOpposite()) return true;
        }
        return false;
    }

    public static boolean ripe(Level level, BlockPos pos, BlockState s) {
        if (!supported(s)) return false;
        if (isFruit(s)) return hasAttachedStem(level, pos, s);
        if (s.getBlock() instanceof CropBlock c) return c.isMaxAge(s);
        if (s.getBlock() instanceof NetherWartBlock) return s.getValue(NetherWartBlock.AGE) >= NetherWartBlock.MAX_AGE;
        if (s.getBlock() instanceof CocoaBlock) return s.getValue(CocoaBlock.AGE) >= CocoaBlock.MAX_AGE;
        IntegerProperty age = ageOf(s);
        return age != null && s.getValue(age) >= maxAge(age);
    }

    /** The state left behind after harvesting: age 0, or air for a fruit (its stem stays and straightens by itself). */
    public static BlockState replant(BlockState s) {
        if (isFruit(s)) return Blocks.AIR.defaultBlockState();
        IntegerProperty age = ageOf(s);
        return age == null ? s : s.setValue(age, 0);
    }

    public static boolean replants(BlockState s) {
        return !isFruit(s);
    }

    /** Dev helper for /harvestsweep grow: the fully grown state of a crop, or null when it is no crop or already ripe. */
    public static BlockState grown(BlockState s) {
        if (!supported(s) || isFruit(s)) return null;
        IntegerProperty age = ageOf(s);
        if (age == null) return null;
        int max = maxAge(age);
        return s.getValue(age) >= max ? null : s.setValue(age, max);
    }
}
