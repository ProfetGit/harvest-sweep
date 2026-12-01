package io.github.profetgit.harvestsweep.platform.fabric;

//? fabric {
import io.github.profetgit.harvestsweep.client.HarvestSweepClient;
import io.github.profetgit.harvestsweep.net.ConfigPayload;
import io.github.profetgit.harvestsweep.net.Hello;
import io.github.profetgit.harvestsweep.net.SweepPayload;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;

public final class FabricClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        HarvestSweepClient.init();
        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> {
            HarvestSweepClient.join();
            //? if >=1.20.5 {
            if (ClientPlayNetworking.canSend(Hello.TYPE)) ClientPlayNetworking.send(new Hello(Hello.VERSION));
            //?} else {
            /*if (ClientPlayNetworking.canSend(Hello.TYPE.id())) {
                net.minecraft.network.FriendlyByteBuf buf = net.fabricmc.fabric.api.networking.v1.PacketByteBufs.create();
                Hello.CODEC.encode(buf, new Hello(Hello.VERSION));
                ClientPlayNetworking.send(Hello.TYPE.id(), buf);
            }
            *///?}
        });
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> HarvestSweepClient.disconnect());
        //? if >=1.20.5 {
        ClientPlayNetworking.registerGlobalReceiver(SweepPayload.TYPE, (payload, ctx) -> HarvestSweepClient.received(payload));
        ClientPlayNetworking.registerGlobalReceiver(ConfigPayload.TYPE, (payload, ctx) -> HarvestSweepClient.received(payload));
        //?} else {
        /*// queued among the vanilla packets: a sweep is known before the block updates after it
        ClientPlayNetworking.registerGlobalReceiver(SweepPayload.TYPE.id(), (client, handler, buf, sender) -> {
            SweepPayload payload = SweepPayload.CODEC.decode(buf);
            client.execute(() -> HarvestSweepClient.received(payload));
        });
        ClientPlayNetworking.registerGlobalReceiver(ConfigPayload.TYPE.id(), (client, handler, buf, sender) -> {
            ConfigPayload payload = ConfigPayload.CODEC.decode(buf);
            client.execute(() -> HarvestSweepClient.received(payload));
        });
        *///?}
        UseBlockCallback.EVENT.register(HarvestSweepClient::useBlock);
        ClientTickEvents.END_CLIENT_TICK.register(HarvestSweepClient::tick);
    }
}
//?}
