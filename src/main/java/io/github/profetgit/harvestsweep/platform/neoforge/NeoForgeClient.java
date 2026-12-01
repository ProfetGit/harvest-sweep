package io.github.profetgit.harvestsweep.platform.neoforge;

//? neoforge {
/*import io.github.profetgit.harvestsweep.HarvestSweep;
import io.github.profetgit.harvestsweep.client.HarvestSweepClient;
import io.github.profetgit.harvestsweep.net.ConfigPayload;
import io.github.profetgit.harvestsweep.net.Hello;
import io.github.profetgit.harvestsweep.net.SweepPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import net.neoforged.neoforge.client.network.event.RegisterClientPayloadHandlersEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

// NeoForge client events into HarvestSweepClient
@Mod(value = HarvestSweep.ID, dist = Dist.CLIENT)
public final class NeoForgeClient {
    public NeoForgeClient(IEventBus modBus) {
        HarvestSweepClient.init();
        modBus.addListener((RegisterClientPayloadHandlersEvent e) -> {
            e.register(SweepPayload.TYPE, (msg, ctx) -> HarvestSweepClient.received(msg));
            e.register(ConfigPayload.TYPE, (msg, ctx) -> HarvestSweepClient.received(msg));
        });
        IEventBus bus = NeoForge.EVENT_BUS;
        bus.addListener((ClientPlayerNetworkEvent.LoggingIn e) -> {
            HarvestSweepClient.join();
            ClientPacketListener c = Minecraft.getInstance().getConnection();
            if (c != null && c.hasChannel(Hello.TYPE)) ClientPacketDistributor.sendToServer(new Hello(Hello.VERSION));
        });
        bus.addListener((ClientPlayerNetworkEvent.LoggingOut e) -> HarvestSweepClient.disconnect());
        // the prediction only watches the click; it never claims it
        bus.addListener((PlayerInteractEvent.RightClickBlock e) -> {
            if (e.getLevel().isClientSide()) HarvestSweepClient.useBlock(e.getEntity(), e.getLevel(), e.getHand(), e.getHitVec());
        });
        bus.addListener((ClientTickEvent.Post e) -> HarvestSweepClient.tick(Minecraft.getInstance()));
    }
}
*///?}
