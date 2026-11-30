package io.github.profetgit.harvestsweep.sweep;

import io.github.profetgit.harvestsweep.Config;
import io.github.profetgit.harvestsweep.HarvestSweep;
import io.github.profetgit.harvestsweep.harvest.CropKind;
import io.github.profetgit.harvestsweep.harvest.Harvester;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffectUtil;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.CaveVines;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.Vec3;

/**
 * Sweep start check, cooldowns and the wave scheduler. Waves are a list per level, ticked from END_LEVEL_TICK
 * (guarded by {@code runsNormally()} so /tick freeze pauses them). Nothing here holds a player or a level in a static
 * field: waves keep UUIDs and are dropped on logout and at server stop.
 */
public final class Sweeps {
    private static final int GUARD_TICKS = 2;
    private static final int OWNER_TICKS = 40;
    private static final int MESSAGE_GAP = 100;

    private static final class Cell {
        final BlockPos pos;
        final Block block;
        final int tick;

        Cell(BlockPos pos, Block block, int tick) {
            this.pos = pos;
            this.block = block;
            this.tick = tick;
        }
    }

    private static final class Wave {
        final UUID player;
        final long start;
        final ItemStack tool;
        final List<Cell> cells;
        final int contact;
        final BlockPos centre;
        int next, harvested, denied, noSeed, broken;
        boolean sounded, full;

        Wave(UUID player, long start, ItemStack tool, List<Cell> cells, int contact, BlockPos centre) {
            this.player = player;
            this.start = start;
            this.tool = tool;
            this.cells = cells;
            this.contact = contact;
            this.centre = centre;
        }
    }

    private static final class LevelState {
        final List<Wave> waves = new ArrayList<>();
        final Set<Long> claimed = new HashSet<>();
        final Map<UUID, Long> releases = new HashMap<>();
    }

    private static final Map<ResourceKey<Level>, LevelState> LEVELS = new HashMap<>();
    private static final Map<UUID, Long> COOLDOWN = new HashMap<>();
    private static final Map<UUID, Long> GUARD = new HashMap<>();
    private static final Map<UUID, Long> MESSAGE = new HashMap<>();

    /** Cost of the wave work, for the perf scene: nanoseconds spent in the last tick that had any, and the max. */
    public static long lastWaveNanos, maxWaveNanos, totalWaveNanos, waveTicks;
    /** Counters for tests. */
    public static int harvestedTotal, sweepsStarted;
    /** Counters for tests: actionbar messages sent (and the last key), sweep thumps, crop-break sounds, sculk game events. */
    public static int messagesSent, sweepSounds, breakSounds, gameEvents;
    public static String lastMessageKey;
    public static Component lastMessage;

    private Sweeps() {
    }

