package io.github.profetgit.harvestsweep.harvest;

import io.github.profetgit.harvestsweep.HarvestSweep;
import io.github.profetgit.harvestsweep.mixin.AttachedStemAccessor;
import io.github.profetgit.harvestsweep.mixin.CropBlockAccessor;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.AttachedStemBlock;
import net.minecraft.world.level.block.BambooStalkBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CactusBlock;
import net.minecraft.world.level.block.CaveVines;
import net.minecraft.world.level.block.CocoaBlock;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.NetherWartBlock;
import net.minecraft.world.level.block.StemBlock;
import net.minecraft.world.level.block.SugarCaneBlock;
import net.minecraft.world.level.block.SweetBerryBushBlock;
import net.minecraft.world.level.block.VegetationBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.block.state.properties.Property;

/**
 * Which blocks are harvestable crops, when they are ripe and what they turn into (PRD section 5.3). Modded crops are
 * recognised by what they are, with no list: crop blocks, plants with an age growing on farmland or tagged as crops,
 * and the fruit of any stem. Two more kinds are harvested their own way: tall plants (sugar cane, cactus, bamboo: all
 * but the bottom block is cut) and berries (sweet berry bushes and cave vines: picked, the plant stays).
 */
public final class CropKind {
    public static final TagKey<Block> HARVESTABLE = TagKey.create(Registries.BLOCK, HarvestSweep.id("harvestable"));
    public static final TagKey<Block> EXCLUDED = TagKey.create(Registries.BLOCK, HarvestSweep.id("excluded"));

    public enum Kind { CROP, FRUIT, TALL, BUSH }

    /** The longest column a tall plant is cut as (bamboo grows to 16). */
    private static final int MAX_COLUMN = 24;

    private static Set<Block> fruits;
    private static final ClassValue<Boolean> OWN_HARVEST = new ClassValue<>() {
        @Override
        protected Boolean computeValue(Class<?> type) {
            for (Class<?> c = type; c != null && !c.getName().startsWith("net.minecraft."); c = c.getSuperclass()) {
                for (var m : c.getDeclaredMethods()) if (m.getName().equals("useWithoutItem")) return true;
            }
            return false;
        }
    };

    private CropKind() {
    }

    /** The blocks some stem grows (melon, pumpkin, modded gourds). Built on first use, when every mod has registered. */
    private static synchronized Set<Block> fruits() {
        if (fruits == null) {
            Set<Block> found = new HashSet<>();
            for (Block b : BuiltInRegistries.BLOCK) {
                if (b instanceof AttachedStemBlock) {
                    BuiltInRegistries.BLOCK.getOptional(((AttachedStemAccessor) b).harvestsweep$fruit()).ifPresent(found::add);
                }
            }
            fruits = found;
        }
        return fruits;
    }

    private static boolean isFruit(BlockState s) {
        return fruits().contains(s.getBlock());
    }

    /** The property a crop grows on, or null. */
    private static IntegerProperty ageOf(BlockState s) {
        if (s.getBlock() instanceof CropBlock c) return ((CropBlockAccessor) c).harvestsweep$ageProperty();
        for (Property<?> p : s.getProperties()) {
            if (p instanceof IntegerProperty ip && p.getName().equals("age")) return ip;
        }
        return null;
    }

    /** A crop whose own mod picks it with a right-click (regrowing vines and bushes): that click is left to the mod. */
    public static boolean hasOwnHarvest(BlockState s) {
        return isBush(s) || OWN_HARVEST.get(s.getBlock().getClass());
    }

    public static boolean isTall(BlockState s) {
        Block b = s.getBlock();
        return b instanceof SugarCaneBlock || b instanceof CactusBlock || b instanceof BambooStalkBlock;
    }

    public static boolean isBush(BlockState s) {
        return s.getBlock() instanceof SweetBerryBushBlock || s.getBlock() instanceof CaveVines;
    }

    public static Kind kind(BlockState s) {
        return isTall(s) ? Kind.TALL : isBush(s) ? Kind.BUSH : isFruit(s) ? Kind.FRUIT : Kind.CROP;
    }

    /** False when the server's settings leave this kind of plant alone. */
    public static boolean enabled(BlockState s, boolean sugarCane, boolean cactus, boolean bamboo, boolean berries) {
        Block b = s.getBlock();
        if (b instanceof SugarCaneBlock) return sugarCane;
        if (b instanceof CactusBlock) return cactus;
        if (b instanceof BambooStalkBlock) return bamboo;
        return berries || !isBush(s);
    }

    /**
     * The position a click on a plant stands for: for a tall plant the block above its bottom one (that is where it is
     * cut), whichever segment was clicked; anything else is itself. A one-block tall plant stays where it was clicked.
     */
    public static BlockPos anchor(Level level, BlockPos pos) {
        BlockState s = level.getBlockState(pos);
        if (!isTall(s)) return pos;
        BlockPos base = pos;
        for (int i = 0; i < MAX_COLUMN && level.getBlockState(base.below()).is(s.getBlock()); i++) base = base.below();
        return level.getBlockState(base.above()).is(s.getBlock()) ? base.above() : pos;
    }

