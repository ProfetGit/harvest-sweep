package io.github.profetgit.harvestsweep.client;

import io.github.profetgit.harvestsweep.HarvestSweep;
import io.github.profetgit.harvestsweep.client.ui.HarvestSettings;
import io.github.profetgit.profetsettings.ProfetSettings;
import io.github.profetgit.harvestsweep.client.anim.Stalks;
import io.github.profetgit.harvestsweep.client.anim.Sweeper;
import io.github.profetgit.harvestsweep.net.ConfigPayload;
import io.github.profetgit.harvestsweep.net.SweepPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;

/**
 * Client side: what the loader's client events call (the sweep and config payloads, the animation tick). The loader's
 * client class says hello on join. Optional: the server never needs it.
 */
public final class HarvestSweepClient {
    private HarvestSweepClient() {
    }

    public static void init() {
        ClientConfig.load();
        ProfetSettings.register(HarvestSweep.ID, HarvestSettings::create);
    }

    public static void join() {
        Synced.clear();
    }

    public static void disconnect() {
        Synced.clear();
        Stalks.reset();
    }

    public static void tick(Minecraft mc) {
        Stalks.tick(mc);
    }

    public static InteractionResult useBlock(Player player, Level level, InteractionHand hand, BlockHitResult hit) {
        return Sweeper.onUse(player, level, hand, hit);
    }

    public static void received(SweepPayload payload) {
        Stalks.onSweep(payload);
    }

    public static void received(ConfigPayload payload) {
        Synced.set(payload);
    }
}
