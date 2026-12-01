package io.github.profetgit.harvestsweep.platform.fabric;

//? fabric {
import com.terraformersmc.modmenu.api.ConfigScreenFactory;
import com.terraformersmc.modmenu.api.ModMenuApi;
import io.github.profetgit.harvestsweep.HarvestSweep;
import io.github.profetgit.profetsettings.ProfetSettings;

/** Mod Menu's settings button (only loaded when Mod Menu is installed). */
public final class ModMenuEntry implements ModMenuApi {
    @Override
    public ConfigScreenFactory<?> getModConfigScreenFactory() {
        return parent -> ProfetSettings.screen(parent, HarvestSweep.ID);
    }
}
//?}
