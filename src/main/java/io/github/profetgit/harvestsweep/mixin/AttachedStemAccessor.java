package io.github.profetgit.harvestsweep.mixin;

import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.block.AttachedStemBlock;
import net.minecraft.world.level.block.Block;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Which block a stem grows: how the fruit of a modded stem is recognised. */
@Mixin(AttachedStemBlock.class)
public interface AttachedStemAccessor {
    //? if >=1.20.5 {
    @Accessor("fruit")
    ResourceKey<Block> harvestsweep$fruit();
    //?} else {
    /*@Accessor("fruit")
    net.minecraft.world.level.block.StemGrownBlock harvestsweep$fruit();
    *///?}
}
