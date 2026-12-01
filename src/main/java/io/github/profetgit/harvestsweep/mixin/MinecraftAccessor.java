package io.github.profetgit.harvestsweep.mixin;

import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** The tests click for real; a reflective lookup by name fails where the game runs under other names. */
@Mixin(Minecraft.class)
public interface MinecraftAccessor {
    @Invoker("startUseItem")
    void harvestsweep$startUseItem();
}
