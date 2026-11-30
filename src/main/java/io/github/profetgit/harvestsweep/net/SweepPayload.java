package io.github.profetgit.harvestsweep.net;

import io.github.profetgit.harvestsweep.HarvestSweep;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;

/**
 * Server to client: a sweep has started (PRD 5.5). Sent before any of its crops breaks, on the same connection, so the
 * client knows which block updates that follow belong to stalks. Cells are offsets from {@code origin} (one byte
 * each) plus the tick offset from {@code start} at which the server breaks them; about 4 bytes a crop.
 */
public record SweepPayload(int id, int sweeper, BlockPos origin, int dir, boolean fromRight, boolean mainHand, long start, int swing, int contact,
                           boolean single, List<Cell> cells) implements CustomPacketPayload {
    public record Cell(int dx, int dy, int dz, int tick) {
    }

    public static final Type<SweepPayload> TYPE = new Type<>(HarvestSweep.id("sweep"));
    private static int nextId;

    public static final StreamCodec<RegistryFriendlyByteBuf, SweepPayload> CODEC = StreamCodec.of(
        (buf, p) -> {
            buf.writeVarInt(p.id);
            buf.writeVarInt(p.sweeper);
            buf.writeBlockPos(p.origin);
            buf.writeByte(p.dir | (p.fromRight ? 8 : 0) | (p.mainHand ? 16 : 0) | (p.single ? 32 : 0));
            buf.writeVarLong(p.start);
            buf.writeByte(p.swing);
            buf.writeByte(p.contact);
            buf.writeByte(p.cells.size());
            for (Cell c : p.cells) {
                buf.writeByte(c.dx);
                buf.writeByte(c.dy);
                buf.writeByte(c.dz);
                buf.writeByte(c.tick);
            }
        },
        buf -> {
            int id = buf.readVarInt();
            int sweeper = buf.readVarInt();
            BlockPos origin = buf.readBlockPos();
            int flags = buf.readUnsignedByte();
            long start = buf.readVarLong();
            int swing = buf.readUnsignedByte();
            int contact = buf.readUnsignedByte();
            int n = buf.readUnsignedByte();
            List<Cell> cells = new ArrayList<>(n);
            for (int i = 0; i < n; i++) cells.add(new Cell(buf.readByte(), buf.readByte(), buf.readByte(), buf.readUnsignedByte()));
            return new SweepPayload(id, sweeper, origin, flags & 7, (flags & 8) != 0, (flags & 16) != 0, start, swing, contact, (flags & 32) != 0, cells);
        });

    @Override
    public Type<SweepPayload> type() {
        return TYPE;
    }

    public BlockPos pos(Cell c) {
        return origin.offset(c.dx, c.dy, c.dz);
    }

    static void register() {
        PayloadTypeRegistry.clientboundPlay().register(TYPE, CODEC);
    }

    /** Called by the sweep start once its cells are fixed: to every tracking player whose client registered the payload. */
    public static void send(ServerLevel level, ServerPlayer sweeper, InteractionHand hand, BlockPos clicked, int dir, boolean fromRight,
                            long start, int swing, int contact, List<BlockPos> positions, int[] ticks) {
        List<Cell> cells = new ArrayList<>(positions.size());
        for (int i = 0; i < positions.size(); i++) {
            BlockPos p = positions.get(i);
            int dx = p.getX() - clicked.getX(), dy = p.getY() - clicked.getY(), dz = p.getZ() - clicked.getZ();
            if (dx < -128 || dx > 127 || dy < -128 || dy > 127 || dz < -128 || dz > 127) continue;
            cells.add(new Cell(dx, dy, dz, Math.min(255, ticks[i])));
        }
        if ("B".equals(System.getProperty("harvestsweep.approach"))) io.github.profetgit.harvestsweep.spike.DisplayStalks.onSweep(level, dir, fromRight, start, positions, ticks);
        SweepPayload payload = new SweepPayload(nextId++ & 0xFFFF, sweeper.getId(), clicked, dir, fromRight, hand == InteractionHand.MAIN_HAND, start,
            Math.min(255, swing), Math.min(255, contact), false, cells);
        broadcast(level, sweeper, payload);
    }

    /** A hand pick: one crop, no swing. Sent before the crop breaks, so a client with the mod can animate it. */
    public static void sendSingle(ServerLevel level, ServerPlayer picker, BlockPos pos) {
        int dir = io.github.profetgit.harvestsweep.sweep.Arc.snap(picker.getYRot());
        boolean fromRight = picker.getMainArm() == net.minecraft.world.entity.HumanoidArm.RIGHT;
        broadcast(level, picker, new SweepPayload(nextId++ & 0xFFFF, picker.getId(), pos, dir, fromRight, true, level.getGameTime(), 0, 0, true,
            List.of(new Cell(0, 0, 0, 0))));
    }

    private static void broadcast(ServerLevel level, ServerPlayer sweeper, SweepPayload payload) {
        BlockPos clicked = payload.origin;
        for (ServerPlayer viewer : PlayerLookup.tracking(level, clicked)) {
            if (ServerPlayNetworking.canSend(viewer, TYPE)) ServerPlayNetworking.send(viewer, payload);
        }
        if (!PlayerLookup.tracking(level, clicked).contains(sweeper) && ServerPlayNetworking.canSend(sweeper, TYPE)) ServerPlayNetworking.send(sweeper, payload);
    }
}
