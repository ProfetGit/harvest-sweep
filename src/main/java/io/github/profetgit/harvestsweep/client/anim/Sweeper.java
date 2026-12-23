package io.github.profetgit.harvestsweep.client.anim;

import io.github.profetgit.harvestsweep.client.ClientConfig;
import io.github.profetgit.harvestsweep.client.Synced;
import io.github.profetgit.harvestsweep.client.compat.BetterCombat;
import io.github.profetgit.harvestsweep.harvest.CropKind;
import io.github.profetgit.harvestsweep.net.ConfigPayload;
import io.github.profetgit.harvestsweep.net.SweepPayload;
import io.github.profetgit.harvestsweep.sweep.Arc;
import io.github.profetgit.harvestsweep.sweep.Tiers;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffectUtil;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

/**
 * The sweeper's own client (PRD 5.5, 5.6): predicts a sweep from the local click when the shared arc function finds ripe
 * crops (the server's config as synced, cooldown from the last sweep), swings and starts the stalks at their wave ticks,
 * and drives the first-person pose. The server's {@code sweep} payload then confirms; a predicted stalk the server did
 * not list rises back over 3 ticks. Without a synced config (vanilla server) nothing is predicted.
 */
public final class Sweeper {
    public static boolean firstPerson = !"off".equals(System.getProperty("harvestsweep.firstperson"));

    private static boolean posing() {
        return firstPerson && ClientConfig.get().firstPersonSweep;
    }

    private static final class Pred {
        final BlockPos pos;
        /** The cell the server lists: {@code pos}, or for the upper blocks of a tall plant its cut block. */
        final BlockPos cell;
        final int segment, above;
        final int fire;
        boolean fired, confirmed;

        Pred(BlockPos pos, BlockPos cell, int segment, int above, int fire) {
            this.pos = pos;
            this.cell = cell;
            this.segment = segment;
            this.above = above;
            this.fire = fire;
        }
    }

    private static final List<Pred> PRED = new ArrayList<>();
    private static InteractionHand hand = InteractionHand.MAIN_HAND;
    private static int startTick = Integer.MIN_VALUE / 2, swing, contact, lastStart = Integer.MIN_VALUE / 2, deadline;
    private static boolean predicted, pending;
    private static final Map<BlockPos, BlockState> RESTORE = new LinkedHashMap<>();
    private static int dir;
    private static boolean fromRight;

    /** Probes for the tests. */
    public static int clicks, predictedSweeps, confirmedCells, revertedCells;
    public static int lastClickTick = -1, lastContactTick = -1, lastFirstStalkTick = -1;
    public static float lastSwing;

    private Sweeper() {
    }

    public static void reset() {
        PRED.clear();
        startTick = lastStart = Integer.MIN_VALUE / 2;
        predicted = pending = false;
        RESTORE.clear();
    }

    public static int swingTicks(LocalPlayer p, ItemStack hoe) {
        int d = hoe.getInteractAnimation().duration();
        if (MobEffectUtil.hasDigSpeed(p)) return Math.max(1, d - (1 + MobEffectUtil.getDigSpeedAmplification(p)));
        if (p.hasEffect(MobEffects.MINING_FATIGUE)) return d + (1 + p.getEffect(MobEffects.MINING_FATIGUE).getAmplifier()) * 2;
        return d;
    }

    public static InteractionResult onUse(Player player, Level world, InteractionHand h, BlockHitResult hit) {
        if (!world.isClientSide() || h != InteractionHand.MAIN_HAND || !(player instanceof LocalPlayer lp) || !(world instanceof ClientLevel level)) return InteractionResult.PASS;
        try {
            keepStacked(lp, level, hit.getBlockPos());
            predict(lp, level, hit.getBlockPos());
        } catch (RuntimeException e) {
            io.github.profetgit.harvestsweep.HarvestSweep.LOG.warn("sweep prediction failed: {}", e.toString());
        }
        return InteractionResult.PASS;
    }

    /**
     * A stacked crop's own right-click runs on this client too and tears the plant apart until the server's answer: a
     * click the server takes over is undone at the end of its tick.
     */
    private static void keepStacked(LocalPlayer p, ClientLevel level, BlockPos clicked) {
        ConfigPayload cfg = Synced.get();
        BlockState st = level.getBlockState(clicked);
        if (cfg == null || p.isSpectator() || p.isShiftKeyDown() || !CropKind.isStacked(st)) return;
        BlockPos base = CropKind.anchor(level, clicked);
        BlockState plant = level.getBlockState(base);
        if (!CropKind.ripe(level, base, plant)) return;
        if (!Tiers.isHoe(p.getMainHandItem()) && !CropKind.handFree(p.getMainHandItem(), plant, cfg.farmItems())) return;
        for (BlockPos at : CropKind.column(level, base)) RESTORE.put(at, level.getBlockState(at));
    }

