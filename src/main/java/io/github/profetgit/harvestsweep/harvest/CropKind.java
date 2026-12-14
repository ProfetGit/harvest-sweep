package io.github.profetgit.harvestsweep.harvest;

import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.BlockItem;
import io.github.profetgit.harvestsweep.HarvestSweep;
import io.github.profetgit.harvestsweep.mixin.AttachedStemAccessor;
import io.github.profetgit.harvestsweep.mixin.CropBlockAccessor;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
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
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.phys.BlockHitResult;

/**
 * Which blocks are harvestable crops, when they are ripe and what they turn into (PRD section 5.3). Modded crops are
 * recognised by what they are, with no list: crop blocks, plants with an age growing on farmland or tagged as crops,
 * and the fruit of any stem. Two more kinds are harvested their own way: tall plants (sugar cane, cactus, bamboo: all
 * but the bottom block is cut). Sweet berry bushes and cave vines are left to vanilla's own right-click.
 */
public final class CropKind {
    public static final TagKey<Block> HARVESTABLE = TagKey.create(Registries.BLOCK, HarvestSweep.id("harvestable"));
    public static final TagKey<Block> EXCLUDED = TagKey.create(Registries.BLOCK, HarvestSweep.id("excluded"));
    /** Crops whose mod picks them from the use-with-item click, which the method check below can't tell apart. */
    public static final TagKey<Block> OWN_PICK = TagKey.create(Registries.BLOCK, HarvestSweep.id("own_pick"));
    public static final TagKey<Item> FARM_ITEMS = TagKey.create(Registries.ITEM, HarvestSweep.id("farm_items"));

    public enum Kind { CROP, FRUIT, TALL }

    /** The longest column a tall plant is cut as (bamboo grows to 16). */
    private static final int MAX_COLUMN = 24;

    private static Set<Block> fruits;
    //? if >=1.20.5 {
    private static final Class<?>[] USE_ARGS = {BlockState.class, Level.class, BlockPos.class, Player.class, BlockHitResult.class};
    //?} else
    /*private static final Class<?>[] USE_ARGS = {BlockState.class, Level.class, BlockPos.class, Player.class, net.minecraft.world.InteractionHand.class, BlockHitResult.class};*/
    /** The runtime name of {@code useWithoutItem}: not that on a loader that runs under other names, so found by its shape. */
    private static final String USE_NAME = Arrays.stream(BlockBehaviour.class.getDeclaredMethods())
        .filter(m -> m.getReturnType() == InteractionResult.class && Arrays.equals(m.getParameterTypes(), USE_ARGS))
        .map(Method::getName).findFirst().orElse("useWithoutItem");
    private static final ClassValue<Boolean> OWN_HARVEST = new ClassValue<>() {
        @Override
        protected Boolean computeValue(Class<?> type) {
            for (Class<?> c = type; c != null && !c.getName().startsWith("net.minecraft."); c = c.getSuperclass()) {
                for (var m : c.getDeclaredMethods()) if (m.getName().equals(USE_NAME) && Arrays.equals(m.getParameterTypes(), USE_ARGS)) return true;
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
                if (b instanceof AttachedStemBlock stem && fruitOf(stem) != null) found.add(fruitOf(stem));
            }
            fruits = found;
        }
        return fruits;
    }

    private static Block fruitOf(AttachedStemBlock stem) {
        //? if >=1.20.5 {
        return BuiltInRegistries.BLOCK.getOptional(((AttachedStemAccessor) stem).harvestsweep$fruit()).orElse(null);
        //?} else
        /*return ((AttachedStemAccessor) stem).harvestsweep$fruit();*/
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
        return !isStacked(s) && (s.is(OWN_PICK) || OWN_HARVEST.get(s.getBlock().getClass()));
    }

    /** Whether a sweep breaks this crop (so the client animates a cut) rather than leaving the plant to its mod's own pick. */
    public static boolean cutByHarvest(BlockState s) {
        return !hasOwnHarvest(s) || isDouble(s);
    }

    public static boolean isTall(BlockState s) {
        Block b = s.getBlock();
        return b instanceof SugarCaneBlock || b instanceof CactusBlock || b instanceof BambooStalkBlock;
    }

