package io.github.profetgit.harvestsweep.net;

import io.github.profetgit.harvestsweep.Config;
import io.github.profetgit.harvestsweep.HarvestSweep;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Server to client: the part of the server config the shared arc function and the client prediction need (PRD 5.8).
 * Sent on join to clients that registered it; the client uses it instead of its own file while it is connected.
 */
public record ConfigPayload(boolean sweep, int[] width, int[] depth, int yRange, int cooldownTicks, int maxCrops, boolean originFeet,
                            double strikeStart, double strikeEnd) implements CustomPacketPayload {
    public static final Type<ConfigPayload> TYPE = new Type<>(HarvestSweep.id("config"));

    public static final StreamCodec<RegistryFriendlyByteBuf, ConfigPayload> CODEC = StreamCodec.of(
        (buf, p) -> {
            buf.writeBoolean(p.sweep);
            buf.writeByte(p.width.length);
            for (int i = 0; i < p.width.length; i++) {
                buf.writeByte(p.width[i]);
                buf.writeByte(p.depth[i]);
            }
            buf.writeByte(p.yRange);
            buf.writeVarInt(p.cooldownTicks);
            buf.writeByte(p.maxCrops);
            buf.writeBoolean(p.originFeet);
            buf.writeDouble(p.strikeStart);
            buf.writeDouble(p.strikeEnd);
        },
        buf -> {
            boolean sweep = buf.readBoolean();
            int n = buf.readUnsignedByte();
            int[] w = new int[n], d = new int[n];
            for (int i = 0; i < n; i++) {
                w[i] = buf.readUnsignedByte();
                d[i] = buf.readUnsignedByte();
            }
            return new ConfigPayload(sweep, w, d, buf.readUnsignedByte(), buf.readVarInt(), buf.readUnsignedByte(), buf.readBoolean(),
                buf.readDouble(), buf.readDouble());
        });

    @Override
    public Type<ConfigPayload> type() {
        return TYPE;
    }

    public static ConfigPayload of(Config c) {
        return new ConfigPayload(c.sweep, c.width.clone(), c.depth.clone(), c.yRange, c.cooldownTicks, c.maxCropsPerSweep, "feet".equals(c.arcOrigin),
            c.strikeStart, c.strikeEnd);
    }

    static void register() {
        PayloadTypeRegistry.clientboundPlay().register(TYPE, CODEC);
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            if (ServerPlayNetworking.canSend(handler.getPlayer(), TYPE)) ServerPlayNetworking.send(handler.getPlayer(), of(Config.get()));
        });
    }
}
