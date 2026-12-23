package io.github.profetgit.harvestsweep.harvest;

import io.github.profetgit.harvestsweep.platform.Platform;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/** Breaks one ripe crop the way a player would (protection checks, drops, replant) without vanilla's 64 particles. */
public final class Harvester {
    private Harvester() {
    }

    public enum Outcome { OK, NOT_RIPE, PROTECTED, NO_SEED, CANT_REPLANT }

    /** {@code items}: what the player gets (drops minus the replanted seed); {@code old}: the state before. */
    public record Result(Outcome outcome, List<ItemStack> items, BlockState old) {
        static Result of(Outcome o, BlockState old) {
            return new Result(o, List.of(), old);
        }
    }

    /** Spawn protection, interaction rules, world border, adventure can_break: the checks of a normal block break. */
    public static boolean allowed(ServerLevel level, ServerPlayer player, BlockPos pos) {
        if (level.getServer().isUnderSpawnProtection(level, pos, player)) return false;
        if (!level.mayInteract(player, pos)) return false;
        return !player.blockActionRestricted(level, pos, player.gameMode());
    }

    /** True when a harvest could start here: ripe, enabled, allowed, and a seed is possible. */
    public static Outcome check(ServerLevel level, ServerPlayer player, BlockPos pos) {
        BlockState s = level.getBlockState(pos);
        if (!CropKind.ripe(level, pos, s)) return Outcome.NOT_RIPE;
        if (!s.getBlock().requiredFeatures().isSubsetOf(level.enabledFeatures())) return Outcome.NOT_RIPE;
        if (!allowed(level, player, pos)) return Outcome.PROTECTED;
        if (!CropKind.isTall(s) && !CropKind.column(level, pos).stream().allMatch(at -> allowed(level, player, at))) return Outcome.PROTECTED;
        if (CropKind.replants(s) && !seedPossible(level, player, s, pos)) return Outcome.NO_SEED;
        return Outcome.OK;
    }

    private static boolean seedPossible(ServerLevel level, ServerPlayer player, BlockState s, BlockPos pos) {
        if (player.hasInfiniteMaterials()) return true;
        // with drops on, the harvest itself finds out: a crop whose drops hold no seed is left standing
        if (dropsEnabled(level) || CropKind.hasOwnHarvest(s)) return true;
        return io.github.profetgit.harvestsweep.Config.get().replantFromInventory
            && inventorySeed(player, s, s.getCloneItemStack(level, pos, false).getItem()) >= 0;
    }

    public static boolean dropsEnabled(ServerLevel level) {
        return level.getGameRules().get(GameRules.BLOCK_DROPS);
    }

    /** The crop's pick item, or any item that places the crop (modded crops don't always report one). */
    private static boolean isSeed(ItemStack st, BlockState crop, Item seed) {
        return !st.isEmpty() && (st.is(seed) || st.getItem() instanceof BlockItem item && item.getBlock() == crop.getBlock());
    }

    private static int inventorySeed(ServerPlayer player, BlockState crop, Item seed) {
        Inventory inv = player.getInventory();
        for (int i = 0; i < Inventory.INVENTORY_SIZE; i++) {
            if (isSeed(inv.getItem(i), crop, seed)) return i;
        }
        return -1;
    }