    private static void predict(LocalPlayer p, ClientLevel level, BlockPos clicked) {
        ConfigPayload cfg = Synced.get();
        if (cfg == null || !cfg.sweep() || !(Stalks.enabled() || posing()) || p.isSpectator() || p.isShiftKeyDown()) return;
        BlockState st = level.getBlockState(clicked);
        if (!CropKind.supported(st) || !CropKind.enabled(st, cfg.sugarCane(), cfg.cactus(), cfg.bamboo())) return;
        clicked = CropKind.anchor(level, clicked);
        st = level.getBlockState(clicked);
        if (!CropKind.ripe(level, clicked, st)) return;
        ItemStack main = p.getMainHandItem(), off = p.getOffhandItem();
        InteractionHand hoeHand;
        if (Tiers.isHoe(main)) hoeHand = InteractionHand.MAIN_HAND;
        else if (CropKind.handFree(main, st, cfg.farmItems()) && Tiers.isHoe(off)) hoeHand = InteractionHand.OFF_HAND;
        else return;
        int now = Stalks.ticks();
        if (now < lastStart + cfg.cooldownTicks()) return;
        ItemStack hoe = p.getItemInHand(hoeHand);
        int tier = Tiers.of(hoe);
        int d = Arc.snap(p.getXRot() > 89F ? p.yBodyRot : p.getYRot());
        boolean feet = cfg.originFeet();
        int ox = feet ? p.blockPosition().getX() : clicked.getX();
        int oz = feet ? p.blockPosition().getZ() : clicked.getZ();
        boolean right = (hoeHand == InteractionHand.MAIN_HAND) == (p.getMainArm() == HumanoidArm.RIGHT);
        List<Arc.Cell> band = Arc.cells(d, cfg.width()[tier - 1], cfg.depth()[tier - 1], ox, oz, feet ? 1 : 0, right);
        List<Arc.Cell> kept = new ArrayList<>();
        List<BlockPos> positions = new ArrayList<>();
        int yRange = cfg.yRange();
        int clickedY = clicked.getY();
        for (Arc.Cell c : band) {
            int y = Arc.pickY(clickedY, yRange, yy -> {
                BlockPos bp = new BlockPos(c.x(), yy, c.z());
                BlockState bs = level.getBlockState(bp);
                return CropKind.supported(bs) && CropKind.enabled(bs, cfg.sugarCane(), cfg.cactus(), cfg.bamboo()) && CropKind.ripe(level, bp, bs) && !Stalks.holds(bp);
            });
            if (y == Integer.MIN_VALUE) continue;
            BlockPos pos = new BlockPos(c.x(), y, c.z());
            if (!p.isWithinBlockInteractionRange(pos, 1.0)) continue;
            kept.add(c);
            positions.add(pos);
        }
        if (kept.isEmpty()) return;
        int s = swingTicks(p, hoe);
        int[] col = Arc.columnIndex(kept);
        int columns = col[col.length - 1] + 1;
        PRED.clear();
        for (int i = 0; i < kept.size(); i++) {
            int fire = now + Arc.columnTick(s, cfg.strikeStart(), cfg.strikeEnd(), col[i], columns);
            BlockPos cell = positions.get(i);
            if (!CropKind.cutByHarvest(level.getBlockState(cell))) continue;
            List<BlockPos> blocks = CropKind.column(level, cell);
            // top first: taking a lower block away first would let the client drop what rests on it
            for (int n = blocks.size() - 1; n >= 0; n--) PRED.add(new Pred(blocks.get(n), cell, n, blocks.size() - 1 - n, fire));
        }
        // the click also runs the plant's own pick on this client (age 0 at once); the ack would restore it and the wave pick it again
        if (!CropKind.cutByHarvest(st)) {
            RESTORE.put(clicked, st);
        }
        begin(hoeHand, s, Arc.contactTick(s, cfg.strikeStart()), true, now);
        dir = d;
        fromRight = right;
        p.swing(hoeHand, hoe.getInteractAnimation(), false);
        pending = true;
        deadline = now + 8 + 2 * latencyTicks();
        clicks++;
        predictedSweeps++;
        lastClickTick = now;
        lastContactTick = now + contact;
    }

