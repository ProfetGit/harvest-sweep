package io.github.profetgit.harvestsweep.client.anim;

import com.mojang.blaze3d.vertex.PoseStack;
import io.github.profetgit.harvestsweep.client.ClientConfig;
import io.github.profetgit.harvestsweep.harvest.CropKind;
import io.github.profetgit.harvestsweep.net.SweepPayload;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.server.level.ParticleStatus;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;

/**
 * Falling stalks (PRD 5.5, approach A). A sweep payload registers the crop positions the server is about to break. When
 * the block update for one arrives, the client holds the seedling back: it applies air instead (so the terrain mesh
 * drops the crop) and draws a copy of the old crop in the entity pass, still for HOLD ticks (the chunk section is
 * re-meshed 1 to 3 frames later; drawing nothing in between left a see-through hole), then leaning away in the blade's
 * direction, dropping and shrinking. The seedling then grows in over GROW ticks as a copy and the real block is applied
 * at the end, the copy staying drawn over it for HANDOFF ticks. All motion runs on game ticks plus the partial tick.
 */
public final class Stalks {
    public static final String APPROACH = System.getProperty("harvestsweep.approach", "A");
    public static final float GROW = Curves.GROW, HANDOFF = Curves.HANDOFF, REVERT = 3f;
    static final float STUB = Curves.STUB, GROW_OVERLAP = Curves.GROW_OVERLAP;

    static final class Pending {
        final SweepPayload sweep;
        final SweepPayload.Cell cell;
        final long expires;
        /** Tall plants: which block of the cut column this is (0 = lowest) and the plant it belongs to. */
        final int segment, above;
        final BlockState plant;

        Pending(SweepPayload sweep, SweepPayload.Cell cell, long expires, int segment, int above, BlockState plant) {
            this.sweep = sweep;
            this.cell = cell;
            this.expires = expires;
            this.segment = segment;
            this.above = above;
            this.plant = plant;
        }
    }

    static final class Stalk {
        final BlockPos pos;
        final BlockState old;
        BlockState target;
        int flags;
        final float lx, lz;
        /** Melons and pumpkins: they have their own small pop. */
        final boolean fruit;
        final CropKind.Kind kind;
        /** Two-block and stacked crops: all blocks move as one column, from the ground. */
        final boolean twoHigh;
        /** Tall plants: which block of the cut column this is, 0 = lowest. */
        final int segment;
        /** Tall plants: how many blocks of the cut column are above this one. */
        int above;
        /** The chosen style when the stalk was made: popping instead of cut. */
        final boolean popping = ClientConfig.get().harvestAnimation.equals("pop");
        final float strength = ClientConfig.get().popStrength / 100f;
        boolean burst;
        final int born;
        final float delay, spin, slideMul;
        float t0 = Float.NaN;
        boolean applied;
        boolean predicted, confirmed, reverting;
        float revertT0 = Float.NaN, rLean, rDrop, rScale, rRise;
        float lastLean, lastDrop, lastScale, lastRise;

        /** Moves as a column with the other blocks of its plant. */
        boolean column() {
            return kind == CropKind.Kind.TALL || twoHigh;
        }

        Stalk(BlockPos pos, BlockState old, BlockState target, int flags, float lx, float lz, CropKind.Kind kind, int segment, int born) {
            this.pos = pos;
            this.old = old;
            this.target = target;
            this.flags = flags;
            this.lx = lx;
            this.lz = lz;
            this.kind = kind;
            this.twoHigh = CropKind.isDouble(old) || CropKind.isStacked(old);
            this.segment = segment;
            this.fruit = kind == CropKind.Kind.FRUIT;
            this.born = born;
            // per-stalk variation, fixed by position (a tall column shares its bottom block's): start offset, twist, slide
            long h = pos.below(segment).asLong() * 0x9E3779B97F4A7C15L;
            h ^= h >>> 29;
            this.delay = ((h & 0xFF) / 255f) * 0.6f;
            this.spin = (float) Math.toRadians((((h >>> 8) & 0xFF) / 255f - 0.5f) * 40f);
            this.slideMul = 0.75f + (((h >>> 16) & 0xFF) / 255f) * 0.5f;
        }
    }

    static final Long2ObjectOpenHashMap<Pending> PENDING = new Long2ObjectOpenHashMap<>();
    static final Long2ObjectOpenHashMap<Stalk> LIVE = new Long2ObjectOpenHashMap<>();

    /** An own-harvest vine a sweep will pick: its fruit hops before it flies to the player. The vine itself is never redrawn. */
    private static final class Fruit {
        final int expires;
        final BlockState ripe;
        boolean popped;

        Fruit(int expires, BlockState ripe) {
            this.expires = expires;
            this.ripe = ripe;
        }
    }

    private static final class Held {
        final net.minecraft.network.protocol.game.ClientboundTakeItemEntityPacket packet;
        final int id, created;
        final BlockPos pos;
        final BlockState ripe;
        double homeX, homeY, homeZ;
        /** Tick the vine's block turned into its picked look (-1 = not yet), the hop's start tick and the pickup's. */
        int changed = -1, start = -1, release = Integer.MAX_VALUE;

