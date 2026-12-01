package io.github.profetgit.harvestsweep.selftest;

import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Function;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
//? if >=1.21.2 {
import net.minecraft.world.item.ToolMaterial;
//?}
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.AttachedStemBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.VegetationBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.phys.BlockHitResult;

/**
 * Stand-ins for other mods' content, registered only with -Dharvestsweep.testmods (the {@code modded} scene): hoes in no
 * tag, a crop block counting on its own property, a farmed plant that is no crop block, a vine with its own picking and
 * a gourd with its stem.
 */
public final class TestMods {
    private static final String NS = "hsmod";

    static Item flaxSeeds, herbItem, bronzeHoe, mythicHoe, plainHoe;
    static Block flax, herb, vine, gourd, gourdStem;

    private TestMods() {
    }

    private static <T> ResourceKey<T> key(ResourceKey<? extends Registry<T>> registry, String name) {
        return ResourceKey.create(registry, Identifier.fromNamespaceAndPath(NS, name));
    }

    private static Block block(BiConsumer<ResourceKey<Block>, Block> to, String name, Function<BlockBehaviour.Properties, Block> make, Block like) {
        ResourceKey<Block> key = key(Registries.BLOCK, name);
        // not a copy of a crop's properties: wheat's map colour reads wheat's own age property
        BlockBehaviour.Properties p = like == Blocks.WHEAT ? BlockBehaviour.Properties.of().noCollision().instabreak().randomTicks() : BlockBehaviour.Properties.ofFullCopy(like);
        Block made = make.apply(p.setId(key));
        to.accept(key, made);
        return made;
    }

    private static Item item(BiConsumer<ResourceKey<Item>, Item> to, String name, Function<Item.Properties, Item> make) {
        ResourceKey<Item> key = key(Registries.ITEM, name);
        Item made = make.apply(new Item.Properties().setId(key));
        to.accept(key, made);
        return made;
    }

    // modded hoes: one of iron grade with its own durability, one with a material tag of its own that is very durable
    //? if >=1.21.2 {
    private static Item bronze(Item.Properties p) {
        ToolMaterial iron = ToolMaterial.IRON;
        return hoe(new ToolMaterial(iron.incorrectBlocksForDrops(), 400, 6f, 1f, 10, iron.repairItems()), -2f, -1f, p);
    }

    private static Item mythic(Item.Properties p) {
        return hoe(new ToolMaterial(TagKey.create(Registries.BLOCK, Identifier.fromNamespaceAndPath(NS, "incorrect_for_mythic_tool")),
            4000, 12f, 5f, 20, ToolMaterial.IRON.repairItems()), -4f, 0f, p);
    }

    // since 26.3 any item can till through a component, before that it is a hoe class
    private static Item hoe(ToolMaterial material, float damage, float speed, Item.Properties p) {
        //? if >=26.3 {
        return new Item(p.hoe(material, damage, speed));
        //?} else
        /*return new net.minecraft.world.item.HoeItem(material, damage, speed, p);*/
    }
    //?} else {
    /*private static Item bronze(Item.Properties p) {
        return hoe(net.minecraft.world.item.Tiers.IRON.getIncorrectBlocksForDrops(), 400, 6f, p);
    }

    private static Item mythic(Item.Properties p) {
        return hoe(TagKey.create(Registries.BLOCK, Identifier.fromNamespaceAndPath(NS, "incorrect_for_mythic_tool")), 4000, 12f, p);
    }

    private static Item hoe(TagKey<Block> incorrect, int uses, float speed, Item.Properties p) {
        net.minecraft.world.item.Tier material = new net.minecraft.world.item.Tier() {
            @Override
            public int getUses() {
                return uses;
            }

            @Override
            public float getSpeed() {
                return speed;
            }

            @Override
            public float getAttackDamageBonus() {
                return 1f;
            }

            @Override
            public TagKey<Block> getIncorrectBlocksForDrops() {
                return incorrect;
            }

            @Override
            public int getEnchantmentValue() {
                return 10;
            }

            @Override
            public net.minecraft.world.item.crafting.Ingredient getRepairIngredient() {
                return net.minecraft.world.item.Tiers.IRON.getRepairIngredient();
            }
        };
        return new net.minecraft.world.item.HoeItem(material, p);
    }
    *///?}

    public static boolean wanted() {
        return Boolean.getBoolean("harvestsweep.testmods");
    }

