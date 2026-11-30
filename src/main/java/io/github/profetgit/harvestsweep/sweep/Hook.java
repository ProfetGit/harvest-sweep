package io.github.profetgit.harvestsweep.sweep;

import io.github.profetgit.harvestsweep.Config;
import io.github.profetgit.harvestsweep.HarvestSweep;
import io.github.profetgit.harvestsweep.harvest.CropKind;
import net.fabricmc.fabric.api.entity.FakePlayer;
import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

/**
 * The right-click hook (PRD 5.1). Acts in the main-hand pass only and returns PASS for everything that is not ours, so
 * vanilla and other mods keep their behaviour. A vanilla client predicts PASS and then also sends offhand packets: for
 * two ticks after a harvest those are refused.
 */
public final class Hook {
    public static final Identifier LATE = HarvestSweep.id("late");

    private Hook() {
    }

    public static void register() {
        UseBlockCallback.EVENT.addPhaseOrdering(Event.DEFAULT_PHASE, LATE);
        UseBlockCallback.EVENT.register(LATE, Hook::onUseBlock);
        UseItemCallback.EVENT.register(Hook::onUseItem);
    }

    private static InteractionResult onUseItem(Player player, Level world, InteractionHand hand) {
        if (hand == InteractionHand.OFF_HAND && player instanceof ServerPlayer sp && world instanceof ServerLevel level && Sweeps.guarded(sp, level.getGameTime())) {
            resend(sp);
            return InteractionResult.FAIL;
        }
        return InteractionResult.PASS;
    }

    private static void resend(ServerPlayer sp) {
        sp.inventoryMenu.sendAllDataToRemote();
        sp.containerMenu.sendAllDataToRemote();
    }

    static InteractionResult onUseBlock(Player player, Level world, InteractionHand hand, BlockHitResult hit) {
        if (!(player instanceof ServerPlayer sp) || !(world instanceof ServerLevel level)) return InteractionResult.PASS;
        long now = level.getGameTime();
        if (hand == InteractionHand.OFF_HAND) {
            if (Sweeps.guarded(sp, now)) {
                resend(sp);
                return InteractionResult.FAIL;
            }
            return InteractionResult.PASS;
        }
        return decide(sp, level, hit.getBlockPos());
    }

    /** The hand table. PASS = vanilla. */
    public static InteractionResult decide(ServerPlayer sp, ServerLevel level, BlockPos pos) {
        if (sp.isSpectator() || sp.isShiftKeyDown()) return InteractionResult.PASS;
        BlockState st = level.getBlockState(pos);
        Config cfg = Config.get();
        if (!CropKind.supported(st) || !CropKind.enabled(st, cfg.sugarCane, cfg.cactus, cfg.bamboo, cfg.berries)) return InteractionResult.PASS;
        if (!st.getBlock().requiredFeatures().isSubsetOf(level.enabledFeatures())) return InteractionResult.PASS;
        pos = CropKind.anchor(level, pos);
        st = level.getBlockState(pos);
        if (!CropKind.ripe(level, pos, st)) return InteractionResult.PASS;
        ItemStack main = sp.getMainHandItem(), off = sp.getOffhandItem();
        InteractionHand hoeHand = null;
        if (Tiers.isHoe(main)) hoeHand = InteractionHand.MAIN_HAND;
        else if (main.isEmpty() && Tiers.isHoe(off)) hoeHand = InteractionHand.OFF_HAND;
        else if (!main.isEmpty()) return InteractionResult.PASS;
        boolean fake = sp instanceof FakePlayer;
        if (fake && !cfg.fakePlayers) return InteractionResult.PASS;
        if (hoeHand != null && !fake) return cfg.sweep ? Sweeps.sweep(sp, level, hoeHand, pos) : InteractionResult.PASS;
        // an empty hand on a crop with its own picking: its mod does it
        if (CropKind.hasOwnHarvest(st)) return InteractionResult.PASS;
        return cfg.single ? Sweeps.single(sp, level, pos) : InteractionResult.PASS;
    }
}