        Held(net.minecraft.network.protocol.game.ClientboundTakeItemEntityPacket packet, BlockPos pos, BlockState ripe, int created) {
            this.packet = packet;
            //? if <26.4 {
            this.id = packet.getItemId();
            //?} else {
            /*this.id = packet.itemId();
            *///?}
            this.pos = pos;
            this.ripe = ripe;
            this.created = created;
        }
    }

    /** Ticks of hop (up speed 0.24, item gravity 0.04: the top is at 5-6), ticks the section mesh needs after the block update, longest wait for that update. */
    private static final int HOP_TICKS = 6, MESH_LAG = 2, MAX_WAIT = 8;
    private static final Long2ObjectOpenHashMap<Fruit> FRUIT = new Long2ObjectOpenHashMap<>();
    private static final List<Held> HELD = new ArrayList<>();
    private static boolean releasing;
    /** Items whose pickup particle runs, by id: the tick their entity goes. */
    private static final it.unimi.dsi.fastutil.ints.Int2IntOpenHashMap DONE = new it.unimi.dsi.fastutil.ints.Int2IntOpenHashMap();
    static final BlockPos.MutableBlockPos MP = new BlockPos.MutableBlockPos();
    static final Quaternionf Q = new Quaternionf();
    static boolean applying;
    private static boolean shadowPass;
    /** Test probe: copies submitted to the shader pack's shadow pass. */
    public static int shadowDraws;
    static int ticks;
    static boolean muted;

    /** Dev counters for the tests: stalks started, finished, and the client tick the first one started on. */
    public static int started, finished, drawn, fruitPops, fruitFlights, hopsOnRipe, pickupGaps;
    /** Test probe: ticks from a hop's start to its pickup. */
    public static final List<Integer> releasedAt = new ArrayList<>();
    public static final List<Double> releaseVy = new ArrayList<>();
    public static int firstStartTick = -1, lastFinishTick = -1, lastPayloadCells;
    public static final List<Integer> START_TICKS = new ArrayList<>();
    /** Nanoseconds spent in submit and tick since the last read. */
    public static long spentNanos;
    /** Test probes: frames that drew stalks, their summed submit time, and seedlings seen under a still-falling stalk. */
    public static int drawFrames, seedlingViolations, maxDrawn;
    public static long drawNanos;
    public static final List<Long> FRAME_NANOS = new ArrayList<>();

    private Stalks() {
    }

    public static boolean enabled() {
        return APPROACH.equals("A") && !muted && !ClientConfig.get().harvestAnimation.equals("off");
    }

    public static void setMuted(boolean m) {
        muted = m;
    }

    public static int ticks() {
        return ticks;
    }

    public static int live() {
        return LIVE.size();
    }

    public static void reset() {
        PENDING.clear();
        LIVE.clear();
        FRUIT.clear();
        HELD.clear();
        DONE.clear();
    }

    /** A sweep started on the server: its crops will turn into seedlings, each on its own tick. */
    public static void onSweep(SweepPayload p) {
        lastPayloadCells = p.cells().size();
        Sweeper.onPayload(p);
    }

    /** The server will break this cell: its block update becomes a stalk. */
    static void register(SweepPayload p, SweepPayload.Cell c) {
        if (!enabled()) return;
        BlockPos at = p.pos(c);
        ClientLevel level = Minecraft.getInstance().level;
        // the payload arrives before the blocks break, so a tall column can still be read here
        BlockState plant = level == null ? null : level.getBlockState(at);
        if (plant != null && !CropKind.cutByHarvest(plant)) {
            FRUIT.put(at.asLong(), new Fruit(ticks + c.tick() + 60, plant));
            return;
        }
        if (plant != null && (CropKind.isTall(plant) || CropKind.isDouble(plant) || CropKind.isStacked(plant))) {
            List<BlockPos> column = CropKind.column(level, at);
            for (int i = 0; i < column.size(); i++) {
                PENDING.put(column.get(i).asLong(), new Pending(p, c, ticks + c.tick() + 60, i, column.size() - 1 - i, plant));
            }
            return;
        }
        PENDING.put(at.asLong(), new Pending(p, c, ticks + c.tick() + 60, 0, 0, plant));
    }

    /** Registers every cell of a sweep that is not the local player's own predicted one. */
    static void registerAll(SweepPayload p) {
        for (SweepPayload.Cell c : p.cells()) register(p, c);
    }

    /** True for a block puff the server sends at the centre of a crop that is (or is about to be) a stalk. */
    public static boolean replacesPuff(net.minecraft.core.particles.ParticleOptions o, double x, double y, double z) {
        if (!enabled() || !(o instanceof net.minecraft.core.particles.BlockParticleOption b) || b.getType() != net.minecraft.core.particles.ParticleTypes.BLOCK) return false;
        if (PENDING.isEmpty() && LIVE.isEmpty()) return false;
        long key = BlockPos.asLong((int) Math.floor(x), (int) Math.floor(y), (int) Math.floor(z));
        return (LIVE.containsKey(key) || PENDING.containsKey(key)) && CropKind.supported(b.getState());
    }

