package io.github.profetgit.harvestsweep.platform;

import java.nio.file.Path;
import java.util.Collection;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;

/**
 * What the mod needs from the mod loader. Each loader's entry class in {@code platform/<loader>/} implements it, calls
 * {@link #set} first, and calls the common hooks from the loader's events.
 */
public interface Platform {
    record ModInfo(String id, String name) {}

    String loader();

    Path configDir();

    Path gameDir();

    boolean isModLoaded(String modId);

    List<ModInfo> mods();

    boolean isClient();

    /** The loader's check before the mod breaks one block (claims, protection); false = refused. */
    boolean beforeBreak(ServerLevel level, ServerPlayer player, BlockPos pos, BlockState state);

    /** Tells other mods the block was broken. NeoForge and Forge have no event after a break. */
    default void afterBreak(ServerLevel level, ServerPlayer player, BlockPos pos, BlockState state) {
    }

    boolean isFakePlayer(ServerPlayer player);

    /** Tests: the loader's own fake player for this level, or null where the loader has none. */
    default @Nullable ServerPlayer testFakePlayer(ServerLevel level) {
        return null;
    }

    /** True when this player's client takes the payload; a vanilla client takes none. */
    boolean canSend(ServerPlayer player, CustomPacketPayload.Type<?> type);

    void send(ServerPlayer player, CustomPacketPayload payload);

    default Collection<ServerPlayer> tracking(ServerLevel level, BlockPos pos) {
        return level.getChunkSource().chunkMap.getPlayers(ChunkPos.containing(pos), false);
    }

    static Platform get() {
        return Holder.current;
    }

    static void set(Platform platform) {
        Holder.current = platform;
    }

    final class Holder {
        private static volatile Platform current;

        private Holder() {
        }
    }
}