    /** A crop that grows into a second block (Supplementaries flax): the lower half is the plant, the upper goes with it. */
    public static boolean isDouble(BlockState s) {
        return s.getBlock() instanceof CropBlock && s.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF);
    }

    /** A crop stacked over several blocks, numbered from the bottom by {@code location} (Kaleidoscope Cookery rice). */
    public static boolean isStacked(BlockState s) {
        return s.getBlock() instanceof CropBlock && location(s) >= 0;
    }

    private static int location(BlockState s) {
        for (Property<?> p : s.getProperties()) {
            if (p instanceof IntegerProperty ip && p.getName().equals("location")) return s.getValue(ip);
        }
        return -1;
    }

    private static boolean isUpper(BlockState s) {
        return isDouble(s) && s.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF) == DoubleBlockHalf.UPPER;
    }

    /** Whether {@code above} is the upper half of the two-block crop {@code lower}. */
    public static boolean isTopOf(BlockState lower, BlockState above) {
        return isDouble(lower) && !isUpper(lower) && above.is(lower.getBlock()) && isUpper(above);
    }

    public static Kind kind(BlockState s) {
        return isTall(s) ? Kind.TALL : isFruit(s) ? Kind.FRUIT : Kind.CROP;
    }

    /** False when the server's settings leave this kind of plant alone. */
    public static boolean enabled(BlockState s, boolean sugarCane, boolean cactus, boolean bamboo) {
        Block b = s.getBlock();
        if (b instanceof SugarCaneBlock) return sugarCane;
        if (b instanceof CactusBlock) return cactus;
        if (b instanceof BambooStalkBlock) return bamboo;
        return true;
    }

    /**
     * The position a click on a plant stands for: for a tall plant the block above its bottom one (that is where it is
     * cut), whichever segment was clicked; anything else is itself. A one-block tall plant stays where it was clicked.
     */
    public static BlockPos anchor(Level level, BlockPos pos) {
        BlockState s = level.getBlockState(pos);
        if (isUpper(s)) return isTopOf(level.getBlockState(pos.below()), s) ? pos.below() : pos;
        if (isStacked(s)) {
            BlockPos base = pos.below(location(s));
            return level.getBlockState(base).is(s.getBlock()) ? base : pos;
        }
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
        if (isTopOf(plant, level.getBlockState(cut.above()))) out.add(cut.above());
        if (isStacked(plant)) {
            for (BlockPos p = cut.above(); level.getBlockState(p).is(plant.getBlock()) && location(level.getBlockState(p)) == out.size(); p = p.above()) out.add(p);
        }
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
        // berries: vanilla picks them with a right-click
        if (s.getBlock() instanceof SweetBerryBushBlock || s.getBlock() instanceof CaveVines) return false;
        if (isTall(s) || isDouble(s)) return true;
        Block b = s.getBlock();
        // other two-block-tall plants: breaking one half without the other loses or doubles drops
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
        for (Direction d : Direction.Plane.HORIZONTAL) {
            BlockState n = level.getBlockState(pos.relative(d));
            if (n.getBlock() instanceof AttachedStemBlock stem && fruitOf(stem) == fruit.getBlock()
                && n.getValue(HorizontalDirectionalBlock.FACING) == d.getOpposite()) return true;
        }
        return false;
    }

    public static boolean ripe(Level level, BlockPos pos, BlockState s) {
        if (!supported(s) || isUpper(s) || isStacked(s) && location(s) > 0) return false;
        // a tall plant is ripe at the one place it is cut: right above its bottom block
        if (isTall(s)) return level.getBlockState(pos.below()).is(s.getBlock()) && !level.getBlockState(pos.below(2)).is(s.getBlock());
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
        if (isFruit(s) || isTall(s) || isUpper(s) || s.is(Blocks.CACTUS_FLOWER)) return Blocks.AIR.defaultBlockState();
        IntegerProperty age = ageOf(s);
        return age == null ? s : s.setValue(age, minAge(age));
    }

    /** Seeds and crops: the {@code farm_items} tag, plus anything that plants a crop. */
    public static boolean isFarmItem(ItemStack stack) {
        if (stack.is(FARM_ITEMS)) return true;
        if (!(stack.getItem() instanceof BlockItem item)) return false;
        Block b = item.getBlock();
        return b instanceof CropBlock || b instanceof NetherWartBlock || b instanceof CocoaBlock;
    }

    /**
     * Whether the main hand counts as empty on this plant. A farm item does on replanted crops only: on melons, pumpkins
     * and tall plants, clicking with their own item is how they are built or stacked.
     */
    public static boolean handFree(ItemStack main, BlockState plant, boolean farmItems) {
        return main.isEmpty() || farmItems && replants(plant) && isFarmItem(main);
    }

    /** True when harvesting needs a seed to put the plant back. */
    public static boolean replants(BlockState s) {
        return kind(s) == Kind.CROP;
    }

    /** Dev helper for /harvestsweep grow: the fully grown state of a crop, or null when it is no crop or already ripe. */
    public static BlockState grown(BlockState s) {
        if (!supported(s) || isFruit(s) || isTall(s) || isDouble(s)) return null;
        IntegerProperty age = ageOf(s);
        if (age == null) return null;
        int max = s.getBlock() instanceof CropBlock c ? c.getMaxAge() : maxAge(age);
        return s.getValue(age) >= max ? null : s.setValue(age, max);
    }
}