    /** A few small bits of the crop flicked off along the blade at the cut, none close to the camera. */
    static void chaff(Minecraft mc, Stalk s) {
        if (mc.options.particles().get() == net.minecraft.server.level.ParticleStatus.MINIMAL) return;
        Vec3 cam = mc.gameRenderer.mainCamera().position();
        boolean tall = s.column();
        double x = s.pos.getX() + 0.5, y = s.pos.getY() + (tall ? 0.05 : STUB), z = s.pos.getZ() + 0.5;
        if (cam.distanceToSqr(x, y, z) < 2.0) return;
        if (s.segment > 0) return;
        net.minecraft.core.particles.BlockParticleOption o = new net.minecraft.core.particles.BlockParticleOption(net.minecraft.core.particles.ParticleTypes.BLOCK, s.old);
        RandomSource r = mc.level.getRandom();
        int n = mc.options.particles().get() == net.minecraft.server.level.ParticleStatus.DECREASED ? 1 : 3;
        for (int i = 0; i < n; i++) {
            double h = tall ? r.nextDouble() * 0.1 : 0.1 + r.nextDouble() * 0.6;
            double v = 0.08 + r.nextDouble() * 0.08;
            net.minecraft.client.particle.Particle pa = mc.particleEngine.createParticle(o, x + (r.nextDouble() - 0.5) * 0.4, y + h, z + (r.nextDouble() - 0.5) * 0.4,
                s.lx * v, 0.06 + r.nextDouble() * 0.06, s.lz * v);
            if (pa != null) {
                pa.scale(0.45f + r.nextFloat() * 0.25f);
                if (tall) pa.setLifetime(5 + r.nextInt(4));
            }
        }
    }

    public static boolean holds(BlockPos pos) {
        return LIVE.containsKey(pos.asLong());
    }

    static void confirm(BlockPos pos) {
        Stalk s = LIVE.get(pos.asLong());
        if (s != null) s.confirmed = true;
    }

    /** A predicted stalk the server did not take rises back upright over REVERT ticks, then the ripe crop is restored. */
    static void revert(BlockPos pos) {
        Stalk s = LIVE.get(pos.asLong());
        if (s == null || !s.predicted || s.confirmed || s.reverting) return;
        s.reverting = true;
        s.target = s.old;
    }

    /** Local prediction: the crop's stalk starts now, from the client's own click. False when the position is not usable. */
    static boolean startPredicted(ClientLevel level, BlockPos pos, BlockState old, BlockState target, int dir, boolean fromRight, int segment, int above) {
        long key = pos.asLong();
        if (!enabled() || LIVE.containsKey(key) || (segment == 0 && !CropKind.ripe(level, pos, old))) return false;
        float[] d = fallDir(dir, fromRight);
        CropKind.Kind kind = segment > 0 ? CropKind.Kind.TALL : CropKind.kind(old);
        Stalk st = new Stalk(pos.immutable(), old, target, 19, d[0], d[1], kind, segment, ticks);
        st.above = above;
        st.predicted = true;
        PENDING.remove(key);
        LIVE.put(key, st);
        started++;
        START_TICKS.add(ticks);
        if (firstStartTick < 0) firstStartTick = ticks;
        hide(level, st);
        return true;
    }

    /** The block steps aside for its copy. */
    private static void hide(ClientLevel level, Stalk st) {
        applyReal(level, st, gap(st));
    }

    /** What shows where a copy stands in: air, or the water of a waterlogged crop. */
    private static BlockState gap(Stalk st) {
        return st.old.getFluidState().createLegacyBlock();
    }

    /** ClientLevel.setServerVerifiedBlockState, before it applies: true = held (the stalk shows instead). */
    public static boolean intercept(ClientLevel level, BlockPos pos, BlockState old, BlockState now, int flags) {
        if (applying) return false;
        if (PENDING.isEmpty() && LIVE.isEmpty()) return false;
        long key = pos.asLong();
        Stalk busy = LIVE.get(key);
        if (busy != null) {
            busy.target = now;
            busy.flags = flags;
            return true;
        }
        Pending p = PENDING.get(key);
        if (p == null || !enabled() || old == now) return false;
        boolean upper = p.segment > 0;
        if (upper ? p.plant == null || !CropKind.segment(p.plant, old) : !CropKind.supported(old) || !CropKind.ripe(level, pos, old)) return false;
        PENDING.remove(key);
        float[] d = fallDir(p.sweep.dir(), p.sweep.fromRight());
        CropKind.Kind kind = upper ? CropKind.Kind.TALL : CropKind.kind(old);
        Stalk st = new Stalk(pos.immutable(), old, now, flags, d[0], d[1], kind, p.segment, ticks);
        st.above = p.above;
        LIVE.put(key, st);
        started++;
        START_TICKS.add(ticks);
        if (firstStartTick < 0) firstStartTick = ticks;
        hide(level, st);
        return true;
    }

