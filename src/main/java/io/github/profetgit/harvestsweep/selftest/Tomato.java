package io.github.profetgit.harvestsweep.selftest;

import static io.github.profetgit.harvestsweep.selftest.Scenarios.Y;
import static io.github.profetgit.harvestsweep.selftest.Scenarios.clean;
import static io.github.profetgit.harvestsweep.selftest.Scenarios.count;
import static io.github.profetgit.harvestsweep.selftest.Scenarios.player;
import static io.github.profetgit.harvestsweep.selftest.Scenarios.stand;

import io.github.profetgit.harvestsweep.client.anim.Stalks;
import io.github.profetgit.harvestsweep.sweep.Hook;
import io.github.profetgit.harvestsweep.sweep.Sweeps;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/** Scene {@code tomato}: Farmer's Delight tomato vines pick themselves and stay; the client must not animate a cut (needs the addon "farmersdelight"). */
final class Tomato {
    private static final String[] FAIL = {null};
    private static final AABB ALL = new AABB(-30, Y - 2, -10, 30, Y + 8, 30);
    private static final BlockPos AT = new BlockPos(0, Y + 1, 1);
    private static final java.util.List<Integer> AGES = new java.util.ArrayList<>();
    private static final BlockPos[] ROPE = {new BlockPos(-3, Y + 1, 2), new BlockPos(3, Y + 1, 2)};

    private Tomato() {
    }

    private static Block block(String path) {
        for (Block b : BuiltInRegistries.BLOCK) if (BuiltInRegistries.BLOCK.getKey(b).toString().equals(path)) return b;
        return null;
    }

    private static Item item(String path) {
        for (Item i : BuiltInRegistries.ITEM) if (BuiltInRegistries.ITEM.getKey(i).toString().equals(path)) return i;
        return null;
    }

    private static BlockState state(Block b, int age) {
        BlockState s = b.defaultBlockState();
        for (var p : s.getProperties()) if (p instanceof IntegerProperty ip && p.getName().equals("age")) s = s.setValue(ip, age);
        return s;
    }

    private static int age(BlockState s) {
        for (var p : s.getProperties()) if (p instanceof IntegerProperty ip && p.getName().equals("age")) return s.getValue(ip);
        return -1;
    }

    private static boolean rope(BlockPos at) {
        return at.equals(ROPE[0]) || at.equals(ROPE[1]);
    }

    private static void field(ServerLevel l, Block vine, Block onRope, int age) {
        for (int x = -10; x <= 10; x++) for (int z = 1; z <= 13; z++) {
            l.setBlock(new BlockPos(x, Y + 2, z), Blocks.AIR.defaultBlockState(), 2 | 16);
            l.setBlock(new BlockPos(x, Y + 1, z), Blocks.AIR.defaultBlockState(), 2 | 16);
            l.setBlock(new BlockPos(x, Y, z), Scenarios.farmland(), 2 | 16);
        }
        for (int x = -4; x <= 4; x++) for (int z = 1; z <= 4; z++) {
            BlockPos at = new BlockPos(x, Y + 1, z);
            l.setBlock(at, state(rope(at) ? onRope : vine, age), 2 | 16);
        }
    }

    private static void reset(net.minecraft.server.MinecraftServer srv, ItemStack held) {
        ServerPlayer p = player(srv);
        p.setGameMode(GameType.SURVIVAL);
        clean(srv.overworld());
        stand(p);
        p.getInventory().clearContent();
        p.setItemInHand(InteractionHand.MAIN_HAND, held);
        Sweeps.clearCooldown(p);
        Sweeps.clearMessages(p);
    }

    private static int have(ServerLevel l, ServerPlayer p, Item item) {
        int n = count(p, item);
        for (ItemEntity e : l.getEntitiesOfClass(ItemEntity.class, ALL)) if (e.getItem().is(item)) n += e.getItem().getCount();
        return n;
    }

    /** Every cell is still its own vine block, either picked (age 0) or untouched (age 3); counts the picked ones, rope vines too. */
    private static String tally(net.minecraft.world.level.Level l, Block vine, Block onRope, int[] out) {
        for (int x = -4; x <= 4; x++) for (int z = 1; z <= 4; z++) {
            BlockPos at = new BlockPos(x, Y + 1, z);
            BlockState s = l.getBlockState(at);
            int a = age(s);
            if (!s.is(rope(at) ? onRope : vine) || (a != 0 && a != 3)) return "vine gone or wrong at " + x + "," + z + ": " + s;
            if (a == 0) out[0]++;
        }
        return null;
    }

