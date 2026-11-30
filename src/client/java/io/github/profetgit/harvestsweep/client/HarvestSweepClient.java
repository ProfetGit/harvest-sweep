package io.github.profetgit.harvestsweep.client;

import io.github.profetgit.harvestsweep.HarvestSweep;
import io.github.profetgit.harvestsweep.client.ui.HarvestSettings;
import io.github.profetgit.profetsettings.ProfetSettings;
import io.github.profetgit.harvestsweep.client.anim.Stalks;
import io.github.profetgit.harvestsweep.client.anim.Sweeper;
import io.github.profetgit.harvestsweep.net.ConfigPayload;
import io.github.profetgit.harvestsweep.net.Hello;
import io.github.profetgit.harvestsweep.net.SweepPayload;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;

/** Client side: says hello, receives the sweep and config payloads, ticks the animations. Optional: the server never needs it. */
public final class HarvestSweepClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        ClientConfig.load();
        ProfetSettings.register(HarvestSweep.ID, HarvestSettings::create);
        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> {
            Synced.clear();
            if (ClientPlayNetworking.canSend(Hello.TYPE)) ClientPlayNetworking.send(new Hello(Hello.VERSION));
        });
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
            Synced.clear();
            Stalks.reset();
        });
        ClientPlayNetworking.registerGlobalReceiver(SweepPayload.TYPE, (payload, ctx) -> Stalks.onSweep(payload));
        ClientPlayNetworking.registerGlobalReceiver(ConfigPayload.TYPE, (payload, ctx) -> Synced.set(payload));
        Sweeper.register();
        ClientTickEvents.END_CLIENT_TICK.register(Stalks::tick);
    }
}