    /** Where a cut stalk falls: along the blade (toward the hand's far side), a little away from the sweeper. */
    static float[] fallDir(int dir, boolean fromRight) {
        float fx = forwardX(dir), fz = forwardZ(dir);
        float fl = (float) Math.sqrt(fx * fx + fz * fz);
        fx /= fl;
        fz /= fl;
        float sgn = fromRight ? -1 : 1;
        float x = -fz * sgn + fx * 0.4f, z = fx * sgn + fz * 0.4f;
        float l = (float) Math.sqrt(x * x + z * z);
        return new float[] {x / l, z / l};
    }

    private static int forwardX(int dir) {
        return io.github.profetgit.harvestsweep.sweep.Arc.forwardX(dir);
    }

    private static int forwardZ(int dir) {
        return io.github.profetgit.harvestsweep.sweep.Arc.forwardZ(dir);
    }

    static void applyReal(ClientLevel level, Stalk st, BlockState state) {
        applying = true;
        try {
            level.setServerVerifiedBlockState(st.pos, state, st.flags);
        } finally {
            applying = false;
        }
    }

    public static void tick(Minecraft mc) {
        long t0 = System.nanoTime();
        try {
            if (mc.level == null) {
                PENDING.clear();
                LIVE.clear();
                FRUIT.clear();
                HELD.clear();
        DONE.clear();
                return;
            }
            if (mc.isPaused()) return;
            ticks++;
            Sweeper.tick(mc);
            if (!FRUIT.isEmpty()) FRUIT.values().removeIf(f -> ticks > f.expires);
            if (!HELD.isEmpty() || !DONE.isEmpty()) releaseHeld(mc);
            if (!PENDING.isEmpty()) PENDING.values().removeIf(p -> ticks > p.expires);
            if (LIVE.isEmpty()) return;
            for (Stalk s : new ArrayList<>(LIVE.values())) {
                // never drawn (the view was elsewhere): still lands on time
                if (Float.isNaN(s.t0)) {
                    if (ticks - s.born > Math.max(Curves.CUT_END, Curves.POP_END) + GROW + HANDOFF + 5) {
                        finish(mc.level, s);
                    }
                    continue;
                }
            }
        } finally {
            spentNanos += System.nanoTime() - t0;
        }
    }

    /**
     * The take packet of an item a sweep just picked off an own-harvest vine: the item hops up first and the pickup flight
     * starts HOP_TICKS later from where it got to. True = held.
     */
    public static boolean holdTake(net.minecraft.network.protocol.game.ClientboundTakeItemEntityPacket p) {
        if (releasing || FRUIT.isEmpty()) return false;
        Minecraft mc = Minecraft.getInstance();
        //? if <26.4 {
        if (mc.level == null || !(mc.level.getEntity(p.getItemId()) instanceof net.minecraft.world.entity.item.ItemEntity e)) return false;
        //?} else {
        /*if (mc.level == null || !(mc.level.getEntity(p.itemId()) instanceof net.minecraft.world.entity.item.ItemEntity e)) return false;
        *///?}
        BlockPos pos = BlockPos.containing(e.getX(), e.getY(), e.getZ());
        Fruit f = FRUIT.get(pos.asLong());
        if (f == null || ticks > f.expires) return false;
        Held h = new Held(p, pos, f.ripe, ticks);
        h.homeX = e.getX();
        h.homeY = e.getY();
        h.homeZ = e.getZ();
        // out of sight in the soil until the vine looks picked
        moveItem(e, h.homeX, h.homeY - 0.6, h.homeZ);
        e.setNoGravity(true);
        e.setDeltaMovement(0, 0, 0);
        HELD.add(h);
        return true;
    }

    /**
     * The hop starts once the vine looks picked (its block update plus the mesh rebuild), so the vine never shows its fruit
     * and the hopping one together; the item waits inside the vine until then.
     */
    private static void releaseHeld(Minecraft mc) {
        for (Held h : new ArrayList<>(HELD)) {
            if (h.start < 0) {
                if (h.changed < 0 && !mc.level.getBlockState(h.pos).equals(h.ripe)) h.changed = ticks;
                boolean timeout = ticks - h.created >= MAX_WAIT;
                if (h.changed >= 0 && ticks - h.changed >= MESH_LAG || timeout) startHop(mc, h, timeout && h.changed < 0);
            }
            if (ticks < h.release) continue;
            HELD.remove(h);
            if (mc.level == null) continue;
            if (mc.getConnection() != null && mc.level.getEntity(h.id) != null) {
                fruitFlights++;
                releasedAt.add(ticks - h.start);
                releaseVy.add(mc.level.getEntity(h.id).getDeltaMovement().y);
                releasing = true;
                try {
                    // amount 0: the pickup particle starts, but the entity is not taken away with it (the particle only
                    // shows from the next tick on); it goes a tick later, once the particle draws the fruit
                    //? if <26.4 {
                    mc.getConnection().handleTakeItemEntity(new net.minecraft.network.protocol.game.ClientboundTakeItemEntityPacket(h.id, h.packet.getPlayerId(), 0));
                    //?} else {
                    /*mc.getConnection().handleTakeItemEntity(new net.minecraft.network.protocol.game.ClientboundTakeItemEntityPacket(h.id, h.packet.playerId(), 0));
                    *///?}
                } finally {
                    releasing = false;
                }
                DONE.put(h.id, ticks + 1);
            }
            // never leave the item behind: the server removed it long ago
            else if (mc.level.getEntity(h.id) != null) mc.level.removeEntity(h.id, net.minecraft.world.entity.Entity.RemovalReason.DISCARDED);
        }
        for (int id : DONE.keySet().toIntArray()) {
            if (ticks < DONE.get(id)) continue;
            DONE.remove(id);
            if (mc.level.getEntity(id) == null) pickupGaps++;
            else mc.level.removeEntity(id, net.minecraft.world.entity.Entity.RemovalReason.DISCARDED);
        }
    }

