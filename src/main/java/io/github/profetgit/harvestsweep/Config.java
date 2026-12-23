package io.github.profetgit.harvestsweep;

import io.github.profetgit.harvestsweep.platform.Platform;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import java.nio.file.Files;
import java.nio.file.Path;

/** config/harvestsweep.json; on a server the server's copy decides. Bad values are clamped and logged. */
public final class Config {
    /** 1 wood, 2 stone, 3 iron, 4 diamond, 5 netherite, 6 gold, 7 copper (6 and 7 were added last, so old indices hold). */
    public static final int TIERS = 7;
    public static final int VERSION = 1;

    public int version = VERSION;
    /** Right-click with an empty hand picks one crop. */
    public boolean single = true;
    /** Right-click with a hoe sweeps a band. */
    public boolean sweep = true;
    /** Width (odd, 1-9) per tier. */
    public int[] width = {3, 3, 5, 5, 7, 3, 3};
    /** Depth (1-5) per tier. */
    public int[] depth = {1, 2, 2, 3, 3, 1, 2};
    /** Terrace tolerance: a column's crop may sit this far above or below the clicked crop. */
    public int yRange = 1;
    public int cooldownTicks = 10;
    public int durabilityPerSweep = 1;
    public boolean fakePlayers = false;
    public boolean replantFromInventory = true;
    /** Seeds and crops in the main hand count as an empty hand on a ripe crop. */
    public boolean farmItems = true;
    /** Tall plants, cut above their bottom block. Cactus and bamboo take real breaking by hand, so they start off. */
    public boolean sugarCane = true;
    public boolean cactus = false;
    public boolean bamboo = false;
    /** On: nothing tramples farmland, players or mobs. Off: vanilla. */
    public boolean noTrample = false;
    /** Harvested crops drop XP orbs: chance in percent and amount per crop. Vanilla crops give none, so it starts off. */
    public boolean cropXp = false;
    public int xpChance = 50;
    public int xpAmount = 1;
    /** "clicked" (the band starts at the clicked crop) or "feet" (it starts in front of the player). */
    public String arcOrigin = "clicked";
    /** Strike window as fractions of the swing length (contact at strikeStart). */
    public double strikeStart = 0.4;
    public double strikeEnd = 0.7;

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final String NAME = "harvestsweep.json";
    private static Config current = new Config();
    private static Path file;

    public static synchronized Config get() {
        return current;
    }

    public static synchronized void load() {
        file = Platform.get().configDir().resolve(NAME);
        Config c = null;
        try {
            if (Files.isRegularFile(file)) c = GSON.fromJson(Files.readString(file), Config.class);
        } catch (Exception e) {
            HarvestSweep.LOG.warn("Harvest Sweep: cannot read {}, using defaults ({})", file, e.toString());
        }
        current = c == null ? new Config() : c;
        current.clamp();
        save();
    }

    public static int clampWidth(int w) {
        int c = Math.clamp(w, 1, 9);
        return c % 2 == 0 ? c - 1 : c;
    }

    public static int clampDepth(int d) {
        return Math.clamp(d, 1, 5);
    }

    /** A five-tier file (gold shared wood's size, copper shared stone's) keeps its sizes. */
    private static int[] addGoldAndCopper(int[] a) {
        return a != null && a.length == 5 ? new int[] {a[0], a[1], a[2], a[3], a[4], a[0], a[1]} : a;
    }

    public void clamp() {
        width = addGoldAndCopper(width);
        depth = addGoldAndCopper(depth);
        if (width == null || width.length != TIERS) width = new Config().width;
        if (depth == null || depth.length != TIERS) depth = new Config().depth;
        for (int i = 0; i < TIERS; i++) {
            int w = clampWidth(width[i]), d = clampDepth(depth[i]);
            if (w != width[i] || d != depth[i]) HarvestSweep.LOG.warn("Harvest Sweep: tier {} size {}x{} clamped to {}x{}", i + 1, width[i], depth[i], w, d);
            width[i] = w;
            depth[i] = d;
        }
        yRange = Math.clamp(yRange, 0, 3);
        cooldownTicks = Math.clamp(cooldownTicks, 0, 200);
        xpChance = Math.clamp(xpChance, 1, 100);
        xpAmount = Math.clamp(xpAmount, 1, 20);
        durabilityPerSweep = Math.clamp(durabilityPerSweep, 0, 10);
        if (!"clicked".equals(arcOrigin) && !"feet".equals(arcOrigin)) arcOrigin = "clicked";
        strikeStart = Math.clamp(strikeStart, 0.1, 0.9);
        strikeEnd = Math.clamp(strikeEnd, strikeStart, 1.0);
        version = VERSION;
    }

    /** /harvestsweep tune: returns null on success, else what is wrong. */
    public static synchronized String tune(String key, String value) {
        Config c = current;
        try {
            if (key.startsWith("width.") || key.startsWith("depth.")) {
                int tier = Integer.parseInt(key.substring(6));
                if (tier < 1 || tier > TIERS) return "tier must be 1-7 (1 wood, 2 stone, 3 iron, 4 diamond, 5 netherite, 6 gold, 7 copper)";
                if (key.startsWith("width.")) c.width[tier - 1] = Integer.parseInt(value);
                else c.depth[tier - 1] = Integer.parseInt(value);
            } else {
                switch (key) {
                    case "cooldown" -> c.cooldownTicks = Integer.parseInt(value);
                    case "yRange" -> c.yRange = Integer.parseInt(value);
                    case "durability" -> c.durabilityPerSweep = Integer.parseInt(value);
                    case "origin" -> c.arcOrigin = value;
                    case "single" -> c.single = Boolean.parseBoolean(value);
                    case "sweep" -> c.sweep = Boolean.parseBoolean(value);
                    case "farmItems" -> c.farmItems = Boolean.parseBoolean(value);
                    case "noTrample" -> c.noTrample = Boolean.parseBoolean(value);
                    case "cropXp" -> c.cropXp = Boolean.parseBoolean(value);
                    case "xpChance" -> c.xpChance = Integer.parseInt(value);
                    case "xpAmount" -> c.xpAmount = Integer.parseInt(value);
                    case "fakePlayers" -> c.fakePlayers = Boolean.parseBoolean(value);
                    case "strikeStart" -> c.strikeStart = Double.parseDouble(value);
                    case "strikeEnd" -> c.strikeEnd = Double.parseDouble(value);
                    default -> {
                        return "unknown key (width.N depth.N cooldown yRange durability origin single sweep farmItems noTrample cropXp xpChance xpAmount fakePlayers strikeStart strikeEnd)";
                    }
                }
            }
        } catch (NumberFormatException e) {
            return "not a number: " + value;
        }
        c.clamp();
        save();
        return null;
    }

    public static synchronized void save() {
        if (current == null || file == null) return;
        try {
            Files.createDirectories(file.getParent());
            Files.writeString(file, GSON.toJson(current));
        } catch (Exception e) {
            HarvestSweep.LOG.warn("Harvest Sweep: cannot write {} ({})", file, e.toString());
        }
    }
}
