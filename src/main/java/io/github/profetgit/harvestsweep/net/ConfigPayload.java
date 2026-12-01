package io.github.profetgit.harvestsweep.net;

import io.github.profetgit.harvestsweep.Config;
import io.github.profetgit.harvestsweep.HarvestSweep;
import io.github.profetgit.harvestsweep.platform.Platform;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;

/**
 * Server to client: the part of the server config the shared arc function and the client prediction need (PRD 5.8).
 * Sent on join to clients that registered it; the client uses it instead of its own file while it is connected.
 */
public record ConfigPayload(boolean sweep, int[] width, int[] depth, int yRange, int cooldownTicks, boolean originFeet,
                            double strikeStart, double strikeEnd, boolean sugarCane, boolean cactus, boolean bamboo, boolean farmItems) implements CustomPacketPayload {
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
            buf.writeBoolean(p.originFeet);
            buf.writeDouble(p.strikeStart);
            buf.writeDouble(p.strikeEnd);
            buf.writeBoolean(p.sugarCane);
            buf.writeBoolean(p.cactus);
            buf.writeBoolean(p.bamboo);
            buf.writeBoolean(p.farmItems);
        },
        buf -> {
            boolean sweep = buf.readBoolean();
            int n = buf.readUnsignedByte();
            int[] w = new int[n], d = new int[n];
            for (int i = 0; i < n; i++) {
                w[i] = buf.readUnsignedByte();
                d[i] = buf.readUnsignedByte();
            }
            return new ConfigPayload(sweep, w, d, buf.readUnsignedByte(), buf.readVarInt(), buf.readBoolean(),
                buf.readDouble(), buf.readDouble(), buf.readBoolean(), buf.readBoolean(), buf.readBoolean(), buf.readBoolean());
        });

    @Override
    public Type<ConfigPayload> type() {
        return TYPE;
    }

    public static ConfigPayload of(Config c) {
        return new ConfigPayload(c.sweep, c.width.clone(), c.depth.clone(), c.yRange, c.cooldownTicks, "feet".equals(c.arcOrigin),
            c.strikeStart, c.strikeEnd, c.sugarCane, c.cactus, c.bamboo, c.farmItems);
    }

    /** The server's config changed while players are connected (the settings screen in singleplayer or on a LAN host). */
    public static void broadcast(net.minecraft.server.MinecraftServer server) {
        for (var player : server.getPlayerList().getPlayers()) sendTo(player);
    }

    public static void sendTo(ServerPlayer player) {
        if (Platform.get().canSend(player, TYPE)) Platform.get().send(player, of(Config.get()));
    }
}