    private static void moveItem(net.minecraft.world.entity.Entity e, double x, double y, double z) {
        //? if >=1.21.11 {
        e.snapTo(x, y, z);
        //?} else
        /*e.moveTo(x, y, z);*/
    }

    private static void startHop(Minecraft mc, Held h, boolean stillRipe) {
        h.start = ticks;
        h.release = ticks + HOP_TICKS;
        if (stillRipe) hopsOnRipe++;
        if (mc.level.getEntity(h.id) instanceof net.minecraft.world.entity.item.ItemEntity e) {
            RandomSource r = mc.level.getRandom();
            moveItem(e, h.homeX, h.homeY, h.homeZ);
            e.setNoGravity(false);
            e.setDeltaMovement((r.nextDouble() - 0.5) * 0.06, 0.24, (r.nextDouble() - 0.5) * 0.06);
        }
        Fruit f = FRUIT.get(h.pos.asLong());
        if (f != null && !f.popped) {
            f.popped = true;
            fruitPops++;
            fruitBurst(mc, h.pos, mc.level.getBlockState(h.pos));
        }
    }

    /** The server removes an item in the tick it spawned it: the ones whose pickup is held stay until it has flown. True = handled here. */
    public static boolean removeEntities(net.minecraft.network.protocol.game.ClientboundRemoveEntitiesPacket p) {
        if (HELD.isEmpty()) return false;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return false;
        //? if >=26.3 {
        var ids = p.entityIds();
        //?} else
        /*var ids = p.getEntityIds();*/
        boolean any = false;
        for (Held h : HELD) if (ids.contains(h.id)) any = true;
        if (!any) return false;
        for (int i = 0; i < ids.size(); i++) {
            int id = ids.getInt(i);
            boolean held = false;
            for (Held h : HELD) if (h.id == id) held = true;
            if (!held) mc.level.removeEntity(id, net.minecraft.world.entity.Entity.RemovalReason.DISCARDED);
        }
        return true;
    }

    /** A small puff and a few dark leaf bits where a vine's fruit leaves it, none close to the camera. */
    private static void fruitBurst(Minecraft mc, BlockPos pos, BlockState vine) {
        ParticleStatus amount = mc.options.particles().get();
        double x = pos.getX() + 0.5, y = pos.getY() + 0.8, z = pos.getZ() + 0.5;
        if (amount == ParticleStatus.MINIMAL || mc.gameRenderer.mainCamera().position().distanceToSqr(x, y, z) < 2.0) return;
        net.minecraft.client.particle.Particle puff = mc.particleEngine.createParticle(net.minecraft.core.particles.ParticleTypes.SMALL_GUST, x, y, z, 0, 0, 0);
        if (puff != null) puff.setLifetime(5);
        net.minecraft.core.particles.BlockParticleOption o = new net.minecraft.core.particles.BlockParticleOption(net.minecraft.core.particles.ParticleTypes.BLOCK, vine);
        RandomSource r = mc.level.getRandom();
        int n = amount == ParticleStatus.DECREASED ? 2 : 5;
        double turn = r.nextDouble() * Math.PI * 2;
        for (int i = 0; i < n; i++) {
            double a = turn + i * Math.PI * 2 / n;
            double out = 0.05 + r.nextDouble() * 0.03;
            net.minecraft.client.particle.Particle pa = mc.particleEngine.createParticle(o, x + Math.cos(a) * 0.2, y + (r.nextDouble() - 0.5) * 0.3, z + Math.sin(a) * 0.2, 0, 0, 0);
            if (pa != null) {
                pa.setParticleSpeed(Math.cos(a) * out, 0.05 + r.nextDouble() * 0.04, Math.sin(a) * out);
                pa.scale(0.5f + r.nextFloat() * 0.2f);
                pa.setLifetime(6 + r.nextInt(4));
            }
        }
    }

    static void finish(ClientLevel level, Stalk s) {
        if (!s.applied) {
            s.applied = true;
            applyReal(level, s, s.target);
        }
        LIVE.remove(s.pos.asLong());
        finished++;
    }