    private static int latencyTicks() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.getConnection() == null || mc.player == null) return 0;
        var info = mc.getConnection().getPlayerInfo(mc.player.getUUID());
        return info == null ? 0 : (info.getLatency() + 49) / 50;
    }

    private static void begin(InteractionHand h, int s, int c, boolean pred, int now) {
        hand = h;
        swing = s;
        contact = c;
        startTick = now;
        lastStart = now;
        predicted = pred;
        lastSwing = s;
        Minecraft mc = Minecraft.getInstance();
        // in first person the wide hoe swing is the animation; Better Combat would draw a second hoe over it
        if (mc.player != null && !(mc.options.getCameraType().isFirstPerson() && posing())) BetterCombat.sweep(mc.player, h == InteractionHand.MAIN_HAND, c);
    }

    /** A sweep payload arrived: the sweeper's own client confirms or starts it late; everyone else's only feeds the stalks. */
    public static void onPayload(SweepPayload p) {
        Minecraft mc = Minecraft.getInstance();
        // a hand pick never swings the hoe pose: it only feeds the crop's animation
        if (p.single() || mc.player == null || p.sweeper() != mc.player.getId()) {
            if (!p.single() && mc.level != null && (mc.player == null || p.sweeper() != mc.player.getId())) BetterCombat.sweep(mc.level.getEntity(p.sweeper()), p.mainHand(), p.contact());
            Stalks.registerAll(p);
            return;
        }
        int now = Stalks.ticks();
        pending = false;
        if (predicted && now - startTick <= 40) {
            Iterator<Pred> it = PRED.iterator();
            while (it.hasNext()) {
                Pred pr = it.next();
                boolean listed = false;
                for (SweepPayload.Cell c : p.cells()) {
                    if (p.pos(c).equals(pr.cell)) {
                        listed = true;
                        break;
                    }
                }
                if (listed) {
                    pr.confirmed = true;
                    confirmedCells++;
                    Stalks.confirm(pr.pos);
                    // on a very fast swing the server can break the crop before our own start tick: its update then starts the stalk
                    if (!pr.fired && pr.segment == 0) for (SweepPayload.Cell c : p.cells()) if (p.pos(c).equals(pr.cell)) Stalks.register(p, c);
                } else {
                    revertedCells++;
                    Stalks.revert(pr.pos);
                    it.remove();
                }
            }
            // cells the server took that were not predicted fall from their block updates
            for (SweepPayload.Cell c : p.cells()) {
                BlockPos pos = p.pos(c);
                boolean had = false;
                for (Pred pr : PRED) if (pr.cell.equals(pos)) had = true;
                if (!had) Stalks.register(p, c);
            }
            return;
        }
        // not predicted (local check failed or the server decided differently): the pose starts now, the swing echo is vanilla's
        begin(p.mainHand() ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND, p.swing(), p.contact(), false, now);
        dir = p.dir();
        fromRight = p.fromRight();
        Stalks.registerAll(p);
    }

    public static void tick(Minecraft mc) {
        if (mc.level == null) {
            reset();
            return;
        }
        int now = Stalks.ticks();
        ClientLevel level = mc.level;
        // still the click's own tick: the use ran before this, no frame has been drawn with the early pick
        RESTORE.forEach((pos, state) -> {
            if (!level.getBlockState(pos).equals(state)) level.setBlock(pos, state, 2 | 16);
        });
        RESTORE.clear();
        if (PRED.isEmpty() && !pending) return;
        Iterator<Pred> it = PRED.iterator();
        while (it.hasNext()) {
            Pred pr = it.next();
            if (!pr.fired && now >= pr.fire) {
                pr.fired = true;
                BlockState old = level.getBlockState(pr.pos);
                if (!old.isAir() && (pr.segment > 0 || CropKind.supported(old))
                    && Stalks.startPredicted(level, pr.pos, old, CropKind.replant(old), dir, fromRight, pr.segment, pr.above)) {
                    if (pr.confirmed) Stalks.confirm(pr.pos);
                    if (lastFirstStalkTick < 0 || lastFirstStalkTick < lastClickTick) lastFirstStalkTick = now;
                } else {
                    it.remove();
                    continue;
                }
            }
            if (pr.confirmed && pr.fired && now > pr.fire + 40) it.remove();
        }
        if (pending && now > deadline) {
            pending = false;
            for (Pred pr : PRED) {
                if (!pr.confirmed) {
                    revertedCells++;
                    Stalks.revert(pr.pos);
                }
            }
            PRED.removeIf(pr -> !pr.confirmed);
        }
    }

    /** Dev: a frozen pose time for pose stills (NaN = off), on a 6-tick swing with contact at 2. */
    public static float devTau = Float.NaN;

    /** True while the sweeper's own swing is being posed by us. */
    public static boolean poseActive() {
        if (!Float.isNaN(devTau)) return true;
        // a little past our swing: vanilla's own swing of the same click can outlast it by a tick and would draw its tail
        return posing() && Stalks.ticks() - startTick < swing + 2;
    }

    public static InteractionHand hand() {
        return hand;
    }

    /** Dev: when above 0, every rendered frame advances the frozen pose time by this much (pose sweep stills). */
    public static float devStep;

    public static float tau(float partial) {
        if (!Float.isNaN(devTau)) {
            float t = devTau;
            if (devStep > 0f) devTau += devStep;
            return t;
        }
        return Stalks.ticks() + partial - startTick;
    }

    public static int swing() {
        if (!Float.isNaN(devTau)) return 6;
        return swing;
    }

    public static int contact() {
        if (!Float.isNaN(devTau)) return 2;
        return contact;
    }

    /** The server's own swing packet for a swing we already play: dropped so it cannot restart the animation. */
    public static boolean swallowEcho(int entityId) {
        Minecraft mc = Minecraft.getInstance();
        return predicted && mc.player != null && mc.player.getId() == entityId && Stalks.ticks() - startTick <= Math.max(swing, 6) + 2 * latencyTicks() + 4;
    }
}