    static void add(Script s) {
        s.waitTicks(20);
        s.server(srv -> {
            Block vine = block("farmersdelight:tomatoes"), onRope = block("farmersdelight:tomatoes_on_rope");
            Item tomato = item("farmersdelight:tomato");
            if (vine == null || onRope == null || tomato == null) {
                FAIL[0] = "Farmer's Delight is not loaded";
                return;
            }
            ServerLevel l = srv.overworld();
            ServerPlayer p = player(srv);
            StringBuilder bad = new StringBuilder();

            reset(srv, new ItemStack(Items.IRON_HOE));
            field(l, vine, onRope, 3);
            var r = Hook.decide(p, l, AT);
            Sweeps.finishAll(l);
            int[] n = new int[1];
            String broken = tally(l, vine, onRope, n);
            if (broken != null) bad.append("hoe: ").append(broken).append("; ");
            int got = have(l, p, tomato);
            if (!r.consumesAction() || n[0] < 10 || got < n[0]) bad.append("hoe gave ").append(got).append(" tomatoes (").append(r).append("); ");
            FAIL[0] = bad.isEmpty() ? null : bad.toString();
        });
        s.check("tomato/server", mc -> {
            String f = FAIL[0];
            FAIL[0] = null;
            return f;
        });
        s.server(srv -> {
            Block vine = block("farmersdelight:tomatoes"), onRope = block("farmersdelight:tomatoes_on_rope");
            if (vine == null || onRope == null) return;
            Scenarios.cmd(srv, "time set 6000");
            reset(srv, new ItemStack(Items.NETHERITE_HOE));
            field(srv.overworld(), vine, onRope, 3);
            player(srv).connection.teleport(0.5, Y + 1, -1.8, 0, 36);
        }).waitTicks(60).run(mc -> {
            io.github.profetgit.harvestsweep.client.ClientConfig.get().harvestAnimation = "pop";
            Stalks.reset();
            Stalks.started = Stalks.finished = 0;
            Stalks.fruitPops = Stalks.fruitFlights = Stalks.hopsOnRipe = Stalks.pickupGaps = 0;
            Stalks.releasedAt.clear();
            Stalks.releaseVy.clear();
        });
        s.capture("tomato_sweep", 90);
        s.waitTicks(6).run(mc -> {
            AGES.clear();
            AGES.add(age(mc.level.getBlockState(AT)));
            mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(AT), Direction.UP, AT, false));
        });
        // the click's own tick ends with the sweeper's restore; frames are only drawn after it
        s.waitTicks(2).each(98, mc -> AGES.add(age(mc.level.getBlockState(AT))));
        s.check("tomato/client", mc -> {
            Block vine = block("farmersdelight:tomatoes"), onRope = block("farmersdelight:tomatoes_on_rope");
            if (vine == null || onRope == null) return "Farmer's Delight is not loaded";
            int[] n = new int[1];
            String broken = tally(mc.level, vine, onRope, n);
            if (broken != null) return broken;
            if (n[0] < 10) return "only " + n[0] + " vines picked";
            if (Stalks.started != 0 || Stalks.live() != 0) return "stalks started for own-harvest vines: " + Stalks.started + " live " + Stalks.live();
            if (Stalks.fruitPops < n[0]) return "fruit popped for " + Stalks.fruitPops + " of " + n[0] + " picked vines";
            if (Stalks.fruitFlights < n[0]) return "pickup flights after the hop: " + Stalks.fruitFlights + " of " + n[0] + " picked vines";
            if (Stalks.hopsOnRipe != 0) return Stalks.hopsOnRipe + " fruit hopped while its vine still showed ripe fruit";
            for (int t : Stalks.releasedAt) if (t != 6) return "pickup flight " + t + " ticks after the hop started (want 6): " + Stalks.releasedAt;
            if (Stalks.pickupGaps != 0) return Stalks.pickupGaps + " fruit had no entity when its pickup particle had to take over (a blink)";
            for (double vy : Stalks.releaseVy) if (Math.abs(vy) > 0.06) return "pickup flight starts while the fruit still moves (vy " + vy + "), not at the top of the hop: " + Stalks.releaseVy;
            return null;
        });
        s.check("tomato/flicker", mc -> {
            java.util.List<Integer> changes = new java.util.ArrayList<>();
            for (int a : AGES) if (changes.isEmpty() || changes.get(changes.size() - 1) != a) changes.add(a);
            if (changes.size() != 2 || changes.get(0) != 3 || changes.get(1) != 0) return "clicked vine flickered, ages over time " + changes + " (want [3, 0])";
            return null;
        });
    }
}