    /**
     * Breaks and replants the crop at {@code pos}. {@code tool} is the snapshot used for the loot roll (empty = bare
     * hand). Does not deliver the items; see {@link #deliver}.
     */
    public static Result harvest(ServerLevel level, ServerPlayer player, BlockPos pos, ItemStack tool) {
        BlockState old = level.getBlockState(pos);
        Outcome pre = check(level, player, pos);
        if (pre != Outcome.OK) {
            return Result.of(pre, old);
        }
        if (CropKind.isTall(old)) return cut(level, player, pos, old, tool);
        if (!Platform.get().beforeBreak(level, player, pos, old)) {
            return Result.of(Outcome.PROTECTED, old);
        }
        // a crop with its own right-click picking is picked its mod's way (it usually keeps the plant and drops the fruit)
        if (CropKind.hasOwnHarvest(old)) {
            Set<ItemEntity> before = new HashSet<>(itemsAround(level, pos));
            BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false);
            //? if >=1.20.5 {
            boolean used = old.useWithoutItem(level, player, hit).consumesAction()
                || old.is(CropKind.OWN_PICK) && old.useItemOn(player.getMainHandItem(), level, player, net.minecraft.world.InteractionHand.MAIN_HAND, hit).consumesAction();
            //?} else
            /*boolean used = old.use(level, player, net.minecraft.world.InteractionHand.MAIN_HAND, hit).consumesAction();*/
            if (used) {
                Platform.get().afterBreak(level, player, pos, old);
                // what the plant just dropped goes to the player like any other harvest
                List<ItemStack> picked = new ArrayList<>();
                for (ItemEntity e : itemsAround(level, pos)) {
                    if (before.contains(e)) continue;
                    picked.add(e.getItem().copy());
                    e.discard();
                }
                if (!player.hasInfiniteMaterials()) xp(level, pos);
                return new Result(Outcome.OK, picked, old);
            }
        }
        boolean creative = player.hasInfiniteMaterials();
        List<ItemStack> drops = new ArrayList<>();
        BlockState top = level.getBlockState(pos.above());
        boolean twoHigh = CropKind.isTopOf(old, top);
        if (!creative && dropsEnabled(level)) {
            drops.addAll(Block.getDrops(old, level, pos, null, player, tool));
            if (twoHigh) drops.addAll(Block.getDrops(top, level, pos.above(), null, player, tool));
        }
        BlockState next = CropKind.replant(old);
        boolean replant = CropKind.replants(old);
        if (replant) {
            Item seed = old.getCloneItemStack(level, pos, false).getItem();
            boolean took = creative;
            if (!took) {
                for (ItemStack d : drops) {
                    if (isSeed(d, old, seed)) {
                        d.shrink(1);
                        took = true;
                        break;
                    }
                }
            }
            int invSlot = -1;
            if (!took && io.github.profetgit.harvestsweep.Config.get().replantFromInventory) {
                invSlot = inventorySeed(player, old, seed);
                took = invSlot >= 0;
            }
            if (!took || !next.canSurvive(level, pos)) {
                return Result.of(took ? Outcome.CANT_REPLANT : Outcome.NO_SEED, old);
            }
            if (invSlot >= 0) player.getInventory().getItem(invSlot).shrink(1);
        }
        level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, old), pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5,
            5, 0.25, 0.25, 0.25, 0.05);
        if (twoHigh) {
            // the plant first, with no shape updates: either half changing while the other is grown removes it as a break
            level.setBlock(pos, next, Block.UPDATE_ALL | Block.UPDATE_KNOWN_SHAPE);
            level.setBlock(pos.above(), Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
            next.updateNeighbourShapes(level, pos, Block.UPDATE_ALL);
        } else {
            level.setBlock(pos, next, Block.UPDATE_ALL);
        }
        Platform.get().afterBreak(level, player, pos, old);
        player.awardStat(Stats.BLOCK_MINED.get(old.getBlock()));
        if (!creative) player.causeFoodExhaustion(0.005F);
        if (!creative && replant && dropsEnabled(level)) {
            // where a break gives its XP: other mods hook in here (Experienced Crops)
            //? if <26.4 {
            old.spawnAfterBreak(level, pos, tool, true);
            //?} else
            /*old.spawnAfterBreak(level, pos, tool, true, player);*/
            xp(level, pos);
        }
        drops.removeIf(ItemStack::isEmpty);
        return new Result(Outcome.OK, drops, old);
    }

    /** The mod's own XP. Replanted crops only: a melon or sugar cane could be placed and cut again for endless XP. */
    private static void xp(ServerLevel level, BlockPos pos) {
        var cfg = io.github.profetgit.harvestsweep.Config.get();
        if (cfg.cropXp && dropsEnabled(level) && level.getRandom().nextInt(100) < cfg.xpChance) ExperienceOrb.award(level, Vec3.atCenterOf(pos), cfg.xpAmount);
    }

    private static List<ItemEntity> itemsAround(ServerLevel level, BlockPos pos) {
        return level.getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(1.5));
    }

    /**
     * Cuts a tall plant at {@code pos}, top block first so nothing falls by itself, and leaves the bottom block. Each
     * block passes the same protection checks as a break; the cut stops at the first one that is refused.
     */
    private static Result cut(ServerLevel level, ServerPlayer player, BlockPos pos, BlockState old, ItemStack tool) {
        boolean creative = player.hasInfiniteMaterials();
        List<ItemStack> drops = new ArrayList<>();
        List<BlockPos> column = CropKind.column(level, pos);
        int taken = 0;
        for (int i = column.size() - 1; i >= 0; i--) {
            BlockPos at = column.get(i);
            BlockState s = level.getBlockState(at);
            if (!allowed(level, player, at) || !Platform.get().beforeBreak(level, player, at, s)) break;
            if (!creative && dropsEnabled(level)) drops.addAll(Block.getDrops(s, level, at, null, player, tool));
            level.setBlock(at, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
            Platform.get().afterBreak(level, player, at, s);
            player.awardStat(Stats.BLOCK_MINED.get(s.getBlock()));
            taken++;
        }
        if (taken == 0) return Result.of(Outcome.PROTECTED, old);
        level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, old), pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5,
            5, 0.25, 0.25, 0.25, 0.05);
        if (!creative) player.causeFoodExhaustion(0.005F);
        drops.removeIf(ItemStack::isEmpty);
        return new Result(Outcome.OK, drops, old);
    }

    /**
     * Merges {@code items} per item, spawns them at the crop owned by the player and runs the vanilla pickup path.
     * With {@code pickup} false (the player is gone) they are plain ground items. Returns true when something did not fit.
     */
    public static boolean deliver(ServerLevel level, ServerPlayer player, BlockPos pos, List<ItemStack> items, boolean pickup) {
        List<ItemStack> merged = new ArrayList<>();
        for (ItemStack in : items) {
            ItemStack rest = in.copy();
            for (ItemStack m : merged) {
                if (rest.isEmpty()) break;
                if (ItemStack.isSameItemSameComponents(m, rest) && m.getCount() < m.getMaxStackSize()) {
                    int move = Math.min(rest.getCount(), m.getMaxStackSize() - m.getCount());
                    m.grow(move);
                    rest.shrink(move);
                }
            }
            if (!rest.isEmpty()) merged.add(rest);
        }
        boolean full = false;
        for (ItemStack stack : merged) {
            ItemEntity e = new ItemEntity(level, pos.getX() + 0.5, pos.getY() + 0.2, pos.getZ() + 0.5, stack);
            e.setDeltaMovement(0, 0, 0);
            e.setSilent(true);
            if (pickup) {
                e.setNoPickUpDelay();
                e.setTarget(player.getUUID());
            }
            level.addFreshEntity(e);
            if (pickup) {
                e.playerTouch(player);
                if (!e.isRemoved()) {
                    full = true;
                    io.github.profetgit.harvestsweep.sweep.Sweeps.releaseLater(level, e);
                }
            }
        }
        return full;
    }
}
