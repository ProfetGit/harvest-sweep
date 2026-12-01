package io.github.profetgit.harvestsweep.platform.neoforge;

//? neoforge {
/*import io.github.profetgit.harvestsweep.HarvestSweep;
import io.github.profetgit.harvestsweep.net.ConfigPayload;
import io.github.profetgit.harvestsweep.net.Hello;
import io.github.profetgit.harvestsweep.net.SweepPayload;
import io.github.profetgit.harvestsweep.platform.Platform;
import io.github.profetgit.harvestsweep.selftest.TestMods;
import io.github.profetgit.harvestsweep.server.ServerHooks;
import java.nio.file.Path;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.TriState;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.block.BreakBlockEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;
import net.neoforged.neoforge.registries.RegisterEvent;

// NeoForge: its events into the common hooks; payloads optional, so vanilla clients and servers still connect
@Mod(HarvestSweep.ID)
public final class NeoForgeEntry implements Platform {
    public NeoForgeEntry(IEventBus modBus) {
        Platform.set(this);
        HarvestSweep.init();
        modBus.addListener(NeoForgeEntry::payloads);
        if (TestMods.wanted()) {
            modBus.addListener((RegisterEvent e) -> {
                if (e.getRegistryKey().equals(Registries.BLOCK)) TestMods.register();
            });
        }
        IEventBus bus = NeoForge.EVENT_BUS;
        // low priority: other mods' handlers, which may claim the click, run first
        bus.addListener(EventPriority.LOW, (PlayerInteractEvent.RightClickBlock e) -> {
            if (e.getUseBlock() == TriState.FALSE) return;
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
        bus.addListener((LevelTickEvent.Post e) -> {
            if (e.getLevel() instanceof ServerLevel level) ServerHooks.levelTickEnd(level);
        });
        bus.addListener((ServerStoppingEvent e) -> ServerHooks.serverStopping());
        bus.addListener((PlayerEvent.PlayerLoggedInEvent e) -> {
            if (e.getEntity() instanceof ServerPlayer p) ServerHooks.join(p);
        });
        bus.addListener((PlayerEvent.PlayerLoggedOutEvent e) -> {
            if (e.getEntity() instanceof ServerPlayer p) ServerHooks.leave(p);
        });
        bus.addListener((RegisterCommandsEvent e) -> ServerHooks.commands(e.getDispatcher()));
    }

    // handlers run on the main thread, queued among the vanilla packets; the clientbound ones are in NeoForgeClient
    private static void payloads(RegisterPayloadHandlersEvent e) {
        PayloadRegistrar r = e.registrar("1").optional();
        r.playToServer(Hello.TYPE, Hello.CODEC, (msg, ctx) -> {
            if (ctx.player() instanceof ServerPlayer p) ServerHooks.hello(p, msg.version());
        });
        r.playToClient(SweepPayload.TYPE, SweepPayload.CODEC);
        r.playToClient(ConfigPayload.TYPE, ConfigPayload.CODEC);
    }

    @Override
    public String loader() {
        return "neoforge";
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
        return FMLEnvironment.getDist() == Dist.CLIENT;
    }

    @Override
    public boolean beforeBreak(ServerLevel level, ServerPlayer player, BlockPos pos, BlockState state) {
        return !NeoForge.EVENT_BUS.post(new BreakBlockEvent(level, pos, state, player)).isCanceled();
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
        return !(player instanceof FakePlayer) && player.connection != null && player.connection.hasChannel(type);
    }

    @Override
    public void send(ServerPlayer player, CustomPacketPayload payload) {
        PacketDistributor.sendToPlayer(player, payload);
    }
}
*///?}