    /** What comes down when a tall plant is cut at {@code cut}: that block and everything of it above, bottom first. */
    public static List<BlockPos> column(Level level, BlockPos cut) {
        BlockState plant = level.getBlockState(cut);
        List<BlockPos> out = new ArrayList<>();
        out.add(cut);
        if (!isTall(plant)) return out;
        for (BlockPos p = cut.above(); out.size() < MAX_COLUMN && segment(plant, level.getBlockState(p)); p = p.above()) out.add(p);
        return out;
    }

    /** Whether {@code s} is part of a column of {@code plant} (a cactus carries its flower). */
    public static boolean segment(BlockState plant, BlockState s) {
        return s.is(plant.getBlock()) || plant.is(Blocks.CACTUS) && s.is(Blocks.CACTUS_FLOWER);
    }

    /** A block the mod may ever harvest. */
    public static boolean supported(BlockState s) {
        if (s.is(EXCLUDED) || s.is(Blocks.TORCHFLOWER_CROP)) return false;
        if (isTall(s) || isBush(s)) return true;
        Block b = s.getBlock();
        // two-block-tall plants: breaking one half without the other loses or doubles drops
        if (s.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF)) return false;
        if (b instanceof CropBlock || b instanceof NetherWartBlock || b instanceof CocoaBlock) return true;
        if (isFruit(s)) return true;
        if (b instanceof StemBlock || b instanceof AttachedStemBlock || ageOf(s) == null) return false;
        return s.is(HARVESTABLE) || s.is(BlockTags.CROPS) || b instanceof VegetationBlock;
    }

    private static int maxAge(IntegerProperty p) {
        int max = 0;
        for (int v : p.getPossibleValues()) max = Math.max(max, v);
        return max;
    }

    private static int minAge(IntegerProperty p) {
        int min = Integer.MAX_VALUE;
        for (int v : p.getPossibleValues()) min = Math.min(min, v);
        return min;
    }

    /** Fruit blocks are ripe only while their own stem is attached to them. */
    public static boolean hasAttachedStem(Level level, BlockPos pos, BlockState fruit) {
        ResourceKey<Block> key = BuiltInRegistries.BLOCK.getResourceKey(fruit.getBlock()).orElse(null);
        for (Direction d : Direction.Plane.HORIZONTAL) {
            BlockState n = level.getBlockState(pos.relative(d));
            if (n.getBlock() instanceof AttachedStemBlock stem && ((AttachedStemAccessor) stem).harvestsweep$fruit().equals(key)
                && n.getValue(HorizontalDirectionalBlock.FACING) == d.getOpposite()) return true;
        }
        return false;
    }

    public static boolean ripe(Level level, BlockPos pos, BlockState s) {
        if (!supported(s)) return false;
        // a tall plant is ripe at the one place it is cut: right above its bottom block
        if (isTall(s)) return level.getBlockState(pos.below()).is(s.getBlock()) && !level.getBlockState(pos.below(2)).is(s.getBlock());
        if (s.getBlock() instanceof SweetBerryBushBlock) return s.getValue(SweetBerryBushBlock.AGE) >= SweetBerryBushBlock.MAX_AGE;
        if (s.getBlock() instanceof CaveVines) return s.getValue(CaveVines.BERRIES);
        if (isFruit(s)) return hasAttachedStem(level, pos, s);
        if (s.getBlock() instanceof CropBlock c) return c.isMaxAge(s);
        if (s.getBlock() instanceof NetherWartBlock) return s.getValue(NetherWartBlock.AGE) >= NetherWartBlock.MAX_AGE;
        if (s.getBlock() instanceof CocoaBlock) return s.getValue(CocoaBlock.AGE) >= CocoaBlock.MAX_AGE;
        IntegerProperty age = ageOf(s);
        if (age == null || s.getValue(age) < maxAge(age)) return false;
        // an ageing plant that is neither tagged nor farmed (a decorative modded flower) stays where it is
        return s.is(HARVESTABLE) || s.is(BlockTags.CROPS) || level.getBlockState(pos.below()).is(BlockTags.GROWS_CROPS);
    }

    /** The state left behind after harvesting: youngest age, or air for a fruit (its stem stays and straightens). */
    public static BlockState replant(BlockState s) {
        if (isFruit(s) || isTall(s) || s.is(Blocks.CACTUS_FLOWER)) return Blocks.AIR.defaultBlockState();
        if (s.getBlock() instanceof SweetBerryBushBlock) return s.setValue(SweetBerryBushBlock.AGE, 1);
        if (s.getBlock() instanceof CaveVines) return s.setValue(CaveVines.BERRIES, false);
        IntegerProperty age = ageOf(s);
        return age == null ? s : s.setValue(age, minAge(age));
    }

    /** True when harvesting needs a seed to put the plant back. */
    public static boolean replants(BlockState s) {
        return kind(s) == Kind.CROP;
    }

    /** Dev helper for /harvestsweep grow: the fully grown state of a crop, or null when it is no crop or already ripe. */
    public static BlockState grown(BlockState s) {
        if (!supported(s) || isFruit(s) || isTall(s)) return null;
        if (s.getBlock() instanceof CaveVines) return s.getValue(CaveVines.BERRIES) ? null : s.setValue(CaveVines.BERRIES, true);
        IntegerProperty age = ageOf(s);
        if (age == null) return null;
        int max = s.getBlock() instanceof CropBlock c ? c.getMaxAge() : maxAge(age);
        return s.getValue(age) >= max ? null : s.setValue(age, max);
    }
}
