package io.github.profetgit.harvestsweep.selftest;

import io.github.profetgit.harvestsweep.platform.Platform;
import static io.github.profetgit.harvestsweep.selftest.Scenarios.CROP;
import static io.github.profetgit.harvestsweep.selftest.Scenarios.Y;
import static io.github.profetgit.harvestsweep.selftest.Scenarios.age;
import static io.github.profetgit.harvestsweep.selftest.Scenarios.clean;
import static io.github.profetgit.harvestsweep.selftest.Scenarios.cmd;
import static io.github.profetgit.harvestsweep.selftest.Scenarios.count;
import static io.github.profetgit.harvestsweep.selftest.Scenarios.player;
import static io.github.profetgit.harvestsweep.selftest.Scenarios.ripeField;
import static io.github.profetgit.harvestsweep.selftest.Scenarios.ripeWheat;
import static io.github.profetgit.harvestsweep.selftest.Scenarios.stand;

import io.github.profetgit.harvestsweep.Config;
import io.github.profetgit.harvestsweep.HarvestSweep;
import io.github.profetgit.harvestsweep.harvest.CropKind;
import io.github.profetgit.harvestsweep.sweep.Hook;
import io.github.profetgit.harvestsweep.sweep.Sweeps;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

/** M4 scenes (PRD 13): every crop row, game modes, block_drops, inventory full, /tick, config, feedback, 20 sweepers. */
final class Breadth {
    private static final String[] FAIL = {null};
    private static final AABB ALL = new AABB(-60, Y - 2, -10, 60, Y + 8, 120);
    private static final BlockPos CLICK = new BlockPos(0, Y + 1, 1);
    private static final String NO_FAKE = "SKIPPED: this loader has no FakePlayer class";

    private Breadth() {}

    static void add(Script s, String name) {
        switch (name) {
            case "crops" -> crops(s);
            case "modes" -> modes(s);
            case "drops" -> drops(s);
            case "inventory" -> inventory(s);
            case "tick" -> tick(s);
            case "config" -> config(s);
            case "feedback" -> feedback(s);
            case "perf20" -> perf20(s);
            default -> {
            }
        }
    }

    private static void report(Script s, String name) {
        s.check(name, mc -> {
            String f = FAIL[0];
            FAIL[0] = null;
            return f;
        });
    }

    private static ItemStack hoe() {
        return new ItemStack(Items.NETHERITE_HOE);
    }

    private static void reset(MinecraftServer srv, boolean withHoe) {
        ServerLevel l = srv.overworld();
        ServerPlayer p = player(srv);
        p.setGameMode(GameType.SURVIVAL);
        clean(l);
        stand(p);
        p.getInventory().clearContent();
        p.setItemInHand(InteractionHand.MAIN_HAND, withHoe ? hoe() : ItemStack.EMPTY);
        Sweeps.clearCooldown(p);
        Sweeps.clearMessages(p);
    }

    /** Farmland under the whole field (earlier scenes leave grass), all of it ripe wheat. */
    private static void fresh(ServerLevel l) {
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        for (int x = -10; x <= 10; x++) for (int z = 1; z <= 13; z++) l.setBlock(m.set(x, Y, z), Scenarios.farmland(), 2);
        ripeField(l, ripeWheat());
    }

    /** The band of the netherite sweep at CLICK: x -3..3, z 1..3. */
    private static int taken(ServerLevel l) {
        int n = 0;
        for (int x = -3; x <= 3; x++) for (int z = 1; z <= 3; z++) if (age(l, new BlockPos(x, Y + 1, z)) == 0) n++;
        return n;
    }

    private static int ground(ServerLevel l, Item item) {
        int n = 0;
        for (ItemEntity e : l.getEntitiesOfClass(ItemEntity.class, ALL)) if (e.getItem().is(item)) n += e.getItem().getCount();
        return n;
    }

    // ---------------------------------------------------------------------------------------------------- crops

