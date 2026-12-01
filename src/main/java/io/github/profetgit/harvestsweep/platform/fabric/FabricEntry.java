package io.github.profetgit.harvestsweep.platform.fabric;

//? fabric {
import io.github.profetgit.harvestsweep.HarvestSweep;
import io.github.profetgit.harvestsweep.net.ConfigPayload;
import io.github.profetgit.harvestsweep.net.Hello;
import io.github.profetgit.harvestsweep.net.SweepPayload;
import io.github.profetgit.harvestsweep.platform.Platform;
import io.github.profetgit.harvestsweep.selftest.TestMods;
import io.github.profetgit.harvestsweep.server.ServerHooks;
import java.nio.file.Path;
import java.util.Collection;
import java.util.List;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.api.EnvType;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.entity.FakePlayer;
import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.state.BlockState;

/** Fabric and Quilt (Quilt loads the Fabric jar). */
public final class FabricEntry implements ModInitializer, Platform {
    private static final Identifier LATE = HarvestSweep.id("late");

    @Override
    public void onInitialize() {
        Platform.set(this);
        HarvestSweep.init();
        if (TestMods.wanted()) TestMods.register();
        //? if >=1.20.5 {
        PayloadTypeRegistry.serverboundPlay().register(Hello.TYPE, Hello.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(SweepPayload.TYPE, SweepPayload.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(ConfigPayload.TYPE, ConfigPayload.CODEC);
        //?}
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> ServerHooks.join(handler.getPlayer()));
        //? if >=1.20.5 {
        ServerPlayNetworking.registerGlobalReceiver(Hello.TYPE, (msg, ctx) -> ctx.server().execute(() -> ServerHooks.hello(ctx.player(), msg.version())));
        //?} else {
        /*ServerPlayNetworking.registerGlobalReceiver(Hello.TYPE.id(), (server, player, handler, buf, sender) -> {
            Hello msg = Hello.CODEC.decode(buf);
            server.execute(() -> ServerHooks.hello(player, msg.version()));
        });
        *///?}
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> ServerHooks.leave(handler.getPlayer()));
        UseBlockCallback.EVENT.addPhaseOrdering(Event.DEFAULT_PHASE, LATE);
        UseBlockCallback.EVENT.register(LATE, ServerHooks::useBlock);
        UseItemCallback.EVENT.register(ServerHooks::useItem);
        ServerTickEvents.END_LEVEL_TICK.register(ServerHooks::levelTickEnd);
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> ServerHooks.serverStopping());
        CommandRegistrationCallback.EVENT.register((dispatcher, context, selection) -> ServerHooks.commands(dispatcher));
    }

    @Override
    public String loader() {
        return FabricLoader.getInstance().isModLoaded("quilt_loader") ? "quilt" : "fabric";
    }

    @Override
    public Path configDir() {
        return FabricLoader.getInstance().getConfigDir();
    }

    @Override
    public Path gameDir() {
        return FabricLoader.getInstance().getGameDir();
    }

    @Override
    public boolean isModLoaded(String modId) {
        return FabricLoader.getInstance().isModLoaded(modId);
    }

    @Override
    public List<ModInfo> mods() {
        return FabricLoader.getInstance().getAllMods().stream()
            .map(m -> new ModInfo(m.getMetadata().getId(), m.getMetadata().getName())).toList();
    }

    @Override
    public boolean isClient() {
        return FabricLoader.getInstance().getEnvironmentType() == EnvType.CLIENT;
    }

    @Override
    public boolean beforeBreak(ServerLevel level, ServerPlayer player, BlockPos pos, BlockState state) {
        return PlayerBlockBreakEvents.BEFORE.invoker().beforeBlockBreak(level, player, pos, state, null);
    }

    @Override
    public void afterBreak(ServerLevel level, ServerPlayer player, BlockPos pos, BlockState state) {
        PlayerBlockBreakEvents.AFTER.invoker().afterBlockBreak(level, player, pos, state, null);
    }

    @Override
    public boolean isFakePlayer(ServerPlayer player) {
        return player instanceof FakePlayer;
    }

    @Override
    public ServerPlayer testFakePlayer(ServerLevel level) {
        return FakePlayer.get(level);
    }

    //? if >=1.20.5 {
    @Override
    public boolean canSend(ServerPlayer player, CustomPacketPayload.Type<?> type) {
        return ServerPlayNetworking.canSend(player, type);
    }

    @Override
    public void send(ServerPlayer player, CustomPacketPayload payload) {
        ServerPlayNetworking.send(player, payload);
    }
    //?} else {
    /*@Override
    public boolean canSend(ServerPlayer player, CustomPacketPayload.Type<?> type) {
        return player.connection != null && ServerPlayNetworking.canSend(player, type.id());
    }

    // SweepPayload and ConfigPayload are the server-to-client payloads
    @Override
    public void send(ServerPlayer player, CustomPacketPayload payload) {
        net.minecraft.network.FriendlyByteBuf buf = net.fabricmc.fabric.api.networking.v1.PacketByteBufs.create();
        if (payload instanceof SweepPayload m) SweepPayload.CODEC.encode(buf, m);
        else if (payload instanceof ConfigPayload m) ConfigPayload.CODEC.encode(buf, m);
        else return;
        ServerPlayNetworking.send(player, payload.type().id(), buf);
    }
    *///?}

    @Override
    public Collection<ServerPlayer> tracking(ServerLevel level, BlockPos pos) {
        return PlayerLookup.tracking(level, pos);
    }
}
//?}
