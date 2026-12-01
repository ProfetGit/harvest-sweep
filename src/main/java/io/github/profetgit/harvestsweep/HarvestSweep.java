package io.github.profetgit.harvestsweep;

import net.minecraft.resources.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Common entry: the server runs the whole mechanic; a client that has the mod only adds animation (later milestones). */
public final class HarvestSweep {
    public static final String ID = "harvestsweep";
    public static final Logger LOG = LoggerFactory.getLogger("Harvest Sweep");

    private HarvestSweep() {
    }

    public static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(ID, path);
    }

    /** Called by the loader's entry class once it has set the {@link io.github.profetgit.harvestsweep.platform.Platform}. */
    public static void init() {
        Config.load();
        LOG.info("Harvest Sweep loaded");
    }
}
