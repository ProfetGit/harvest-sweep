package io.github.profetgit.harvestsweep.mixin;

import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** Modded crops may count their age on a property of their own. */
@Mixin(CropBlock.class)
public interface CropBlockAccessor {
    @Invoker("getAgeProperty")
    IntegerProperty harvestsweep$ageProperty();
}
