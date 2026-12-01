package io.github.profetgit.harvestsweep.platform.forge;

import io.github.profetgit.harvestsweep.HarvestSweep;
import io.github.profetgit.harvestsweep.net.ConfigPayload;
import io.github.profetgit.harvestsweep.net.Hello;
import io.github.profetgit.harvestsweep.net.SweepPayload;
import io.github.profetgit.harvestsweep.net.legacy.CustomPacketPayload;
import io.github.profetgit.harvestsweep.platform.Platform;
import io.github.profetgit.harvestsweep.selftest.TestMods;
import io.github.profetgit.harvestsweep.server.ServerHooks;
import java.nio.file.Path;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.fml.loading.FMLEnvironment;
import net.minecraftforge.fml.loading.FMLPaths;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;
import net.minecraftforge.registries.RegisterEvent;

// Forge 47 (1.20.1, also NeoForge 47.1): its events into the common hooks; the channel accepts a missing peer, so vanilla clients and servers still connect
@Mod("harvestsweep")
public final class ForgeEntry implements Platform {
    private static final String PROTOCOL = "1";
    static SimpleChannel channel;

    public ForgeEntry() {
        Platform.set(this);
        HarvestSweep.init();
        channel = NetworkRegistry.newSimpleChannel(HarvestSweep.id("main"), () -> PROTOCOL,
            NetworkRegistry.acceptMissingOr(PROTOCOL), NetworkRegistry.acceptMissingOr(PROTOCOL));
        channel.messageBuilder(Hello.class, 0, NetworkDirection.PLAY_TO_SERVER).encoder((m, buf) -> Hello.CODEC.encode(buf, m)).decoder(Hello.CODEC::decode)
            .consumerMainThread((msg, ctx) -> {
                ServerPlayer p = ctx.get().getSender();
                if (p != null) ServerHooks.hello(p, msg.version());
            }).add();
        // handled on the main thread, queued among the vanilla packets: a sweep is known before the block updates after it
        channel.messageBuilder(SweepPayload.class, 1, NetworkDirection.PLAY_TO_CLIENT).encoder((m, buf) -> SweepPayload.CODEC.encode(buf, m))
            .decoder(SweepPayload.CODEC::decode).consumerMainThread((msg, ctx) -> ForgeClientEntry.received(msg)).add();
        channel.messageBuilder(ConfigPayload.class, 2, NetworkDirection.PLAY_TO_CLIENT).encoder((m, buf) -> ConfigPayload.CODEC.encode(buf, m))
            .decoder(ConfigPayload.CODEC::decode).consumerMainThread((msg, ctx) -> ForgeClientEntry.received(msg)).add();
        IEventBus modBus = FMLJavaModLoadingContext.get().getModEventBus();
        if (TestMods.wanted()) {
            // Forge's registries are locked outside their own events and take entries through the event's helper
            modBus.addListener((RegisterEvent e) -> {
                e.register(Registries.BLOCK, h -> TestMods.registerBlocks((key, block) -> h.register(key.location(), block)));
                e.register(Registries.ITEM, h -> TestMods.registerItems((key, item) -> h.register(key.location(), item)));
            });
        }
        IEventBus bus = MinecraftForge.EVENT_BUS;
        // low priority: other mods' handlers, which may claim the click, run first
        bus.addListener(EventPriority.LOW, false, (PlayerInteractEvent.RightClickBlock e) -> {
            if (e.getUseBlock() == Event.Result.DENY) return;
            InteractionResult r = ServerHooks.useBlock(e.getEntity(), e.getLevel(), e.getHand(), e.getHitVec());
            if (r == InteractionResult.PASS) return;
            e.setCancellationResult(r);
            e.setCanceled(true);
        });
        bus.addListener((PlayerInteractEvent.RightClickItem e) -> {
            InteractionResult r = ServerHooks.useItem(e.getEntity(), e.getLevel(), e.getHand());
            if (r == InteractionResult.PASS) return;
            e.setCancellationResult(r);
            e.setCanceled(true);
        });
        bus.addListener((TickEvent.LevelTickEvent e) -> {
            if (e.phase == TickEvent.Phase.END && e.level instanceof ServerLevel level) ServerHooks.levelTickEnd(level);
        });
        bus.addListener((ServerStoppingEvent e) -> ServerHooks.serverStopping());
        bus.addListener((PlayerEvent.PlayerLoggedInEvent e) -> {
            if (e.getEntity() instanceof ServerPlayer p) ServerHooks.join(p);
        });
        bus.addListener((PlayerEvent.PlayerLoggedOutEvent e) -> {
            if (e.getEntity() instanceof ServerPlayer p) ServerHooks.leave(p);
        });
        bus.addListener((RegisterCommandsEvent e) -> ServerHooks.commands(e.getDispatcher()));
        if (FMLEnvironment.dist == Dist.CLIENT) ForgeClientEntry.register();
    }

    @Override
    public String loader() {
        return "forge";
    }

    @Override
    public Path configDir() {
        return FMLPaths.CONFIGDIR.get();
    }

    @Override
    public Path gameDir() {
        return FMLPaths.GAMEDIR.get();
    }

    @Override
    public boolean isModLoaded(String modId) {
        return ModList.get().isLoaded(modId);
    }

    @Override
    public List<ModInfo> mods() {
        return ModList.get().getMods().stream().map(m -> new ModInfo(m.getModId(), m.getDisplayName())).toList();
    }

    @Override
    public boolean isClient() {
        return FMLEnvironment.dist == Dist.CLIENT;
    }

    // post returns true when a listener cancelled
    @Override
    public boolean beforeBreak(ServerLevel level, ServerPlayer player, BlockPos pos, BlockState state) {
        return !MinecraftForge.EVENT_BUS.post(new BlockEvent.BreakEvent(level, pos, state, player));
    }

    @Override
    public boolean isFakePlayer(ServerPlayer player) {
        return player instanceof FakePlayer;
    }

    @Override
    public ServerPlayer testFakePlayer(ServerLevel level) {
        return FakePlayerFactory.getMinecraft(level);
    }

    @Override
    public boolean canSend(ServerPlayer player, CustomPacketPayload.Type<?> type) {
        // a fake player's connection has no channel, and Forge 47 throws on asking it
        return player.connection != null && player.connection.connection.channel() != null && channel.isRemotePresent(player.connection.connection);
    }

    @Override
    public void send(ServerPlayer player, CustomPacketPayload payload) {
        channel.send(PacketDistributor.PLAYER.with(() -> player), payload);
    }
}
