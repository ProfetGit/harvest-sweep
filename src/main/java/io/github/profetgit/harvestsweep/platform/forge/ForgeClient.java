package io.github.profetgit.harvestsweep.platform.forge;

//? forge {
/*import io.github.profetgit.harvestsweep.client.HarvestSweepClient;
import io.github.profetgit.harvestsweep.net.Hello;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.PacketProcessor;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketType;
import net.minecraft.network.protocol.common.CommonPacketTypes;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.network.CustomPayloadEvent;
import net.minecraftforge.network.PacketDistributor;

// Forge client events into HarvestSweepClient; ForgeEntry calls it on the client only
final class ForgeClient {
    private ForgeClient() {
    }

    static void register() {
        HarvestSweepClient.init();
        ClientPlayerNetworkEvent.LoggingIn.BUS.addListener(e -> {
            HarvestSweepClient.join();
            ClientPacketListener c = Minecraft.getInstance().getConnection();
            // the channel covers every payload
            if (c != null && ForgeEntry.channel.isRemotePresent(c.getConnection())) ForgeEntry.channel.send(new Hello(Hello.VERSION), PacketDistributor.SERVER.noArg());
        });
        ClientPlayerNetworkEvent.LoggingOut.BUS.addListener(e -> HarvestSweepClient.disconnect());
        // the prediction only watches the click; it never claims it
        PlayerInteractEvent.RightClickBlock.BUS.addListener(e -> {
            if (e.getLevel().isClientSide()) HarvestSweepClient.useBlock(e.getEntity(), e.getLevel(), e.getHand(), e.getHitVec());
            return false;
        });
        TickEvent.ClientTickEvent.Post.BUS.addListener(e -> HarvestSweepClient.tick(Minecraft.getInstance()));
    }

    // Forge hands a payload over on the network thread, and its main-thread queue runs after the frame's packets: a sweep
    // has to be queued among the packets, or the block updates that follow it are applied before it is known
    static void inPacketOrder(CustomPayloadEvent.Context ctx, Runnable run) {
        ctx.setPacketHandled(true);
        PacketProcessor packets = Minecraft.getInstance().packetProcessor();
        if (packets.isSameThread()) {
            run.run();
        } else if (ctx.getConnection().getPacketListener() instanceof ClientGamePacketListener listener) {
            packets.scheduleIfPossible(listener, new Packet<ClientGamePacketListener>() {
                @Override
                @SuppressWarnings({"unchecked", "rawtypes"})
                public PacketType<? extends Packet<ClientGamePacketListener>> type() {
                    return (PacketType) CommonPacketTypes.CLIENTBOUND_CUSTOM_PAYLOAD;
                }

                @Override
                public void handle(ClientGamePacketListener l) {
                    run.run();
                }
            });
        }
    }
}
*///?}
