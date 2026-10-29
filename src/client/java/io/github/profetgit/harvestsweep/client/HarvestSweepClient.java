package io.github.profetgit.harvestsweep.client;

import io.github.profetgit.harvestsweep.net.Hello;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;

/** Client stub (M0). Animation and first-person sweep arrive in M2-M3; this session does not own them. */
public final class HarvestSweepClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> {
            if (ClientPlayNetworking.canSend(Hello.TYPE)) ClientPlayNetworking.send(new Hello(Hello.VERSION));
        });
    }
}
