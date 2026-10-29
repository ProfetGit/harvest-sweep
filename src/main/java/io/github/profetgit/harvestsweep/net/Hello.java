package io.github.profetgit.harvestsweep.net;

import io.github.profetgit.harvestsweep.HarvestSweep;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Client to server, once per join: "I have the mod, protocol {@code version}". The mechanic never depends on it; the
 * server only uses it to decide who gets animation payloads.
 */
public record Hello(int version) implements CustomPacketPayload {
    public static final int VERSION = 1;
    public static final Type<Hello> TYPE = new Type<>(HarvestSweep.id("hello"));
    public static final StreamCodec<RegistryFriendlyByteBuf, Hello> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, Hello::version, Hello::new);
    private static final Map<UUID, Integer> MODDED = new ConcurrentHashMap<>();

    @Override
    public Type<Hello> type() {
        return TYPE;
    }

    public static boolean has(UUID player) {
        return MODDED.containsKey(player);
    }

    public static void register() {
        PayloadTypeRegistry.serverboundPlay().register(TYPE, CODEC);
        SweepPayload.register();
        ConfigPayload.register();
        ServerPlayNetworking.registerGlobalReceiver(TYPE, (msg, ctx) -> ctx.server().execute(() -> MODDED.put(ctx.player().getUUID(), msg.version())));
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> MODDED.remove(handler.getPlayer().getUUID()));
    }
}