    /** Fabric and NeoForge: plain registry calls. Forge takes blocks and items in their own registry events. */
    public static void register() {
        registerBlocks((key, block) -> Registry.register(BuiltInRegistries.BLOCK, key, block));
        registerItems((key, item) -> Registry.register(BuiltInRegistries.ITEM, key, item));
    }

    public static void registerBlocks(BiConsumer<ResourceKey<Block>, Block> to) {
        flax = block(to, "flax", Flax::new, Blocks.WHEAT);
        herb = block(to, "herb", Herb::new, Blocks.WHEAT);
        vine = block(to, "vine", Vine::new, Blocks.WHEAT);
        gourd = block(to, "gourd", Block::new, Blocks.MELON);
        gourdStem = block(to, "attached_gourd_stem", p -> new Stem(key(Registries.BLOCK, "gourd_stem"), key(Registries.BLOCK, "gourd"),
            key(Registries.ITEM, "flax_seeds"), BlockTags.SUPPORTS_STEM_CROPS, p), Blocks.ATTACHED_MELON_STEM);
    }

    public static void registerItems(BiConsumer<ResourceKey<Item>, Item> to) {
        flaxSeeds = item(to, "flax_seeds", p -> new BlockItem(flax, p));
        herbItem = item(to, "herb", p -> new BlockItem(herb, p));
        bronzeHoe = item(to, "bronze_hoe", TestMods::bronze);
        mythicHoe = item(to, "mythic_hoe", TestMods::mythic);
        plainHoe = item(to, "plain_stick", Item::new);
    }

    /** Ages 0-3 on a property that is not called "age". */
    static final class Flax extends CropBlock {
        static final IntegerProperty GROWTH = IntegerProperty.create("growth", 0, 3);

        Flax(BlockBehaviour.Properties p) {
            super(p);
        }

        @Override
        protected IntegerProperty getAgeProperty() {
            return GROWTH;
        }

        @Override
        public int getMaxAge() {
            return 3;
        }

        @Override
        protected ItemLike getBaseSeedId() {
            return flaxSeeds;
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) {
            b.add(GROWTH);
        }

        @Override
        protected List<ItemStack> getDrops(BlockState s, LootParams.Builder params) {
            return getAge(s) >= 3 ? List.of(new ItemStack(Items.STRING), new ItemStack(flaxSeeds)) : List.of(new ItemStack(flaxSeeds));
        }
    }

    /** A farmed plant that extends no crop class; it is its own seed. */
    static final class Herb extends VegetationBlock {
        static final IntegerProperty AGE = IntegerProperty.create("age", 0, 4);

        Herb(BlockBehaviour.Properties p) {
            super(p);
            registerDefaultState(stateDefinition.any().setValue(AGE, 0));
        }

        //? if <26.3 {
        /*@Override
        protected com.mojang.serialization.MapCodec<Herb> codec() {
            return simpleCodec(Herb::new);
        }
        *///?}

        @Override
        protected boolean mayPlaceOn(BlockState s, BlockGetter level, BlockPos pos) {
            return s.is(BlockTags.SUPPORTS_CROPS) || s.is(BlockTags.SUPPORTS_VEGETATION);
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) {
            b.add(AGE);
        }

        @Override
        protected ItemStack getCloneItemStack(LevelReader level, BlockPos pos, BlockState state, boolean data) {
            return ItemStack.EMPTY;
        }

        @Override
        protected List<ItemStack> getDrops(BlockState s, LootParams.Builder params) {
            return List.of(new ItemStack(herbItem, s.getValue(AGE) >= 4 ? 3 : 1));
        }
    }

    /** Picked with a right-click: drops an apple and goes back to age 1, the plant stays. */
    static final class Vine extends CropBlock {
        Vine(BlockBehaviour.Properties p) {
            super(p);
        }

        @Override
        protected InteractionResult useWithoutItem(BlockState s, Level level, BlockPos pos, Player player, BlockHitResult hit) {
            if (!isMaxAge(s)) return InteractionResult.PASS;
            if (!level.isClientSide()) {
                popResource(level, pos, new ItemStack(Items.APPLE));
                level.setBlock(pos, getStateForAge(1), 2);
            }
            return InteractionResult.SUCCESS;
        }
    }

    static final class Stem extends AttachedStemBlock {
        Stem(ResourceKey<Block> stem, ResourceKey<Block> fruit, ResourceKey<Item> seed, TagKey<Block> support, BlockBehaviour.Properties p) {
            super(stem, fruit, seed, support, p);
        }
    }
}