    public static void submit(PoseStack ps, Vec3 cam, CropDraw c) {
        long t0 = System.nanoTime();
        try {
            submitTimed(ps, cam, c);
        } finally {
            long dt = System.nanoTime() - t0;
            spentNanos += dt;
            if (drawn > 0) {
                drawFrames++;
                drawNanos += dt;
                maxDrawn = Math.max(maxDrawn, drawn);
                if (FRAME_NANOS.size() < 4000) FRAME_NANOS.add(dt);
            }
        }
    }

    /** The shader pack's shadow pass: the standing copies, so the moment of the swap is shaded like the field. Draws only. */
    public static void submitShadow(PoseStack ps, Vec3 cam, CropDraw c) {
        shadowPass = true;
        try {
            int before = drawn;
            submitTimed(ps, cam, c);
            shadowDraws += drawn;
            drawn = before;
        } finally {
            shadowPass = false;
        }
    }

    static void submitTimed(PoseStack ps, Vec3 cam, CropDraw c) {
        drawn = 0;
        if (LIVE.isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null) return;
        float now = ticks + mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
        List<Stalk> done = null;
        for (Stalk s : LIVE.values()) {
            if (Float.isNaN(s.t0)) {
                if (shadowPass) continue;
                s.t0 = now;
                if (!s.fruit && !s.popping) chaff(mc, s);
            }
            float t = now - s.t0;
            boolean tall = s.column();
            // shadows only while the copy still stands where the crop stood: in the air they striped the soil dark
            if (shadowPass && (s.reverting || t - s.delay > Curves.DIP_T)) continue;
            boolean grows = !s.target.isAir();
            float cx = s.pos.getX() + 0.5f, cy = s.pos.getY(), cz = s.pos.getZ() + 0.5f;
            int light = lightAt(level, cx, cy + 0.5, cz);
            if (s.reverting) {
                if (Float.isNaN(s.revertT0)) {
                    s.revertT0 = now;
                    s.rLean = s.lastLean;
                    s.rDrop = s.lastDrop;
                    s.rScale = s.lastScale;
                    s.rRise = s.lastRise;
                }
                float k = (now - s.revertT0) / REVERT;
                if (k >= 1f) {
                    if (done == null) done = new ArrayList<>();
                    done.add(s);
                    continue;
                }
                float u = Curves.smooth(k);
                float sc = s.rScale + (1f - s.rScale) * u;
                if (s.popping && !s.fruit && !tall) {
                    drawUpright(ps, cam, c, level, s, s.old, light, sc, sc, s.rDrop * (1 - u));
                    continue;
                }
                if (tall) {
                    drawColumn(ps, cam, c, level, s, light, s.rLean * (1 - u), s.rRise * (1 - u), s.rDrop * (1 - u), sc, 0f);
                    continue;
                }
                drawPiece(ps, cam, c, level, s, s.old, light, s.rLean * (1 - u), s.rRise * (1 - u), s.rDrop * (1 - u), 0f, sc, 1f);
                continue;
            }
            boolean popping = s.popping && !s.fruit;
            // a tall column shares one delay: it pops, or topples, as one piece
            float delay = s.delay;
            float fallEnd = delay + (popping ? Curves.POP_END : Curves.CUT_END);
            float growStart = popping ? delay + Curves.POP_GROW_START : fallEnd - GROW_OVERLAP;
            if (s.kind == CropKind.Kind.TALL && !popping) grows = false;
            float end = grows ? Math.max(fallEnd, growStart + GROW + HANDOFF) : fallEnd;
            if (s.predicted && !s.confirmed && t >= fallEnd) {
                // fallen, not yet confirmed by the server: held out of sight until it is (or until it is reverted)
                s.lastScale = 0f;
                continue;
            }
            if (grows && t >= growStart + GROW && !s.applied) {
                s.applied = true;
                applyReal(level, s, s.target);
            }
            // before the end test: a long frame can jump past the whole animation, the pop still happens
            if (popping && !s.burst && t - delay >= Curves.BURST_T) {
                s.burst = true;
                burst(mc, s);
            }
            if (t >= end) {
                if (done == null) done = new ArrayList<>();
                done.add(s);
                continue;
            }
            if (!shadowPass && t < fallEnd && !s.applied && level.getBlockState(s.pos) != gap(s)) seedlingViolations++;
            // the seedling grows in out of the stubble
            if (grows && t >= growStart) {
                float g = Math.min(1f, (t - growStart) / GROW);
                float sc = t >= growStart + GROW ? 1.0005f : 0.25f + 0.75f * Curves.easeOutBack(g);
                drawUpright(ps, cam, c, level, s, s.target, light, sc, sc, 0f);
                drawn++;
            }
            if (popping) {
                if (t < fallEnd) {
                    float tp = Math.max(0f, t - delay);
                    Curves.pop(tp, s.strength, tall ? s.segment + s.above + 1 : 1, POSE);
                    s.lastScale = POSE[0];
                    s.lastLean = 0f;
                    s.lastRise = 0f;
                    s.lastDrop = POSE[1];
                    if (POSE[0] > 0.002f) {
                        float yaw = s.spin * Curves.smooth((tp - Curves.DIP_T) / Curves.BURST_T);
                        if (tall) drawColumn(ps, cam, c, level, s, light, 0f, 0f, POSE[1], POSE[0], yaw);
                        else drawSpun(ps, cam, c, level, s, light, POSE[0], POSE[1], yaw);
                        drawn++;
                    }
                }
                continue;
            }
            if (s.fruit) {
                if (t < fallEnd) {
                    float u = Math.max(0f, t - delay) / Curves.CUT_END;
                    float rise = 0.125f * (float) Math.sin(Math.min(1f, u * 2f) * Math.PI);
                    float sc = 1f - Curves.smooth((u - 0.35f) / 0.65f);
                    s.lastScale = sc;
                    s.lastLean = 0f;
                    s.lastRise = 0f;
                    s.lastDrop = -rise;
                    if (sc > 0.002f) {
                        drawUpright(ps, cam, c, level, s, s.old, light, sc, sc, rise);
                        drawn++;
                    }
                }
                continue;
            }
            if (tall) {
                if (t >= fallEnd) continue;
                Curves.cut(Math.max(0f, t - delay), s.slideMul, POSE);
                float th = POSE[0], slide = POSE[1], sc = POSE[3];
                // a tall plant is cut a block above the ground, so its column slides down as it goes over
                float dy = POSE[2] - (s.twoHigh ? 0f : 0.9f * Math.min(1f, th / Curves.LAND));
                s.lastLean = th;
                s.lastRise = slide;
                s.lastDrop = dy;
                s.lastScale = sc;
                if (sc > 0.002f) {
                    drawColumn(ps, cam, c, level, s, light, th, slide, dy, sc, 0f);
                    drawn++;
                }
                continue;
            }
            // stubble: the bottom of the old crop, left standing where the blade went through, sinking as the seedling grows
            float stub = STUB;
            if (grows && t >= growStart) stub *= 1f - Curves.smooth((t - growStart) / (GROW * 0.75f));
            else if (!grows && t > fallEnd - 2f) stub *= 1f - Curves.smooth((t - (fallEnd - 2f)) / 2f);
            if (stub > 0.004f) {
                drawUpright(ps, cam, c, level, s, s.old, light, 1f, stub, 0f);
                drawn++;
            }
            if (t >= fallEnd) continue;
            // the cut piece: kicked along the blade, topples from its cut, bounces once and settles, then sinks away
            Curves.cut(Math.max(0f, t - delay), s.slideMul, POSE);
            float th = POSE[0], slide = POSE[1], dy = POSE[2], sc = POSE[3];
            s.lastLean = th;
            s.lastRise = slide;
            s.lastDrop = dy;
            s.lastScale = sc;
            if (sc > 0.002f) {
                drawPiece(ps, cam, c, level, s, s.old, light, th, slide, dy, STUB, sc, 1f - STUB);
                drawn++;
            }
        }
        if (done != null) {
            for (Stalk s : done) {
                if (!s.applied) {
                    s.applied = true;
                    applyReal(level, s, s.target);
                }
                LIVE.remove(s.pos.asLong());
                finished++;
                lastFinishTick = ticks;
            }
        }
        c.flush();
    }

