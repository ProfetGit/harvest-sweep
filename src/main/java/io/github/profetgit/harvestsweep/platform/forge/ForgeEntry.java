package io.github.profetgit.harvestsweep.platform.forge;

//? forge {
/*import io.github.profetgit.harvestsweep.HarvestSweep;
import io.github.profetgit.harvestsweep.client.HarvestSweepClient;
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
import net.minecraft.world.InteractionResult;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.common.util.Result;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.eventbus.api.listener.Priority;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.fml.loading.FMLEnvironment;
import net.minecraftforge.fml.loading.FMLPaths;
import net.minecraftforge.network.ChannelBuilder;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.SimpleChannel;
import net.minecraftforge.registries.RegisterEvent;

// Forge: its events into the common hooks; the channel is optional, so vanilla clients and servers still connect
@Mod(HarvestSweep.ID)
public final class ForgeEntry implements Platform {
    static SimpleChannel channel;

    public ForgeEntry(FMLJavaModLoadingContext context) {
        Platform.set(this);
        HarvestSweep.init();
        channel = ChannelBuilder.named(HarvestSweep.id("main")).networkProtocolVersion(1).optional().simpleChannel();
        channel.play().serverbound().addMain(Hello.class, Hello.CODEC, (msg, ctx) -> {
            if (ctx.getSender() != null) ServerHooks.hello(ctx.getSender(), msg.version());
        });
        channel.play().clientbound()
            .add(SweepPayload.class, SweepPayload.CODEC, (msg, ctx) -> ForgeClient.inPacketOrder(ctx, () -> HarvestSweepClient.received(msg)))
            .add(ConfigPayload.class, ConfigPayload.CODEC, (msg, ctx) -> ForgeClient.inPacketOrder(ctx, () -> HarvestSweepClient.received(msg)));
        // Forge's registries are locked outside their own events and take entries through the event's helper
        if (TestMods.wanted()) {
            RegisterEvent.getBus(context.getModBusGroup()).addListener(e -> {
                e.register(Registries.BLOCK, h -> TestMods.registerBlocks((key, block) -> h.register(key.identifier(), block)));
                e.register(Registries.ITEM, h -> TestMods.registerItems((key, item) -> h.register(key.identifier(), item)));
            });
        }
        // low priority: other mods' handlers, which may claim the click, run first; returning true cancels
        PlayerInteractEvent.RightClickBlock.BUS.addListener(Priority.LOW, e -> {
            if (e.getUseBlock().isDenied()) return false;
            InteractionResult r = ServerHooks.useBlock(e.getEntity(), e.getLevel(), e.getHand(), e.getHitVec());
            if (r == InteractionResult.PASS) return false;
            e.setCancellationResult(r);
            return true;
        });
        PlayerInteractEvent.RightClickItem.BUS.addListener(e -> {
            InteractionResult r = ServerHooks.useItem(e.getEntity(), e.getLevel(), e.getHand());
            if (r == InteractionResult.PASS) return false;
            e.setCancellationResult(r);
            return true;
        });
        TickEvent.LevelTickEvent.Post.BUS.addListener(e -> {
            if (e.level() instanceof ServerLevel level) ServerHooks.levelTickEnd(level);
        });
        ServerStoppingEvent.BUS.addListener(e -> ServerHooks.serverStopping());
        PlayerEvent.PlayerLoggedInEvent.BUS.addListener(e -> {
            if (e.getEntity() instanceof ServerPlayer p) ServerHooks.join(p);
        });
        PlayerEvent.PlayerLoggedOutEvent.BUS.addListener(e -> {
            if (e.getEntity() instanceof ServerPlayer p) ServerHooks.leave(p);
        });
        RegisterCommandsEvent.BUS.addListener(e -> ServerHooks.commands(e.getDispatcher()));
        if (FMLEnvironment.dist.isClient()) ForgeClient.register();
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
        return ModList.isLoaded(modId);
    }

    @Override
    public List<ModInfo> mods() {
        return ModList.getMods().stream().map(m -> new ModInfo(m.getModId(), m.getDisplayName())).toList();
    }

    @Override
    public boolean isClient() {
        return FMLEnvironment.dist == Dist.CLIENT;
    }

    // Forge's own hook only reads the result; a listener may also cancel
    @Override
    public boolean beforeBreak(ServerLevel level, ServerPlayer player, BlockPos pos, BlockState state) {
        BlockEvent.BreakEvent e = new BlockEvent.BreakEvent(level, pos, state, player, Result.DEFAULT);
        return !(BlockEvent.BreakEvent.BUS.post(e) | e.getResult().isDenied());
    }

    // Forge 26.x has no FakePlayer class
    @Override
    public boolean isFakePlayer(ServerPlayer player) {
        return false;
    }

    @Override
    public boolean canSend(ServerPlayer player, CustomPacketPayload.Type<?> type) {
        // another mod's fake player may have a connection with no channel behind it
        return player.connection != null && player.connection.getConnection().channel() != null && channel.isRemotePresent(player.connection.getConnection());
    }

    @Override
    public void send(ServerPlayer player, CustomPacketPayload payload) {
        channel.send(payload, PacketDistributor.PLAYER.with(player));
    }
}
*///?}
