package io.github.profetgit.harvestsweep;

import io.github.profetgit.harvestsweep.command.HarvestCommand;
import io.github.profetgit.harvestsweep.net.Hello;
import io.github.profetgit.harvestsweep.sweep.Hook;
import io.github.profetgit.harvestsweep.sweep.Sweeps;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.resources.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Common entry: the server runs the whole mechanic; a client that has the mod only adds animation (later milestones). */
public final class HarvestSweep implements ModInitializer {
    public static final String ID = "harvestsweep";
    public static final Logger LOG = LoggerFactory.getLogger("Harvest Sweep");

    public static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(ID, path);
    }

    @Override
    public void onInitialize() {
        Config.load();
        if (Boolean.getBoolean("harvestsweep.testmods")) io.github.profetgit.harvestsweep.selftest.TestMods.register();
        Hello.register();
        Hook.register();
        Sweeps.register();
        CommandRegistrationCallback.EVENT.register((dispatcher, context, selection) -> HarvestCommand.register(dispatcher));
        LOG.info("Harvest Sweep loaded");
    }
}