    /** One block of a moving column: the whole column turns and scales about the cut, so each block rides {@code segment} up it. */
    static void drawColumn(PoseStack ps, Vec3 cam, CropDraw c, ClientLevel level, Stalk s, int light, float lean, float slide, float dy, float scale, float yaw) {
        ps.pushPose();
        ps.translate(s.pos.getX() + 0.5f + s.lx * slide - cam.x, s.pos.getY() - s.segment + dy - cam.y, s.pos.getZ() + 0.5f + s.lz * slide - cam.z);
        if (lean != 0f) {
            Q.rotationAxis(lean, s.lz, 0f, -s.lx).normalize();
            ps.rotateAround(Q, 0, 0, 0);
        }
        if (yaw != 0f) ps.rotateAround(Q.rotationY(yaw), 0, 0, 0);
        ps.scale(scale, scale, scale);
        ps.translate(-0.5f, s.segment, -0.5f);
        c.crop(level, s.old, s.pos, ps, light);
        ps.popPose();
    }

    /** The crop drawn upright at its cell, scaled about its base. */
    static void drawUpright(PoseStack ps, Vec3 cam, CropDraw c, ClientLevel level, Stalk s, BlockState state, int light, float sxz, float sy, float rise) {
        ps.pushPose();
        ps.translate(s.pos.getX() + 0.5f - cam.x, s.pos.getY() + rise - cam.y, s.pos.getZ() + 0.5f - cam.z);
        ps.scale(sxz, sy, sxz);
        ps.translate(-0.5f, 0f, -0.5f);
        c.crop(level, state, s.pos, ps, light);
        ps.popPose();
    }

