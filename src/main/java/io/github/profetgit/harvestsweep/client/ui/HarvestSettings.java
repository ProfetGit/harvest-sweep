package io.github.profetgit.harvestsweep.client.ui;

import io.github.profetgit.harvestsweep.Config;
import io.github.profetgit.harvestsweep.HarvestSweep;
import io.github.profetgit.harvestsweep.client.ClientConfig;
import io.github.profetgit.harvestsweep.net.ConfigPayload;
import io.github.profetgit.profetsettings.ModDef;
import io.github.profetgit.profetsettings.ProfetSettings;
import io.github.profetgit.profetsettings.Setting;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Function;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.language.I18n;

/**
 * Harvest Sweep's page on the shared Profet screen. The look rows are this client's own; the harvesting rows are the
 * server's rules, so they are listed only where this game runs the server (singleplayer, a LAN host, the title screen).
 */
public final class HarvestSettings {
    private HarvestSettings() {
    }

    private static String t(String key) {
        return I18n.get("harvestsweep." + key);
    }

    private static Setting look(String k, Function<ClientConfig, Boolean> get, BiConsumer<ClientConfig, Boolean> set) {
        return Setting.bool(k, t("setting." + k), t("setting." + k + ".desc"), () -> get.apply(ClientConfig.get()), v -> set.accept(ClientConfig.get(), v),
            get.apply(new ClientConfig()));
    }

    private static Setting rule(String k, Function<Config, Boolean> get, BiConsumer<Config, Boolean> set) {
        return Setting.bool(k, t("setting." + k), t("setting." + k + ".desc"), () -> get.apply(Config.get()), v -> set.accept(Config.get(), v),
            get.apply(new Config()));
    }

    private static Setting number(String k, int min, int max, Function<Config, Integer> get, BiConsumer<Config, Integer> set) {
        return Setting.range(k, t("setting." + k), t("setting." + k + ".desc"), min, max, () -> get.apply(Config.get()), v -> set.accept(Config.get(), v),
            get.apply(new Config()));
    }

    public static ModDef create() {
        ModDef m = new ModDef(HarvestSweep.ID, "Harvest Sweep", "Harvest", ProfetSettings.modVersion(HarvestSweep.ID), t("tagline"),
            HarvestSweep.ID + ":icon.png")
            .issues("ProfetGit/harvest-sweep")
            .diagnostics(() -> "Shader pack active: " + io.github.profetgit.harvestsweep.client.compat.Iris.shaders());
        Minecraft mc = Minecraft.getInstance();
        m.onChange = () -> {
            ClientConfig.get().clamp();
            ClientConfig.save();
            Config.get().clamp();
            Config.save();
            var server = mc.getSingleplayerServer();
            if (server != null) server.execute(() -> ConfigPayload.broadcast(server));
        };
        m.group(t("group.look"),
            Setting.choice("harvestAnimation", t("setting.harvestAnimation"), t("setting.harvestAnimation.desc"),
                ClientConfig.STYLES.stream().map(s -> t("style." + s)).toArray(String[]::new),
                () -> ClientConfig.STYLES.indexOf(ClientConfig.get().harvestAnimation),
                i -> ClientConfig.get().harvestAnimation = ClientConfig.STYLES.get(i), ClientConfig.STYLES.indexOf(new ClientConfig().harvestAnimation))
                .preview("harvest"),
            Setting.range("popStrength", t("setting.popStrength"), t("setting.popStrength.desc"), 50, 150,
                () -> ClientConfig.get().popStrength, v -> ClientConfig.get().popStrength = v, new ClientConfig().popStrength).format(v -> v + "%").preview("pop"),
            look("popSound", c -> c.popSound, (c, v) -> c.popSound = v).preview("pop"),
            look("firstPersonSweep", c -> c.firstPersonSweep, (c, v) -> c.firstPersonSweep = v));
        m.scene("harvest", d -> new HarvestScene(false)).scene("pop", d -> new HarvestScene(true));
        if (mc.level == null || mc.getSingleplayerServer() != null) rules(m);
        m.preset(t("preset.default"));
        m.preset(t("preset.classic"), "harvestAnimation", ClientConfig.STYLES.indexOf("cut"));
        m.preset(t("preset.vanilla"), "harvestAnimation", ClientConfig.STYLES.indexOf("off"), "firstPersonSweep", false);
        return m;
    }

    private static void rules(ModDef m) {
        m.group(t("group.harvesting"),
            rule("sweep", c -> c.sweep, (c, v) -> c.sweep = v).preview("harvest"),
            rule("single", c -> c.single, (c, v) -> c.single = v).preview("hand"),
            rule("farmItems", c -> c.farmItems, (c, v) -> c.farmItems = v).preview("hand"),
            rule("replantFromInventory", c -> c.replantFromInventory, (c, v) -> c.replantFromInventory = v),
            rule("sugarCane", c -> c.sugarCane, (c, v) -> c.sugarCane = v),
            rule("cactus", c -> c.cactus, (c, v) -> c.cactus = v),
            rule("bamboo", c -> c.bamboo, (c, v) -> c.bamboo = v),
            rule("noTrample", c -> c.noTrample, (c, v) -> c.noTrample = v),
            rule("cropXp", c -> c.cropXp, (c, v) -> c.cropXp = v),
            number("xpChance", 1, 100, c -> c.xpChance, (c, v) -> c.xpChance = v).format(v -> v + "%"),
            number("xpAmount", 1, 20, c -> c.xpAmount, (c, v) -> c.xpAmount = v),
            Setting.choice("arcOrigin", t("setting.arcOrigin"), t("setting.arcOrigin.desc"), new String[] {t("origin.clicked"), t("origin.feet")},
                () -> "feet".equals(Config.get().arcOrigin) ? 1 : 0, i -> Config.get().arcOrigin = i == 1 ? "feet" : "clicked", 0).preview("origin"),
            number("cooldown", 0, 40, c -> c.cooldownTicks, (c, v) -> c.cooldownTicks = v).format(v -> String.format(java.util.Locale.ROOT, "%.2fs", v / 20f)),
            number("durability", 0, 10, c -> c.durabilityPerSweep, (c, v) -> c.durabilityPerSweep = v),
            number("yRange", 0, 3, c -> c.yRange, (c, v) -> c.yRange = v));
        m.scene("hand", d -> new HandScene());
        // an iron hoe, aimed off to the side and two rows out, so the two start points land on different crops
        m.scene("origin", d -> new ReachScene(3, 1, 2));
        List<Setting> sizes = new ArrayList<>();
        String[] widths = {"1", "3", "5", "7", "9"};
        // listed in the game's own order: wood, gold, stone, copper, iron, diamond, netherite
        for (int i : new int[] {0, 5, 1, 6, 2, 3, 4}) {
            int tier = i;
            String name = t("tier." + (i + 1));
            sizes.add(Setting.choice("width" + (i + 1), I18n.get("harvestsweep.setting.width", name), t("setting.width.desc"), widths,
                () -> (Config.get().width[tier] - 1) / 2, v -> Config.get().width[tier] = v * 2 + 1, (new Config().width[tier] - 1) / 2).preview("reach" + (i + 1)));
            sizes.add(Setting.range("depth" + (i + 1), I18n.get("harvestsweep.setting.depth", name), t("setting.depth.desc"), 1, 5,
                () -> Config.get().depth[tier], v -> Config.get().depth[tier] = v, new Config().depth[tier]).preview("reach" + (i + 1)));
            m.scene("reach" + (i + 1), d -> new ReachScene(tier + 1, 0, 0));
        }
        m.group(t("group.reach"), sizes.toArray(Setting[]::new));
    }
}
