package io.github.profetgit.harvestsweep.sweep;

import io.github.profetgit.harvestsweep.Config;
import io.github.profetgit.harvestsweep.HarvestSweep;
import java.util.function.IntPredicate;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.ItemTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/** Hoe tiers come from the item tags #harvestsweep:tier_1..5; a hoe without a tier tag counts as tier 2. */
public final class Tiers {
    @SuppressWarnings("unchecked")
    private static final TagKey<Item>[] TAGS = new TagKey[Config.TIERS];

    static {
        for (int i = 0; i < Config.TIERS; i++) TAGS[i] = TagKey.create(Registries.ITEM, HarvestSweep.id("tier_" + (i + 1)));
    }

    private Tiers() {
    }

    public static boolean isHoe(ItemStack stack) {
        return stack.is(ItemTags.HOES);
    }

    /** Highest tag wins; 1-based. */
    public static int of(ItemStack hoe) {
        return pick(t -> hoe.is(TAGS[t - 1]));
    }

    /** Pure rule behind {@link #of}, unit tested. */
    public static int pick(IntPredicate hasTierTag) {
        for (int t = Config.TIERS; t >= 1; t--) if (hasTierTag.test(t)) return t;
        return 2;
    }
}
