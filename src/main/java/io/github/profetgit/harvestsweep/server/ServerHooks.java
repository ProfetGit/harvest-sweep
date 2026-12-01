package io.github.profetgit.harvestsweep.server;

import com.mojang.brigadier.CommandDispatcher;
import io.github.profetgit.harvestsweep.command.HarvestCommand;
import io.github.profetgit.harvestsweep.net.ConfigPayload;
import io.github.profetgit.harvestsweep.net.Hello;
import io.github.profetgit.harvestsweep.spike.DisplayStalks;
import io.github.profetgit.harvestsweep.sweep.Hook;
import io.github.profetgit.harvestsweep.sweep.Sweeps;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;

/** What the loader's server events call. */
public final class ServerHooks {
    private ServerHooks() {
    }

    public static void levelTickEnd(ServerLevel level) {
        Sweeps.tick(level);
        // after the waves: it works on the crops they broke this tick
        DisplayStalks.tick(level);
    }

    public static void serverStopping() {
        Sweeps.reset();
    }

    public static void join(ServerPlayer player) {
        ConfigPayload.sendTo(player);
    }

    public static void leave(ServerPlayer player) {
        Hello.forget(player.getUUID());
        Sweeps.forget(player.getUUID());
    }

    public static void hello(ServerPlayer player, int version) {
        Hello.received(player.getUUID(), version);
    }

    /** Must run after other mods' handlers. Anything but PASS ends the click with that result. */
    public static InteractionResult useBlock(Player player, Level level, InteractionHand hand, BlockHitResult hit) {
        return Hook.onUseBlock(player, level, hand, hit);
    }

    public static InteractionResult useItem(Player player, Level level, InteractionHand hand) {
        return Hook.onUseItem(player, level, hand);
    }

    public static void commands(CommandDispatcher<CommandSourceStack> dispatcher) {
        HarvestCommand.register(dispatcher);
    }
}
