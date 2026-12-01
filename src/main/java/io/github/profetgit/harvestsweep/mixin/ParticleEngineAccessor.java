package io.github.profetgit.harvestsweep.mixin;

//? if <1.21.9 {
/*import net.minecraft.client.particle.ParticleEngine;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

// The tests clear the particles; the method is private before 1.21.9.
@Mixin(ParticleEngine.class)
public interface ParticleEngineAccessor {
    @Invoker("clearParticles")
    void harvestsweep$clearParticles();
}
*///?} else {
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;

// The newer releases call it directly.
@Mixin(Minecraft.class)
public abstract class ParticleEngineAccessor {
}
//?}