    private static void crops(Script s) {
        Map<String, Item> expect = Map.of("wheat", Items.WHEAT, "carrots", Items.CARROT, "potatoes", Items.POTATO,
            "beetroots", Items.BEETROOT, "nether_wart", Items.NETHER_WART, "cocoa", Items.COCOA_BEANS, "melon", Items.MELON_SLICE,
            "pumpkin", Items.PUMPKIN);
        s.waitTicks(40);
        s.server(srv -> {
            ServerLevel l = srv.overworld();
            ServerPlayer p = player(srv);
            StringBuilder bad = new StringBuilder();
            int cases = 0;
            BlockPos pos = new BlockPos(10, Y + 1, -5);
            for (Scenarios.Kind k : Scenarios.KINDS) {
                for (boolean sweep : new boolean[] {false, true}) {
                    cases++;
                    String id = k.name() + (sweep ? "/hoe" : "/hand");
                    reset(srv, sweep);
                    p.connection.teleport(pos.getX() + 0.5, Y + 1, pos.getZ() + 2.5, 0, 35);
                    Scenarios.set(l, pos, k);
                    BlockState before = l.getBlockState(pos);
                    InteractionResult r = Hook.decide(p, l, pos);
                    Sweeps.finishAll(l);
                    BlockState after = l.getBlockState(pos);
                    if (!r.consumesAction()) bad.append(id).append(" result ").append(r).append(" before ").append(before).append(" ripe ").append(CropKind.ripe(l, pos, before)).append(" mode ").append(p.gameMode.getGameModeForPlayer()).append(" sneak ").append(p.isShiftKeyDown()).append(" main ").append(p.getMainHandItem()).append(" pos ").append(p.position()).append("; ");
                    if (CropKind.replants(before)) {
                        if (after.getBlock() != before.getBlock() || CropKind.ripe(l, pos, after)) bad.append(id).append(" not replanted: ").append(after).append("; ");
                        if (k.name().equals("cocoa") && after.getValue(HorizontalDirectionalBlock.FACING) != before.getValue(HorizontalDirectionalBlock.FACING)) bad.append(id).append(" cocoa lost its facing; ");
                    } else if (!after.isAir()) {
                        bad.append(id).append(" fruit still there: ").append(after).append("; ");
                    }
                    Item want = expect.get(k.name());
                    if (count(p, want) + ground(l, want) <= 0) bad.append(id).append(" gave no ").append(want).append("; ");
                    if (sweep && p.getMainHandItem().getDamageValue() != 1) bad.append(id).append(" hoe damage ").append(p.getMainHandItem().getDamageValue()).append("; ");
                    if (CropKind.replants(before)) {
                        cases++;
                        reset(srv, sweep);
                        p.connection.teleport(pos.getX() + 0.5, Y + 1, pos.getZ() + 2.5, 0, 35);
                        l.setBlock(pos, CropKind.replant(before), 2);
                        BlockState unripe = l.getBlockState(pos);
                        InteractionResult u = Hook.decide(p, l, pos);
                        if (u.consumesAction() || l.getBlockState(pos) != unripe) bad.append(id).append(" unripe was touched; ");
                    }
                }
            }
            // Silk Touch on a melon gives the block, as in vanilla
            cases++;
            reset(srv, true);
            p.connection.teleport(pos.getX() + 0.5, Y + 1, pos.getZ() + 2.5, 0, 35);
            ItemStack silk = hoe();
            silk.enchant(l.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.SILK_TOUCH), 1);
            p.setItemInHand(InteractionHand.MAIN_HAND, silk);
            Scenarios.set(l, pos, Scenarios.KINDS.get(6));
            Hook.decide(p, l, pos);
            Sweeps.finishAll(l);
            if (count(p, Items.MELON) + ground(l, Items.MELON) != 1) bad.append("silk touch melon gave ").append(count(p, Items.MELON)).append(" melon blocks; ");
            reset(srv, false);
            HarvestSweep.LOG.info("[crops] {} cases", cases);
            FAIL[0] = bad.isEmpty() ? null : bad.toString();
        });
        report(s, "crops/every_row");
    }

    // ---------------------------------------------------------------------------------------------------- modes

    private static void modes(Script s) {
        s.server(srv -> {
            ServerLevel l = srv.overworld();
            ServerPlayer p = player(srv);
            StringBuilder bad = new StringBuilder();
            // creative: free replant, no drops, no durability
            reset(srv, true);
            fresh(l);
            p.setGameMode(GameType.CREATIVE);
            InteractionResult r = Hook.decide(p, l, CLICK);
            Sweeps.finishAll(l);
            if (!r.consumesAction() || taken(l) != 21) bad.append("creative took ").append(taken(l)).append(" (").append(r).append("); ");
            if (!l.getEntitiesOfClass(ItemEntity.class, ALL).isEmpty() || count(p, Items.WHEAT) != 0) bad.append("creative got drops; ");
            if (p.getMainHandItem().getDamageValue() != 0) bad.append("creative paid durability; ");
            // adventure without can_break: protected, explained, no cost
            reset(srv, true);
            fresh(l);
            p.setGameMode(GameType.ADVENTURE);
            int started = Sweeps.sweepsStarted, msgs = Sweeps.messagesSent;
            InteractionResult a = Hook.decide(p, l, CLICK);
            Sweeps.finishAll(l);
            if (Sweeps.sweepsStarted != started || taken(l) != 0 || p.getMainHandItem().getDamageValue() != 0) bad.append("adventure sweep happened; ");
            if (Sweeps.messagesSent != msgs + 1 || !"harvestsweep.message.protected".equals(Sweeps.lastMessageKey)) bad.append("adventure message ").append(Sweeps.lastMessageKey).append("; ");
            if (!a.consumesAction()) bad.append("adventure result ").append(a).append("; ");
            // adventure, empty hand: single harvest denied too
            p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            Sweeps.clearMessages(p);
            Hook.decide(p, l, CLICK);
            if (age(l, CLICK) != 7) bad.append("adventure single harvested; ");
            // spectator: vanilla, silent
            reset(srv, true);
            fresh(l);
            p.setGameMode(GameType.SPECTATOR);
            msgs = Sweeps.messagesSent;
            InteractionResult sp = Hook.decide(p, l, CLICK);
            if (sp != InteractionResult.PASS || taken(l) != 0 || Sweeps.messagesSent != msgs) bad.append("spectator ").append(sp).append("; ");
            reset(srv, false);
            FAIL[0] = bad.isEmpty() ? null : bad.toString();
        });
        report(s, "modes/creative_adventure_spectator");
    }

    // ---------------------------------------------------------------------------------------------------- drops

    private static void drops(Script s) {
        s.server(srv -> {
            ServerLevel l = srv.overworld();
            ServerPlayer p = player(srv);
            StringBuilder bad = new StringBuilder();
            cmd(srv, "gamerule block_drops false");
            // no seeds: the start check fails, nothing is paid, no cooldown, one reason
            reset(srv, true);
            fresh(l);
            int started = Sweeps.sweepsStarted, msgs = Sweeps.messagesSent;
            InteractionResult none = Hook.decide(p, l, CLICK);
            if (Sweeps.sweepsStarted != started || taken(l) != 0 || p.getMainHandItem().getDamageValue() != 0) bad.append("sweep without seeds happened; ");
            if (Sweeps.messagesSent != msgs + 1 || !"harvestsweep.message.no_seed".equals(Sweeps.lastMessageKey)) bad.append("no-seed message ").append(Sweeps.lastMessageKey).append("; ");
            if (!none.consumesAction()) bad.append("no-seed result ").append(none).append("; ");
            // the failed start set no cooldown: with seeds the very next click sweeps
            p.getInventory().add(new ItemStack(Items.WHEAT_SEEDS, 64));
            p.getInventory().add(new ItemStack(Items.WHEAT_SEEDS, 64));
            InteractionResult ok = Hook.decide(p, l, CLICK);
            Sweeps.finishAll(l);
            if (Sweeps.sweepsStarted != started + 1 || taken(l) != 21) bad.append("retry with seeds took ").append(taken(l)).append(" (").append(ok).append("); ");
            if (count(p, Items.WHEAT_SEEDS) != 128 - 21) bad.append("seeds left ").append(count(p, Items.WHEAT_SEEDS)).append(", expected 107; ");
            if (!l.getEntitiesOfClass(ItemEntity.class, ALL).isEmpty() || count(p, Items.WHEAT) != 0) bad.append("drops with block_drops false; ");
            if (p.getMainHandItem().getDamageValue() != 1) bad.append("durability ").append(p.getMainHandItem().getDamageValue()).append("; ");
            // single harvest with block_drops false and no seeds: crop stays ripe
            reset(srv, false);
            l.setBlock(CROP, ripeWheat(), 2);
            InteractionResult single = Hook.decide(p, l, CROP);
            if (age(l, CROP) != 7 || !single.consumesAction()) bad.append("single without seeds took the crop (").append(age(l, CROP)).append("); ");
            cmd(srv, "gamerule block_drops true");
            reset(srv, false);
            FAIL[0] = bad.isEmpty() ? null : bad.toString();
        });
        report(s, "drops/block_drops_off");
        s.server(srv -> {
            ServerLevel l = srv.overworld();
            StringBuilder bad = new StringBuilder();
            // another mod's crop XP (addon experiencedcrops) comes on top of ours
            boolean other = Platform.get().isModLoaded("experienced_crops");
            Config cfg = Config.get();
            for (boolean on : new boolean[] {false, true}) {
                cfg.cropXp = on;
                cfg.xpChance = 100;
                cfg.xpAmount = 3;
                for (boolean hoe : new boolean[] {false, true}) {
                    reset(srv, hoe);
                    fresh(l);
                    l.getEntitiesOfClass(ExperienceOrb.class, ALL).forEach(ExperienceOrb::discard);
                    Hook.decide(player(srv), l, hoe ? CLICK : CROP);
                    Sweeps.finishAll(l);
                    int orbs = l.getEntitiesOfClass(ExperienceOrb.class, ALL).size();
                    if (orbs > 0 != (on || other)) bad.append("xp ").append(on).append(hoe ? " sweep: " : " hand: ").append(orbs).append(" orbs; ");
                }
            }
            l.getEntitiesOfClass(ExperienceOrb.class, ALL).forEach(ExperienceOrb::discard);
            cfg.cropXp = false;
            cfg.xpChance = 50;
            cfg.xpAmount = 1;
            reset(srv, false);
            FAIL[0] = bad.isEmpty() ? null : bad.toString();
        });
        report(s, Platform.get().isModLoaded("experienced_crops") ? "drops/xp_with_experienced_crops" : "drops/xp");
    }

    // ---------------------------------------------------------------------------------------------------- inventory

    private static void inventory(Script s) {
        List<ItemEntity> left = new ArrayList<>();
        s.server(srv -> {
            ServerLevel l = srv.overworld();
            ServerPlayer p = player(srv);
            StringBuilder bad = new StringBuilder();
            reset(srv, true);
            fresh(l);
            for (int i = 1; i < 36; i++) p.getInventory().setItem(i, new ItemStack(Items.COBBLESTONE, 64));
            int msgs = Sweeps.messagesSent;
            Hook.decide(p, l, CLICK);
            Sweeps.finishAll(l);
            if (taken(l) != 21) bad.append("sweep took ").append(taken(l)).append("; ");
            if (Sweeps.messagesSent != msgs + 1 || !"harvestsweep.message.inventory_full".equals(Sweeps.lastMessageKey)) bad.append("full messages ").append(Sweeps.messagesSent - msgs).append(" last ").append(Sweeps.lastMessageKey).append("; ");
            int wheat = ground(l, Items.WHEAT);
            if (wheat < 10 || count(p, Items.WHEAT) != 0) bad.append("wheat on ground ").append(wheat).append(", in inventory ").append(count(p, Items.WHEAT)).append("; ");
            left.addAll(l.getEntitiesOfClass(ItemEntity.class, ALL));
            ServerPlayer fake = Platform.get().testFakePlayer(l);
            if (fake == null) {
                SelfTest.record("inventory/owned_item_refuses_others", true, NO_FAKE);
            } else {
                ItemEntity probe = left.getFirst();
                int before = probe.getItem().getCount();
                probe.playerTouch(fake);
                if (probe.getItem().getCount() != before) bad.append("another player took an owned item at once; ");
            }
            FAIL[0] = bad.isEmpty() ? null : bad.toString();
        });
        report(s, "inventory/full_message_and_drops_stay");
        boolean[] skipped = {false};
        s.waitTicks(48).server(srv -> {
            ServerLevel l = srv.overworld();
            ServerPlayer fake = Platform.get().testFakePlayer(l);
            if (fake == null) {
                skipped[0] = true;
            } else {
                ItemEntity probe = left.getFirst();
                int before = probe.getItem().getCount();
                probe.playerTouch(fake);
                FAIL[0] = probe.getItem().getCount() < before || probe.isRemoved() ? null : "owner not cleared after 48 ticks";
            }
            reset(srv, false);
        });
        s.run(mc -> {
            String f = FAIL[0];
            FAIL[0] = null;
            SelfTest.record("inventory/owner_cleared_after_40_ticks", f == null, f != null ? f : skipped[0] ? NO_FAKE : "ok");
        });
    }

    // ---------------------------------------------------------------------------------------------------- tick

    private static void tick(Script s) {
        int[] state = new int[2];
        s.server(srv -> {
            ServerLevel l = srv.overworld();
            reset(srv, true);
            fresh(l);
            cmd(srv, "tick freeze");
            state[0] = Sweeps.sweepsStarted;
            Hook.decide(player(srv), l, CLICK);
        }).waitTicks(15).server(srv -> {
            ServerLevel l = srv.overworld();
            String f = null;
            if (Sweeps.sweepsStarted != state[0] + 1) f = "sweep did not start while frozen";
            else if (taken(l) != 0 || Sweeps.pendingWaves(l) != 1) f = "wave ran while frozen: taken " + taken(l) + ", pending " + Sweeps.pendingWaves(l);
            FAIL[0] = f;
            cmd(srv, "tick step 12");
        });
        report(s, "tick/freeze_pauses_wave");
        s.waitTicks(20).server(srv -> {
            ServerLevel l = srv.overworld();
            FAIL[0] = taken(l) == 21 && Sweeps.pendingWaves(l) == 0 ? null : "step did not run the wave: taken " + taken(l) + ", pending " + Sweeps.pendingWaves(l);
            cmd(srv, "tick unfreeze");
            reset(srv, true);
            fresh(l);
            cmd(srv, "tick rate 4");
            Hook.decide(player(srv), l, CLICK);
            state[1] = (int) l.getGameTime();
        });
        report(s, "tick/step_runs_wave");
        s.waitTicks(60).server(srv -> {
            ServerLevel l = srv.overworld();
            long game = l.getGameTime() - state[1];
            String f = taken(l) == 21 && Sweeps.pendingWaves(l) == 0 ? null : "slow rate left the wave unfinished: taken " + taken(l) + ", pending " + Sweeps.pendingWaves(l);
            if (f == null && game < 6) f = "game time advanced only " + game + " ticks";
            if (f == null && l.tickRateManager().tickrate() != 4.0F) f = "tick rate is " + l.tickRateManager().tickrate();
            FAIL[0] = f;
            cmd(srv, "tick rate 20");
            reset(srv, false);
        });
        report(s, "tick/rate_runs_wave");
    }

    // ---------------------------------------------------------------------------------------------------- config

    private static void config(Script s) {
        s.server(srv -> {
            StringBuilder bad = new StringBuilder();
            Path file = Platform.get().configDir().resolve("harvestsweep.json");
            try {
                Files.writeString(file, "{\"width\":[4,9,0,2,100],\"cooldownTicks\":-5,\"maxCropsPerSweep\":999,\"arcOrigin\":\"banana\",\"yRange\":9,\"durabilityPerSweep\":50}");
                cmd(srv, "harvestsweep reload");
                Config c = Config.get();
                if (c.width.length != 7 || c.width[5] != 3 || c.width[6] != 9 || c.width[0] != 3 || c.width[1] != 9 || c.width[2] != 1 || c.width[3] != 1 || c.width[4] != 9) bad.append("widths ").append(java.util.Arrays.toString(c.width)).append("; ");
                if (!java.util.Arrays.equals(c.depth, new int[] {1, 2, 2, 3, 3, 1, 2})) bad.append("missing depth not defaulted ").append(java.util.Arrays.toString(c.depth)).append("; ");
                if (c.cooldownTicks != 0 || c.yRange != 3 || c.durabilityPerSweep != 10) bad.append("clamps ").append(c.cooldownTicks).append('/').append(c.yRange).append('/').append(c.durabilityPerSweep).append("; ");
                if (!"clicked".equals(c.arcOrigin)) bad.append("origin ").append(c.arcOrigin).append("; ");
                if (!c.single || !c.sweep || c.fakePlayers || !c.replantFromInventory) bad.append("missing booleans not defaulted; ");
                String disk = Files.readString(file);
                if (!disk.contains("\"version\": " + Config.VERSION) || !disk.contains("\"single\"") || !disk.contains("\"depth\"")) bad.append("file not rewritten with version and defaults; ");
                // wrong array length: defaults for that array
                Files.writeString(file, "{\"version\":1,\"width\":[3,3],\"depth\":[9,9,9,9,9,9]}");
                cmd(srv, "harvestsweep reload");
                if (!java.util.Arrays.equals(Config.get().width, new int[] {3, 3, 5, 5, 7, 3, 3}) || !java.util.Arrays.equals(Config.get().depth, new int[] {1, 2, 2, 3, 3, 1, 2})) bad.append("bad array lengths not defaulted; ");
                // unreadable file: defaults, no crash
                Files.writeString(file, "this is { not json");
                cmd(srv, "harvestsweep reload");
                if (Config.get().cooldownTicks != 10 || Config.get().width[4] != 7) bad.append("corrupt file did not give defaults; ");
                // a live tune is saved and survives a reload
                cmd(srv, "harvestsweep tune cooldown 12");
                cmd(srv, "harvestsweep tune bogus 1");
                cmd(srv, "harvestsweep tune cooldown abc");
                cmd(srv, "harvestsweep reload");
                if (Config.get().cooldownTicks != 12) bad.append("tuned value lost on reload; ");
                cmd(srv, "harvestsweep tune cooldown 10");
            } catch (IOException e) {
                bad.append(e);
            }
            FAIL[0] = bad.isEmpty() ? null : bad.toString();
        });
        report(s, "config/clamp_reload_merge");
        s.server(srv -> {
            ServerLevel l = srv.overworld();
            StringBuilder bad = new StringBuilder();
            BlockPos at = new BlockPos(6, 101, -4);
            BlockState before = l.getBlockState(at);
            if (Config.get().noTrample) bad.append("not off by default; ");
            for (boolean on : new boolean[] {true, false}) {
                cmd(srv, "harvestsweep tune noTrample " + on);
                l.setBlock(at, Blocks.FARMLAND.defaultBlockState(), 2);
                // far enough that vanilla's roll always tramples, short enough not to hurt
                Blocks.FARMLAND.fallOn(l, l.getBlockState(at), at, player(srv), 2);
                boolean trampled = !l.getBlockState(at).is(Blocks.FARMLAND);
                if (trampled == on) bad.append("option ").append(on).append(", trampled ").append(trampled).append("; ");
            }
            l.setBlock(at, before, 2);
            FAIL[0] = bad.isEmpty() ? null : bad.toString();
        });
        report(s, "config/no_trample");
    }

    // ---------------------------------------------------------------------------------------------------- feedback

    private static void feedback(Script s) {
        s.server(srv -> {
            ServerLevel l = srv.overworld();
            ServerPlayer p = player(srv);
            StringBuilder bad = new StringBuilder();
            var holder = srv.getAdvancements().get(HarvestSweep.id("clean_sweep"));
            if (holder == null) {
                FAIL[0] = "advancement harvestsweep:clean_sweep not loaded";
                return;
            }
            cmd(srv, "advancement revoke " + p.getScoreboardName() + " only harvestsweep:clean_sweep");
            // a single harvest does not grant it
            reset(srv, false);
            l.setBlock(CROP, ripeWheat(), 2);
            Hook.decide(p, l, CROP);
            if (p.getAdvancements().getOrStartProgress(holder).isDone()) bad.append("single harvest granted Clean Sweep; ");
            // a sweep does: one thump, one sculk event, a break sound for every third crop
            reset(srv, true);
            fresh(l);
            Sweeps.sweepSounds = Sweeps.breakSounds = Sweeps.gameEvents = 0;
            Hook.decide(p, l, CLICK);
            Sweeps.finishAll(l);
            if (taken(l) != 21) bad.append("took ").append(taken(l)).append("; ");
            if (Sweeps.sweepSounds != 1) bad.append(Sweeps.sweepSounds).append(" sweep sounds; ");
            if (Sweeps.gameEvents != 1) bad.append(Sweeps.gameEvents).append(" game events for one sweep; ");
            if (Sweeps.breakSounds != 7) bad.append(Sweeps.breakSounds).append(" break sounds for 21 crops, expected 7; ");
            if (!p.getAdvancements().getOrStartProgress(holder).isDone()) bad.append("Clean Sweep not granted; ");
            // clicking the crop of a pending wave again: nothing ripe in reach, explained once
            reset(srv, true);
            fresh(l);
            Hook.decide(p, l, CLICK);
            Sweeps.clearCooldown(p);
            int started = Sweeps.sweepsStarted, msgs = Sweeps.messagesSent;
            Hook.decide(p, l, CLICK);
            Hook.decide(p, l, CLICK);
            if (Sweeps.sweepsStarted != started) bad.append("second sweep started on claimed crops; ");
            if (Sweeps.messagesSent != msgs + 1 || !"harvestsweep.message.nothing_ripe".equals(Sweeps.lastMessageKey)) bad.append("nothing-ripe messages ").append(Sweeps.messagesSent - msgs).append(" last ").append(Sweeps.lastMessageKey).append("; ");
            Sweeps.finishAll(l);
            if (Sweeps.lastMessage == null || !(Sweeps.lastMessage.getContents() instanceof TranslatableContents tc) || tc.getFallback() == null) bad.append("message has no fallback text; ");
            // fake players: off by default, single only when on
            ServerPlayer fake = Platform.get().testFakePlayer(l);
            if (fake == null) SelfTest.record("feedback/fake_player", true, NO_FAKE);
            else fakePlayer(l, fake, bad);
            reset(srv, false);
            FAIL[0] = bad.isEmpty() ? null : bad.toString();
        });
        report(s, "feedback/sounds_event_advancement_messages_fakeplayer");
        int[] started = new int[1];
        s.server(srv -> {
            ServerLevel l = srv.overworld();
            reset(srv, true);
            fresh(l);
            started[0] = Sweeps.sweepsStarted;
            Hook.decide(player(srv), l, CLICK);
            Sweeps.finishAll(l);
            fresh(l);
            // inside the 10-tick cooldown: refused silently, nothing paid
            InteractionResult again = Hook.decide(player(srv), l, new BlockPos(0, Y + 1, 4));
            String f = null;
            if (Sweeps.sweepsStarted != started[0] + 1 || !again.consumesAction()) f = "cooldown: second sweep result " + again + ", started " + (Sweeps.sweepsStarted - started[0]);
            else if (player(srv).getMainHandItem().getDamageValue() != 1) f = "cooldown: durability " + player(srv).getMainHandItem().getDamageValue();
            FAIL[0] = f;
        });
        report(s, "feedback/cooldown_blocks");
        s.waitTicks(14).server(srv -> {
            ServerLevel l = srv.overworld();
            Hook.decide(player(srv), l, new BlockPos(0, Y + 1, 4));
            Sweeps.finishAll(l);
            FAIL[0] = Sweeps.sweepsStarted == started[0] + 2 ? null : "no sweep after the cooldown";
            reset(srv, false);
        });
        report(s, "feedback/cooldown_expires");
    }

    private static void fakePlayer(ServerLevel l, ServerPlayer fake, StringBuilder bad) {
        Config cfg = Config.get();
        fake.setPos(0.5, Y + 1, -0.5);
        fake.setGameMode(GameType.SURVIVAL);
        l.setBlock(CROP, ripeWheat(), 2);
        fake.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        if (Hook.decide(fake, l, CROP) != InteractionResult.PASS || age(l, CROP) != 7) bad.append("fake player harvested with fakePlayers off; ");
        cfg.fakePlayers = true;
        fresh(l);
        fake.setItemInHand(InteractionHand.MAIN_HAND, hoe());
        InteractionResult fr = Hook.decide(fake, l, CROP);
        Sweeps.finishAll(l);
        if (!fr.consumesAction() || age(l, CROP) != 0 || age(l, CROP.east()) != 7) bad.append("fake player on: single expected, got ").append(fr).append(" east ").append(age(l, CROP.east())).append("; ");
        cfg.fakePlayers = false;
        fake.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
    }

    // ---------------------------------------------------------------------------------------------------- perf20

    private static final int FX0 = -25, FZ0 = 40, SIZE = 50;

    private static void perf20(Script s) {
        List<Double> maxes = new ArrayList<>();
        int rounds = 8, warm = 3;
        s.server(srv -> {
            cmd(srv, "forceload add -32 32 32 96");
        }).until("perf field chunks", 1200, mc -> {
            ServerLevel l = mc.getSingleplayerServer().overworld();
            for (int[] c : new int[][] {{FX0, FZ0}, {FX0 + SIZE, FZ0}, {FX0, FZ0 + SIZE}, {FX0 + SIZE, FZ0 + SIZE}}) if (!l.hasChunkAt(new BlockPos(c[0], Y, c[1]))) return false;
            return true;
        }).server(srv -> {
            ServerLevel l = srv.overworld();
            BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
            for (int x = FX0 - 8; x < FX0 + SIZE + 8; x++) {
                for (int z = FZ0 - 8; z < FZ0 + SIZE + 8; z++) {
                    l.setBlock(m.set(x, Y - 1, z), Blocks.STONE.defaultBlockState(), 2);
                    boolean field = x >= FX0 && x < FX0 + SIZE && z >= FZ0 && z < FZ0 + SIZE;
                    l.setBlock(m.set(x, Y, z), field ? Scenarios.farmland() : Blocks.STONE.defaultBlockState(), 2);
                    for (int y = Y + 1; y <= Y + 3; y++) l.setBlock(m.set(x, y, z), Blocks.AIR.defaultBlockState(), 2);
                }
            }
        }).waitTicks(40);
        for (int round = 0; round < rounds; round++) {
            int r = round;
            s.server(srv -> {
                ServerLevel l = srv.overworld();
                ServerPlayer p = player(srv);
                clean(l);
                p.setGameMode(GameType.SURVIVAL);
                cmd(srv, "gamerule block_drops false");
                p.getInventory().clearContent();
                p.setItemInHand(InteractionHand.MAIN_HAND, hoe());
                for (int i = 1; i < 9; i++) p.getInventory().setItem(i, new ItemStack(Items.WHEAT_SEEDS, 64));
                BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
                for (int x = FX0; x < FX0 + SIZE; x++) for (int z = FZ0; z < FZ0 + SIZE; z++) l.setBlock(m.set(x, Y + 1, z), ripeWheat(), 2);
                int before = Sweeps.sweepsStarted;
                for (int i = 0; i < 20; i++) {
                    int sx = FX0 + 5 + (i % 5) * 9, sz = FZ0 + 4 + (i / 5) * 11;
                    p.connection.teleport(sx + 0.5, Y + 1, sz - 1.5, 0, 35);
                    Sweeps.clearCooldown(p);
                    p.setItemInHand(InteractionHand.MAIN_HAND, hoe());
                    Hook.decide(p, l, new BlockPos(sx, Y + 1, sz));
                }
                if (Sweeps.sweepsStarted - before != 20) FAIL[0] = "only " + (Sweeps.sweepsStarted - before) + " of 20 sweeps started";
                if (Sweeps.pendingWaves(l) != 20) FAIL[0] = "pending waves " + Sweeps.pendingWaves(l);
                Sweeps.maxWaveNanos = 0;
                Sweeps.totalWaveNanos = 0;
                Sweeps.waveTicks = 0;
            }).waitTicks(14).server(srv -> {
                ServerLevel l = srv.overworld();
                if (r >= warm) maxes.add(Sweeps.maxWaveNanos / 1e6);
                HarvestSweep.LOG.info("[perf20] round {} max tick {} ms, wave ticks {}, pending {}", r, Sweeps.maxWaveNanos / 1e6, Sweeps.waveTicks, Sweeps.pendingWaves(l));
                if (Sweeps.pendingWaves(l) != 0 && FAIL[0] == null) FAIL[0] = "waves still pending after 14 ticks";
                if (r == rounds - 1) {
                    cmd(srv, "gamerule block_drops true");
                    reset(srv, false);
                    int cropsGone = 0;
                    for (int x = FX0; x < FX0 + SIZE; x++) for (int z = FZ0; z < FZ0 + SIZE; z++) if (age(l, new BlockPos(x, Y + 1, z)) == 0) cropsGone++;
                    if (cropsGone != 20 * 21 && FAIL[0] == null) FAIL[0] = "harvested " + cropsGone + " crops, expected 420";
                }
            });
        }
        s.server(srv -> {
            maxes.sort(null);
            double worst = maxes.isEmpty() ? 99 : maxes.getLast(), median = maxes.isEmpty() ? 99 : maxes.get(maxes.size() / 2);
            String f = FAIL[0];
            FAIL[0] = null;
            SelfTest.record("perf20/twenty_sweepers_ms_per_tick", f == null && worst <= 4.0,
                String.format("20 concurrent netherite waves (420 crops), worst tick median %.3f ms, max %.3f ms over %d rounds (limit 4.0)%s", median, worst, maxes.size(), f == null ? "" : "; " + f));
        });
    }
}
