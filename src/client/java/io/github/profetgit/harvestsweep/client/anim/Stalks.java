package io.github.profetgit.harvestsweep.client.anim;

import com.mojang.blaze3d.vertex.PoseStack;
import io.github.profetgit.harvestsweep.client.mixin.BlockModelRenderStateAccessor;
import io.github.profetgit.harvestsweep.harvest.CropKind;
import io.github.profetgit.harvestsweep.net.SweepPayload;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.color.block.BlockTintSource;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.block.BlockModelRenderState;
import net.minecraft.client.renderer.block.BlockModelResolver;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.renderer.block.model.BlockDisplayContext;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.state.level.LevelRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.util.LightCoordsUtil;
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
    public static float HOLD = 1f, FALL = 6f, GROW = 4f, HANDOFF = 2f, REVERT = 3f;
    static final float LEAN_DEGREES = 82f;

    static final class Pending {
        final SweepPayload sweep;
        final SweepPayload.Cell cell;
        final long expires;

        Pending(SweepPayload sweep, SweepPayload.Cell cell, long expires) {
            this.sweep = sweep;
            this.cell = cell;
            this.expires = expires;
        }
    }

    static final class Stalk {
        final BlockPos pos;
        final BlockState old;
        BlockState target;
        int flags;
        final float lx, lz;
        final boolean pop;
        final int born;
        float t0 = Float.NaN;
        boolean applied;
        boolean predicted, confirmed, reverting;
        float revertT0 = Float.NaN, rLean, rDrop, rScale, rRise;
        float lastLean, lastDrop, lastScale, lastRise;

        Stalk(BlockPos pos, BlockState old, BlockState target, int flags, float lx, float lz, boolean pop, int born) {
            this.pos = pos;
            this.old = old;
            this.target = target;
            this.flags = flags;
            this.lx = lx;
            this.lz = lz;
            this.pop = pop;
            this.born = born;
        }
    }

    static final class Model {
        final BlockModelRenderState rs = new BlockModelRenderState();
        List<BlockStateModelPart> parts;
        RenderType type;
        int[] tints;
        boolean fast;
    }

    static final Long2ObjectOpenHashMap<Pending> PENDING = new Long2ObjectOpenHashMap<>();
    static final Long2ObjectOpenHashMap<Stalk> LIVE = new Long2ObjectOpenHashMap<>();
    static final Map<BlockState, Model> MODELS = new IdentityHashMap<>();
    static final BlockPos.MutableBlockPos MP = new BlockPos.MutableBlockPos();
    static final Quaternionf Q = new Quaternionf();
    static final boolean SLOW = FabricLoader.getInstance().isModLoaded("sodium");
    static BlockModelResolver resolver;
    static Object modelSet;
    static boolean applying;
    static int ticks;
    static boolean muted;

    /** Dev counters for the tests: stalks started, finished, and the client tick the first one started on. */
    public static int started, finished, drawn;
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
        return APPROACH.equals("A") && !muted;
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
    }

    /** A sweep started on the server: its crops will turn into seedlings, each on its own tick. */
    public static void onSweep(SweepPayload p) {
        if (!enabled()) return;
        lastPayloadCells = p.cells().size();
        Sweeper.onPayload(p);
    }

    /** The server will break this cell: its block update becomes a stalk. */
    static void register(SweepPayload p, SweepPayload.Cell c) {
        PENDING.put(p.pos(c).asLong(), new Pending(p, c, ticks + c.tick() + 60));
    }

    /** Registers every cell of a sweep that is not the local player's own predicted one. */
    static void registerAll(SweepPayload p) {
        for (SweepPayload.Cell c : p.cells()) register(p, c);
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
    static boolean startPredicted(ClientLevel level, BlockPos pos, BlockState old, BlockState target, int dir, boolean fromRight) {
        long key = pos.asLong();
        if (LIVE.containsKey(key) || !CropKind.ripe(level, pos, old)) return false;
        float rx = -io.github.profetgit.harvestsweep.sweep.Arc.forwardZ(dir), rz = io.github.profetgit.harvestsweep.sweep.Arc.forwardX(dir);
        float len = (float) Math.sqrt(rx * rx + rz * rz);
        float sgn = fromRight ? -1 : 1;
        boolean pop = isPop(old);
        Stalk st = new Stalk(pos.immutable(), old, target, 19, rx / len * sgn, rz / len * sgn, pop, ticks);
        st.predicted = true;
        LIVE.put(key, st);
        started++;
        START_TICKS.add(ticks);
        if (firstStartTick < 0) firstStartTick = ticks;
        applyReal(level, st, Blocks.AIR.defaultBlockState());
        return true;
    }

    static boolean isPop(BlockState old) {
        return !(old.getBlock() instanceof net.minecraft.world.level.block.CropBlock) && !(old.getBlock() instanceof net.minecraft.world.level.block.NetherWartBlock)
            && !(old.getBlock() instanceof net.minecraft.world.level.block.CocoaBlock);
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
        if (!CropKind.supported(old) || !CropKind.ripe(level, pos, old)) return false;
        PENDING.remove(key);
        float rx = -forwardZ(p.sweep.dir()), rz = forwardX(p.sweep.dir());
        float len = (float) Math.sqrt(rx * rx + rz * rz);
        rx /= len;
        rz /= len;
        float s = p.sweep.fromRight() ? -1 : 1;
        Stalk st = new Stalk(pos.immutable(), old, now, flags, rx * s, rz * s, isPop(old), ticks);
        LIVE.put(key, st);
        started++;
        START_TICKS.add(ticks);
        if (firstStartTick < 0) firstStartTick = ticks;
        applyReal(level, st, Blocks.AIR.defaultBlockState());
        return true;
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
                return;
            }
            if (mc.isPaused()) return;
            ticks++;
            Sweeper.tick(mc);
            if (!PENDING.isEmpty()) PENDING.values().removeIf(p -> ticks > p.expires);
            if (LIVE.isEmpty()) return;
            for (Stalk s : new ArrayList<>(LIVE.values())) {
                // never drawn (the view was elsewhere): still lands on time
                if (Float.isNaN(s.t0)) {
                    if (ticks - s.born > HOLD + FALL + GROW + HANDOFF + 4) {
                        finish(mc.level, s);
                    }
                    continue;
                }
            }
        } finally {
            spentNanos += System.nanoTime() - t0;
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

    static float smooth(float x) {
        x = Math.max(0, Math.min(1, x));
        return x * x * (3 - 2 * x);
    }

    public static void submit(PoseStack ps, LevelRenderState st, SubmitNodeCollector c) {
        long t0 = System.nanoTime();
        try {
            Vec3 cam = st.cameraRenderState.pos;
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

    static void submitTimed(PoseStack ps, Vec3 cam, SubmitNodeCollector c) {
        drawn = 0;
        if (LIVE.isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null) return;
        Object set = mc.getModelManager().getBlockModelSet();
        if (set != modelSet) {
            MODELS.clear();
            modelSet = set;
        }
        float now = ticks + mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
        List<Stalk> done = null;
        for (Stalk s : LIVE.values()) {
            if (Float.isNaN(s.t0)) s.t0 = now;
            float t = now - s.t0;
            float fallEnd = HOLD + FALL;
            boolean grows = !s.target.isAir();
            BlockState draw;
            float scale = 1f, lean = 0f, drop = 0f, rise = 0f;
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
                float u = smooth(k);
                draw = s.old;
                lean = s.rLean * (1 - u);
                drop = s.rDrop * (1 - u);
                rise = s.rRise * (1 - u);
                scale = s.rScale + (1f - s.rScale) * u;
            } else {
                float end = fallEnd + (grows ? GROW + HANDOFF : 0);
                if (s.predicted && !s.confirmed && t >= fallEnd) {
                    // fallen, not yet confirmed by the server: held out of sight until it is (or until it is reverted)
                    s.lastScale = 0f;
                    continue;
                }
                if (t >= fallEnd + (grows ? GROW : 0) && !s.applied) {
                    s.applied = true;
                    applyReal(level, s, s.target);
                }
                if (t >= end) {
                    if (done == null) done = new ArrayList<>();
                    done.add(s);
                    continue;
                }
                if (t < fallEnd) {
                    draw = s.old;
                    if (t > HOLD) {
                        float u = (t - HOLD) / FALL;
                        if (s.pop) {
                            // fruit: hops up 2 px and falls apart into its drop
                            rise = 0.125f * (float) Math.sin(Math.min(1f, u * 2f) * Math.PI);
                            scale = 1f - smooth((u - 0.35f) / 0.65f);
                        } else {
                            lean = (float) Math.toRadians(LEAN_DEGREES) * u * u;
                            drop = 0.18f * u * u;
                            scale = 1f - smooth((u - 0.55f) / 0.45f);
                        }
                    }
                } else {
                    draw = s.target;
                    float g = t - fallEnd;
                    scale = g < GROW ? 0.3f + 0.7f * (1f - (1f - g / GROW) * (1f - g / GROW)) : 1.0005f;
                }
            }
            s.lastLean = lean;
            s.lastDrop = drop;
            s.lastScale = scale;
            s.lastRise = rise;
            if (scale <= 0.002f) continue;
            if (!s.reverting && t < fallEnd && !level.getBlockState(s.pos).isAir()) seedlingViolations++;
            float cx = s.pos.getX() + 0.5f, cy = s.pos.getY(), cz = s.pos.getZ() + 0.5f;
            int light = lightAt(level, cx, cy + 0.5, cz);
            ps.pushPose();
            ps.translate(cx - cam.x, cy + rise - drop - cam.y, cz - cam.z);
            if (lean != 0f) {
                // tip toward (lx, lz): rotate about up x lean
                Q.rotationAxis(lean, -s.lz, 0f, s.lx).normalize();
                ps.rotateAround(Q, 0, 0, 0);
            }
            if (scale != 1f) ps.scale(scale, scale, scale);
            ps.translate(-0.5f, 0f, -0.5f);
            submitModel(model(draw, level, s.pos), ps, c, light, OverlayTexture.NO_OVERLAY);
            ps.popPose();
            drawn++;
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
    }

    static int lightAt(ClientLevel level, double x, double y, double z) {
        MP.set(Math.floor(x), Math.floor(y), Math.floor(z));
        return LightCoordsUtil.getLightCoords(level, MP);
    }

    static Model model(BlockState state, ClientLevel level, BlockPos at) {
        Model m = MODELS.get(state);
        if (m != null) return m;
        Minecraft mc = Minecraft.getInstance();
        if (resolver == null) resolver = new BlockModelResolver(mc.getModelManager());
        m = new Model();
        resolver.update(m.rs, state, BlockDisplayContext.create());
        BlockModelRenderStateAccessor a = (BlockModelRenderStateAccessor) m.rs;
        m.parts = new it.unimi.dsi.fastutil.objects.ObjectArrayList<>(a.harvestsweep$parts() == null ? List.of() : a.harvestsweep$parts());
        if (m.parts.isEmpty() && !m.rs.isEmpty() && a.harvestsweep$special() == null) {
            mc.getModelManager().getBlockStateModelSet().get(state).collectParts(RandomSource.create(42), m.parts);
        }
        m.type = a.harvestsweep$renderType();
        m.fast = a.harvestsweep$special() == null && a.harvestsweep$transformation() == null && m.type != null;
        m.tints = m.rs.tintLayers().toIntArray();
        List<BlockTintSource> sources = mc.getBlockColors().getTintSources(state);
        for (int i = 0; i < m.tints.length && i < sources.size(); i++) {
            BlockTintSource src = sources.get(i);
            if (src != null && level != null && at != null) m.tints[i] = src.colorInWorld(state, level, at) | 0xFF000000;
        }
        MODELS.put(state, m);
        return m;
    }

    static void submitModel(Model m, PoseStack ps, SubmitNodeCollector c, int light, int overlay) {
        if (m.fast && !SLOW) {
            if (!m.parts.isEmpty()) c.submitBlockModel(ps, m.type, m.parts, m.tints, light, overlay, 0);
        } else {
            m.rs.submit(ps, c, light, overlay, 0);
        }
    }
}