    public static void register() {
        ServerTickEvents.END_LEVEL_TICK.register(Sweeps::tick);
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> reset());
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            UUID id = handler.getPlayer().getUUID();
            COOLDOWN.remove(id);
            GUARD.remove(id);
            MESSAGE.remove(id);
        });
    }

    public static void reset() {
        LEVELS.clear();
        COOLDOWN.clear();
        GUARD.clear();
        MESSAGE.clear();
        lastWaveNanos = maxWaveNanos = totalWaveNanos = waveTicks = 0;
    }

    public static int pendingWaves(ServerLevel level) {
        LevelState st = LEVELS.get(level.dimension());
        return st == null ? 0 : st.waves.size();
    }

    /** Test helper: forgets the 5 s actionbar gap. */
    public static void clearMessages(ServerPlayer p) {
        MESSAGE.remove(p.getUUID());
    }

    public static void clearCooldown(ServerPlayer p) {
        COOLDOWN.remove(p.getUUID());
        GUARD.remove(p.getUUID());
    }

    /** The click was ours: for the next ticks the same connection's offhand follow-up packets are refused. */
    public static void claim(ServerPlayer p, long now) {
        GUARD.put(p.getUUID(), now + GUARD_TICKS);
    }

    public static boolean guarded(ServerPlayer p, long now) {
        Long until = GUARD.get(p.getUUID());
        return until != null && now <= until;
    }

    private static void message(ServerPlayer p, long now, String key, String fallback, Object... args) {
        Long last = MESSAGE.get(p.getUUID());
        if (last != null && now - last < MESSAGE_GAP) return;
        MESSAGE.put(p.getUUID(), now);
        messagesSent++;
        lastMessageKey = key;
        lastMessage = Component.translatableWithFallback(key, fallback, args);
        p.sendOverlayMessage(lastMessage);
    }

    private static void reasonMessage(ServerPlayer p, long now, int denied, int noSeed) {
        if (denied > 0) {
            message(p, now, "harvestsweep.message.protected", denied == 1 ? "1 crop is protected" : "%s crops are protected", denied);
        } else if (noSeed > 0) {
            message(p, now, "harvestsweep.message.no_seed", "No seeds to replant");
        } else {
            message(p, now, "harvestsweep.message.nothing_ripe", "Nothing ripe in reach");
        }
    }

    /** Swing length in ticks of the hoe for this player (Haste and Mining Fatigue as vanilla). */
    public static int swingTicks(ServerPlayer p, ItemStack hoe) {
        int d = hoe.getInteractAnimation().duration();
        if (MobEffectUtil.hasDigSpeed(p)) return Math.max(1, d - (1 + MobEffectUtil.getDigSpeedAmplification(p)));
        if (p.hasEffect(MobEffects.MINING_FATIGUE)) return d + (1 + p.getEffect(MobEffects.MINING_FATIGUE).getAmplifier()) * 2;
        return d;
    }

    /** Single harvest: the clicked crop, now. */
    public static InteractionResult single(ServerPlayer p, ServerLevel level, BlockPos pos) {
        long now = level.getGameTime();
        claim(p, now);
        if (Harvester.check(level, p, pos) == Harvester.Outcome.OK) io.github.profetgit.harvestsweep.net.SweepPayload.sendSingle(level, p, pos);
        Harvester.Result r = Harvester.harvest(level, p, pos, ItemStack.EMPTY);
        if (r.outcome() != Harvester.Outcome.OK) {
            reasonMessage(p, now, r.outcome() == Harvester.Outcome.PROTECTED ? 1 : 0, r.outcome() == Harvester.Outcome.NO_SEED ? 1 : 0);
            return InteractionResult.CONSUME;
        }
        deliver(level, p, pos, r, true);
        level.playSound(null, pos, r.old().getSoundType().getBreakSound(), SoundSource.BLOCKS, 0.8F, 0.9F + level.getRandom().nextFloat() * 0.2F);
        breakSounds++;
        level.gameEvent(p, GameEvent.BLOCK_DESTROY, Vec3.atCenterOf(pos));
        gameEvents++;
        harvestedTotal++;
        return InteractionResult.SUCCESS_SERVER;
    }

    private static boolean deliver(ServerLevel level, ServerPlayer p, BlockPos pos, Harvester.Result r, boolean playerHere) {
        boolean valid = playerHere && p.isAlive() && !p.isRemoved() && p.level() == level && p.isWithinBlockInteractionRange(pos, 4.0);
        boolean full = Harvester.deliver(level, p, pos, r.items(), valid);
        if (full) message(p, level.getGameTime(), "harvestsweep.message.inventory_full", "Inventory full");
        return full;
    }

    /** Hoe sweep started by a right-click on the ripe crop at {@code clicked}. */
    public static InteractionResult sweep(ServerPlayer p, ServerLevel level, InteractionHand hoeHand, BlockPos clicked) {
        long now = level.getGameTime();
        claim(p, now);
        Long cd = COOLDOWN.get(p.getUUID());
        if (cd != null && now < cd) return InteractionResult.CONSUME;
        Config cfg = Config.get();
        ItemStack hoe = p.getItemInHand(hoeHand);
        int tier = Tiers.of(hoe);
        int dir = Arc.snap(p.getXRot() > 89F ? p.yBodyRot : p.getYRot());
        boolean feet = "feet".equals(cfg.arcOrigin);
        int ox = feet ? p.blockPosition().getX() : clicked.getX();
        int oz = feet ? p.blockPosition().getZ() : clicked.getZ();
        boolean bladeFromRight = (hoeHand == InteractionHand.MAIN_HAND) == (p.getMainArm() == net.minecraft.world.entity.HumanoidArm.RIGHT);
        List<Arc.Cell> band = Arc.cells(dir, cfg.width[tier - 1], cfg.depth[tier - 1], ox, oz, feet ? 1 : 0, bladeFromRight);
        int yRange = yRange(level.getBlockState(clicked), cfg.yRange);
        LevelState st = LEVELS.computeIfAbsent(level.dimension(), k -> new LevelState());

        List<Arc.Cell> kept = new ArrayList<>();
        List<BlockPos> positions = new ArrayList<>();
        int denied = 0, noSeed = 0;
        for (Arc.Cell c : band) {
            int y = Arc.pickY(clicked.getY(), yRange, yy -> {
                BlockPos bp = new BlockPos(c.x(), yy, c.z());
                if (st.claimed.contains(bp.asLong()) || !level.hasChunkAt(bp)) return false;
                BlockState bs = level.getBlockState(bp);
                return CropKind.enabled(bs, cfg.sugarCane, cfg.cactus, cfg.bamboo, cfg.berries) && CropKind.ripe(level, bp, bs);
            });
            if (y == Integer.MIN_VALUE) continue;
            BlockPos pos = new BlockPos(c.x(), y, c.z());
            if (!p.isWithinBlockInteractionRange(pos, 1.0)) continue;
            Harvester.Outcome o = Harvester.check(level, p, pos);
            if (o == Harvester.Outcome.PROTECTED) denied++;
            else if (o == Harvester.Outcome.NO_SEED) noSeed++;
            if (o != Harvester.Outcome.OK) continue;
            kept.add(c);
            positions.add(pos);
        }
        if (kept.isEmpty()) {
            reasonMessage(p, now, denied, noSeed);
            return InteractionResult.CONSUME;
        }

        int swing = swingTicks(p, hoe);
        int[] col = Arc.columnIndex(kept);
        int columns = col[col.length - 1] + 1;
        List<Cell> cells = new ArrayList<>();
        for (int i = 0; i < kept.size(); i++) {
            BlockPos pos = positions.get(i);
            cells.add(new Cell(pos, level.getBlockState(pos).getBlock(), Arc.columnTick(swing, cfg.strikeStart, cfg.strikeEnd, col[i], columns)));
            st.claimed.add(pos.asLong());
        }
        ItemStack snapshot = hoe.copy();
        if (!p.hasInfiniteMaterials() && cfg.durabilityPerSweep > 0) {
            hoe.hurtAndBreak(cfg.durabilityPerSweep, p, hoeHand);
        }
        COOLDOWN.put(p.getUUID(), now + cfg.cooldownTicks);
        st.waves.add(new Wave(p.getUUID(), now, snapshot, cells, Arc.contactTick(swing, cfg.strikeStart), clicked));
        sweepsStarted++;
        io.github.profetgit.harvestsweep.net.SweepPayload.send(level, p, hoeHand, clicked, dir, bladeFromRight, now, swing,
            Arc.contactTick(swing, cfg.strikeStart), positions, cells.stream().mapToInt(c -> c.tick).toArray());
        grantAdvancement(p);
        return InteractionResult.SUCCESS_SERVER;
    }

    /** Cave vines hang at uneven heights: a sweep started on one looks further up and down. */
    public static int yRange(BlockState clicked, int configured) {
        return clicked.getBlock() instanceof CaveVines ? Math.max(configured, 3) : configured;
    }

    private static void grantAdvancement(ServerPlayer p) {
        var holder = p.level().getServer().getAdvancements().get(HarvestSweep.id("clean_sweep"));
        if (holder != null) p.getAdvancements().award(holder, "sweep");
    }

    /** Test helper: runs every pending wave of {@code level} to its end now. */
    public static void finishAll(ServerLevel level) {
        LevelState st = LEVELS.get(level.dimension());
        if (st == null) return;
        for (Wave w : new ArrayList<>(st.waves)) {
            run(level, st, w, w.start + 1000);
            for (Cell c : w.cells) st.claimed.remove(c.pos.asLong());
        }
        st.waves.clear();
    }

    /** Ground items that did not fit stay owned for a moment, then anyone may take them. */
    public static void releaseLater(ServerLevel level, ItemEntity e) {
        LEVELS.computeIfAbsent(level.dimension(), k -> new LevelState()).releases.put(e.getUUID(), level.getGameTime() + OWNER_TICKS);
    }

    private static void tick(ServerLevel level) {
        LevelState st = LEVELS.get(level.dimension());
        if (st == null || !level.tickRateManager().runsNormally()) return;
        long now = level.getGameTime();
        if (!st.releases.isEmpty()) {
            Iterator<Map.Entry<UUID, Long>> it = st.releases.entrySet().iterator();
            while (it.hasNext()) {
                var en = it.next();
                if (now < en.getValue()) continue;
                if (level.getEntity(en.getKey()) instanceof ItemEntity item) item.setTarget(null);
                it.remove();
            }
        }
        if (st.waves.isEmpty()) return;
        long t0 = System.nanoTime();
        Iterator<Wave> it = st.waves.iterator();
        while (it.hasNext()) {
            Wave w = it.next();
            if (run(level, st, w, now)) {
                for (Cell c : w.cells) st.claimed.remove(c.pos.asLong());
                it.remove();
            }
        }
        lastWaveNanos = System.nanoTime() - t0;
        maxWaveNanos = Math.max(maxWaveNanos, lastWaveNanos);
        totalWaveNanos += lastWaveNanos;
        waveTicks++;
    }

    /** Runs the due cells of a wave; true when it is finished. */
    private static boolean run(ServerLevel level, LevelState st, Wave w, long now) {
        ServerPlayer p = level.getServer().getPlayerList().getPlayer(w.player);
        if (p == null) return true;
        boolean here = p.isAlive() && !p.isRemoved() && p.level() == level;
        long elapsed = now - w.start;
        if (!w.sounded && (elapsed >= w.contact || !here)) {
            w.sounded = true;
            if (here) {
                level.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 1.0F, 0.9F + level.getRandom().nextFloat() * 0.2F);
                sweepSounds++;
            }
            level.gameEvent(p, GameEvent.BLOCK_DESTROY, Vec3.atCenterOf(w.centre));
            gameEvents++;
        }
        while (w.next < w.cells.size() && (w.cells.get(w.next).tick <= elapsed || !here)) {
            Cell c = w.cells.get(w.next++);
            if (!level.hasChunkAt(c.pos)) continue;
            BlockState cur = level.getBlockState(c.pos);
            if (cur.getBlock() != c.block) continue;
            Harvester.Result r = Harvester.harvest(level, p, c.pos, w.tool);
            switch (r.outcome()) {
                case OK -> {
                    w.harvested++;
                    harvestedTotal++;
                    if (deliver(level, p, c.pos, r, here)) w.full = true;
                    // a picked berry bush plays its own sound and is not broken
                    if (!CropKind.isBush(r.old()) && w.broken++ % 3 == 0) {
                        level.playSound(null, c.pos, r.old().getSoundType().getBreakSound(), SoundSource.BLOCKS, 0.7F, 0.85F + 0.05F * w.broken);
                        breakSounds++;
                    }
                }
                case PROTECTED -> w.denied++;
                case NO_SEED -> w.noSeed++;
                default -> {
                }
            }
        }
        if (w.next < w.cells.size()) return false;
        if (here && (w.denied > 0 || w.noSeed > 0)) reasonMessage(p, now, w.denied, w.noSeed);
        return true;
    }
}
