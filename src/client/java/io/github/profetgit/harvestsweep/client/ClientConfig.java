package io.github.profetgit.harvestsweep.client;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import io.github.profetgit.harvestsweep.HarvestSweep;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import net.fabricmc.loader.api.FabricLoader;

/** config/harvestsweep-client.json: how a harvest looks and sounds on this client. */
public final class ClientConfig {
    public static final List<String> STYLES = List.of("off", "cut", "pop");

    public String harvestAnimation = "pop";
    /** Percent: how far a popping crop squashes and jumps. */
    public int popStrength = 100;
    public boolean popSound = true;
    public boolean firstPersonSweep = true;

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static ClientConfig current;

    public static synchronized ClientConfig get() {
        if (current == null) load();
        return current;
    }

    private static Path file() {
        return FabricLoader.getInstance().getConfigDir().resolve("harvestsweep-client.json");
    }

    public static synchronized void load() {
        ClientConfig c = null;
        try {
            if (Files.isRegularFile(file())) c = GSON.fromJson(Files.readString(file()), ClientConfig.class);
        } catch (Exception e) {
            HarvestSweep.LOG.warn("Harvest Sweep: cannot read {}, using defaults ({})", file(), e.toString());
        }
        current = c == null ? new ClientConfig() : c;
        current.clamp();
        save();
    }

    public void clamp() {
        if (harvestAnimation == null || !STYLES.contains(harvestAnimation)) harvestAnimation = "pop";
        popStrength = Math.clamp(popStrength, 50, 150);
    }

    public static synchronized void save() {
        if (current == null) return;
        try {
            Files.createDirectories(file().getParent());
            Files.writeString(file(), GSON.toJson(current));
        } catch (Exception e) {
            HarvestSweep.LOG.warn("Harvest Sweep: cannot write {} ({})", file(), e.toString());
        }
    }
}
