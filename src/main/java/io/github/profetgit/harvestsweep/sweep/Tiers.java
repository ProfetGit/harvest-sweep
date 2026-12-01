package io.github.profetgit.harvestsweep.sweep;

import io.github.profetgit.harvestsweep.Config;
import io.github.profetgit.harvestsweep.HarvestSweep;
import java.util.function.IntPredicate;
//? if >=26.3 {
import net.minecraft.core.Holder;
import net.minecraft.core.component.BlockTransformer;
import net.minecraft.world.item.component.BlockTransformers;
//?}
//? if >=1.20.5 {
import net.minecraft.core.component.DataComponents;
//?}
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.ItemTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
//? if >=1.20.5 {
import net.minecraft.world.item.component.Tool;
//?}

/**
 * Which items are hoes and how big they sweep. The item tags #harvestsweep:tier_1..7 decide; a hoe without one (a
 * modded hoe) is sized by its tool material: the "incorrect for ... tool" tag it mines by, else its durability.
 */
public final class Tiers {
    /** Config rows: 1 wood, 2 stone, 3 iron, 4 diamond, 5 netherite, 6 gold, 7 copper. */
    public static final int WOOD = 1, STONE = 2, IRON = 3, DIAMOND = 4, NETHERITE = 5, GOLD = 6, COPPER = 7;

    /** Apart, so the pure rules below load without the game's registries (1.20.1 refuses them before bootstrap, unit tests). */
    private static final class Tags {
        @SuppressWarnings("unchecked")
        static final TagKey<Item>[] ALL = new TagKey[Config.TIERS];

        static {
            for (int i = 0; i < Config.TIERS; i++) ALL[i] = TagKey.create(Registries.ITEM, HarvestSweep.id("tier_" + (i + 1)));
        }
    }

    private static final int[] STRENGTH = {NETHERITE, DIAMOND, IRON, COPPER, STONE, GOLD, WOOD};

    private Tiers() {
    }

    /** In #minecraft:hoes, or tills like a hoe (a modded hoe that skipped the tag). */
    public static boolean isHoe(ItemStack stack) {
        if (stack.is(ItemTags.HOES)) return true;
        //? if >=26.3 {
        Holder<BlockTransformer> use = stack.get(DataComponents.BLOCK_TRANSFORMER);
        return use != null && use.is(BlockTransformers.HOE);
        //?} else
        /*return stack.getItem() instanceof net.minecraft.world.item.HoeItem;*/
    }

    /** 1-based config row. */
    public static int of(ItemStack hoe) {
        int tagged = pick(t -> hoe.is(Tags.ALL[t - 1]));
        return tagged != 0 ? tagged : infer(materialTag(hoe), hoe.getMaxDamage());
    }

    /** Strongest tag wins; 0 when there is none. */
    public static int pick(IntPredicate hasTierTag) {
        for (int t : STRENGTH) if (hasTierTag.test(t)) return t;
        return 0;
    }

    /** The path of the vanilla-style "blocks this material cannot get drops from" tag, or "". */
    private static String materialTag(ItemStack stack) {
        //? if >=1.20.5 {
        Tool tool = stack.get(DataComponents.TOOL);
        if (tool == null) return "";
        for (Tool.Rule rule : tool.rules()) {
            if (rule.correctForDrops().isPresent() && !rule.correctForDrops().get()) {
                var key = rule.blocks().unwrapKey();
                if (key.isPresent()) return key.get().location().getPath();
            }
        }
        return "";
        //?} else {
        /*if (!(stack.getItem() instanceof net.minecraft.world.item.TieredItem item)) return "";
        net.minecraft.world.item.Tier tier = item.getTier();
        if (tier == net.minecraft.world.item.Tiers.GOLD) return "incorrect_for_gold_tool";
        if (tier == net.minecraft.world.item.Tiers.WOOD) return "incorrect_for_wooden_tool";
        return switch (tier.getLevel()) {
            case 1 -> "incorrect_for_stone_tool";
            case 2 -> "incorrect_for_iron_tool";
            case 3 -> "incorrect_for_diamond_tool";
            case 4 -> "incorrect_for_netherite_tool";
            default -> "";
        };
        *///?}
    }

    /** Pure rule for untagged hoes, unit tested. {@code durability} 0 = it never breaks. */
    public static int infer(String materialTag, int durability) {
        return switch (materialTag) {
            case "incorrect_for_wooden_tool" -> WOOD;
            case "incorrect_for_gold_tool" -> GOLD;
            case "incorrect_for_stone_tool" -> STONE;
            case "incorrect_for_copper_tool" -> COPPER;
            case "incorrect_for_iron_tool" -> IRON;
            case "incorrect_for_diamond_tool" -> DIAMOND;
            case "incorrect_for_netherite_tool" -> NETHERITE;
            default -> durability <= 0 ? NETHERITE : durability <= 100 ? WOOD : durability <= 160 ? STONE : durability <= 220 ? COPPER
                : durability <= 800 ? IRON : durability <= 1800 ? DIAMOND : NETHERITE;
        };
    }
}
