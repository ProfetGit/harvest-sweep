package io.github.profetgit.harvestsweep.mixin;

//? if <26.1 {
/*import net.minecraft.client.renderer.ItemInHandRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

// The tests watch the held item's height; a reflective lookup by name fails where the game runs under other names.
@Mixin(ItemInHandRenderer.class)
public interface HandHeightAccessor {
    @Accessor("mainHandHeight")
    float harvestsweep$mainHandHeight();
}
*///?} else {
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;

// The newer releases are read by name in the tests.
@Mixin(Minecraft.class)
public abstract class HandHeightAccessor {
}
//?}