    /**
     * The part of the crop above the cut: its base at {@code cut} (+{@code dy}), pushed {@code slide} blocks along the stalk's
     * fall direction, tipped {@code lean} radians that way about its base; the model is squashed to {@code height} so its
     * texture keeps its proportions above the stubble.
     */
    static void drawPiece(PoseStack ps, Vec3 cam, CropDraw c, ClientLevel level, Stalk s, BlockState state, int light, float lean, float slide, float dy, float cut,
                          float scale, float height) {
        ps.pushPose();
        ps.translate(s.pos.getX() + 0.5f + s.lx * slide - cam.x, s.pos.getY() + cut + dy - cam.y, s.pos.getZ() + 0.5f + s.lz * slide - cam.z);
        if (lean != 0f) {
            // tip toward (lx, lz): rotate about up x direction
            Q.rotationAxis(lean, s.lz, 0f, -s.lx).normalize();
            ps.rotateAround(Q, 0, 0, 0);
        }
        if (s.spin != 0f) ps.rotateAround(Q.rotationY(s.spin), 0, 0, 0);
        ps.scale(scale, scale * height, scale);
        ps.translate(-0.5f, 0f, -0.5f);
        c.crop(level, state, s.pos, ps, light);
        ps.popPose();
    }

    /** A popping crop: scaled about its base, lifted, turned a little about its own middle. */
    static void drawSpun(PoseStack ps, Vec3 cam, CropDraw c, ClientLevel level, Stalk s, int light, float scale, float rise, float yaw) {
        ps.pushPose();
        ps.translate(s.pos.getX() + 0.5f - cam.x, s.pos.getY() + rise - cam.y, s.pos.getZ() + 0.5f - cam.z);
        if (yaw != 0f) ps.rotateAround(Q.rotationY(yaw), 0, 0, 0);
        ps.scale(scale, scale, scale);
        ps.translate(-0.5f, 0f, -0.5f);
        c.crop(level, s.old, s.pos, ps, light);
        ps.popPose();
    }

    /** The pop itself: a small puff of air and a quick ring of crumbs at the top of the jump, and a soft pop. */
    static void burst(Minecraft mc, Stalk s) {
        double x = s.pos.getX() + 0.5, y = s.pos.getY() + (s.kind == CropKind.Kind.TALL ? 0.1 : 0.75 + 0.35 * s.strength), z = s.pos.getZ() + 0.5;
        if (ClientConfig.get().popSound && ticks != lastPopTick) {
            // one pop a tick: a wave plays a short rising run instead of 21 at once
            popRun = ticks - lastPopTick > 4 ? 0 : popRun + 1;
            lastPopTick = ticks;
            popSounds++;
            mc.level.playLocalSound(x, y, z, SoundEvents.CHICKEN_EGG, SoundSource.BLOCKS, 0.45f, Math.min(2f, 1.25f + popRun * 0.12f + mc.level.getRandom().nextFloat() * 0.1f), false);
        }
        // a column bursts once, where it was cut: puffs all the way up hung in the sky
        if (s.segment > 0) return;
        ParticleStatus amount = mc.options.particles().get();
        if (amount == ParticleStatus.MINIMAL || mc.gameRenderer.mainCamera().position().distanceToSqr(x, y, z) < 2.0) return;
        net.minecraft.client.particle.Particle puff = mc.particleEngine.createParticle(net.minecraft.core.particles.ParticleTypes.SMALL_GUST, x, y, z, 0, 0, 0);
        if (puff != null) {
            puff.scale(1.3f);
            puff.setLifetime(7);
        }
        net.minecraft.core.particles.BlockParticleOption o = new net.minecraft.core.particles.BlockParticleOption(net.minecraft.core.particles.ParticleTypes.BLOCK, s.old);
        RandomSource r = mc.level.getRandom();
        int n = amount == ParticleStatus.DECREASED || s.kind != CropKind.Kind.CROP && s.kind != CropKind.Kind.FRUIT ? 3 : 8;
        double turn = r.nextDouble() * Math.PI * 2;
        for (int i = 0; i < n; i++) {
            double a = turn + i * Math.PI * 2 / n;
            double out = (0.08 + r.nextDouble() * 0.04) * s.strength;
            net.minecraft.client.particle.Particle pa = mc.particleEngine.createParticle(o, x + Math.cos(a) * 0.15, y + (r.nextDouble() - 0.5) * 0.25, z + Math.sin(a) * 0.15,
                0, 0, 0);
            if (pa != null) {
                // the block particle's constructor adds its own random push: set the ring velocity afterwards
                pa.setParticleSpeed(Math.cos(a) * out, s.kind == CropKind.Kind.TALL ? 0.02 : 0.09 + r.nextDouble() * 0.06, Math.sin(a) * out);
                pa.scale(0.6f + r.nextFloat() * 0.25f);
                pa.setLifetime(6 + r.nextInt(4));
            }
        }
    }

    static int lightAt(ClientLevel level, double x, double y, double z) {
        MP.set(Math.floor(x), Math.floor(y), Math.floor(z));
        return CropDraw.light(level, MP);
    }

    static final float[] POSE = new float[4];
    private static int lastPopTick = -100, popRun;
    /** Test probe: pop sounds played. */
    public static int popSounds;
}
