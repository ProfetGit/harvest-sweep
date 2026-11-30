# Harvest Sweep — PRD

Status: draft (2026-10-29). Mod id `harvestsweep` (final), package
`io.github.profetgit.harvestsweep`. Tracker: `STATUS.md`. Draft: `docs/draft-v1.md`.

## 1. Summary
Right-click a ripe crop to pick it and replant it; swing a hoe and a whole band of the field falls in one scythe
pass. The moment: at golden hour the player swings a netherite hoe across ripe wheat. The stalks fall left to right
as the blade passes, the drops fly into the player and seedlings sprout behind. Vanilla has no crop harvest on
right-click (only berry bushes and cave vines). RightClickHarvest (13.5M downloads, 26.3) already harvests on
right-click with a hoe radius by tier. Our edge is the feel and nothing else: a real sweep across the view, a wave
timed to the blade, drops that fly in, the original seedling hidden until the stalk has fallen, and no library
dependencies. Fabric 26.3. The server runs the mechanic, so vanilla clients get all of it; clients that have the
mod also get the animation.

## 2. Changes from the draft
The draft was one line: "Right click crop harvest mod, maybe with hoe it takes a larger area?"
- As written it is RightClickHarvest, which ships both halves (its "Harvest in Radius" is on by default). A copy
  would compete with 13.5M downloads on equal terms. → The edge moves to feel and filmability (§4, §5.4-5.6).
- "Larger area" around the clicked crop is a square. It reaches behind the player and takes crops they can't see,
  plus decorative pumpkins and melons. → An arc in front of the player, growing with the hoe tier (§5.2). Pumpkins
  and melons count only when a stem is attached (§5.3).
- "Right click" with any item in hand would steal the click from eating, shields, bows, bone meal and building
  next to the field. → Only an empty main hand or a hoe harvests. Every other item and sneak + right-click keep
  vanilla behaviour (§5.1).
- "Crop" includes plants that are flowers once grown (torchflower, pitcher) and drop no seed, plus sugar cane,
  cactus and bamboo, which sit in builds. → 1.0 takes farmland crops, nether wart, cocoa and stem fruit only
  (§5.3, §15, §16).

## 3. Decisions
| Topic | Choice | Date |
|---|---|---|
| Variant | Scythe sweep (feel-first) over a plain RightClickHarvest clone | 2026-10-29 |
| Sides | Server runs the mechanic; client optional for the animation | 2026-10-29 |
| Hoe area | Arc in front of the player, grows by tier | 2026-10-29 |
| Platform | Minecraft 26.3, Fabric only for 1.0 | 2026-10-29 |
| Name | Harvest Sweep, id `harvestsweep` | 2026-10-29 |

The bet: M1 alone delivers the draft (right-click harvest plus a bigger hoe area). M2-M3 are the edge (falling
stalks, first-person sweep). If neither stalk approach in M2 is clean, you decide whether the rest is worth
publishing.

My calls, open to veto:
- Harvest triggers only by the hand table in §5.1: an empty main hand (single crop) or a hoe (sweep). Seeds, food
  and blocks in the main hand keep vanilla behaviour.
- Creative follows vanilla breaking: harvest and replant, no drops, no durability.
- Sugar cane, cactus, bamboo and berry bushes are left out of 1.0 (§15). The sweep takes farmland crops, nether
  wart, cocoa and stem fruit.
- Cooldown between sweeps: 10 ticks, with no item-cooldown overlay on the hoe.
- Fake players (Create deployers and similar): off by default for both single harvest and sweep.
- No line-of-sight check. The arc is clamped to reach, and claims cover neighbours' land.
- Advancement "Clean Sweep" in the Husbandry tab on the first sweep.

## 4. Pillars
1. **Nothing lost, nothing duped.** Yield = drops minus the replant seed. Over 1,000 harvests per crop type the
   yield stays within 4σ of the vanilla loot table's expectation for the same tool. Spamming a sweep 20 times on
   one field harvests each crop once. Nothing changes except harvested crops and the stems of harvested fruit.
   Measured by the ModTest scenes `yield`, `spam` and `decor` (§13).
2. **The beat reads.** Timings are fractions of the player's swing length S (6 ticks for a hoe, scaled by Haste and
   Mining Fatigue). The blade makes contact at 0.4 S. The wave spans the strike, 0.4-0.7 S, and never runs shorter
   than 3 ticks. Swing, fall, items and seedlings finish within 1.5 s. At 100 ms round trip, the sweeper's first
   stalk moves ≤ 1 tick after their own blade contact. Measured by probe timestamps in scene `beat` (Haste 0-5,
   Fatigue 0-3) and by `mp.py` with injected latency.
3. **Vanilla clients get the full mechanic.** On a dedicated server, a vanilla client harvests and sweeps with
   no side effect: no eaten food, no thrown pearl, no block placed from the offhand, also with packets split across
   ticks. Its own arm swings. Measured by `dev/server/mp.py` with one vanilla client, one modded client and
   injected jitter.
4. **Cheap and clean.** A 21-crop netherite sweep costs ≤ 0.2 ms of server time per wave tick. 20 players sweeping
   at once cost ≤ 4 ms per tick. 21 animated crops cost ≤ 0.5 ms of client frame time on Sodium. `wb img flicker`
   is clean across three sweeps with Sodium and with Iris + Complementary. Measured in scene `perf` and on captured
   frames.

## 5. Features (1.0)

### 5.1 Hand table and single harvest
Right-click on a ripe supported crop (§5.3), not sneaking:

| Main hand \ Offhand | empty | hoe | anything else |
|---|---|---|---|
| empty | single harvest | sweep with the offhand hoe | single harvest (offhand follow-up refused) |
| hoe | sweep | sweep (main hoe) | sweep (offhand follow-up refused) |
| anything else | vanilla | vanilla | vanilla |
The M1 `hands` scene generates its cases from this table.

- Single harvest = harvest and replant one crop. The result is `SUCCESS_SERVER`, so the server tells the sender to
  swing: plain `SUCCESS` is a predicted swing and a vanilla client, which predicted PASS, would never swing.
- Sneak + right-click always does what vanilla does. The mod checks `isShiftKeyDown` itself, because vanilla
  skips block use on sneak only when the hand holds something.
- Spectators and blocks of disabled features are rejected by the mod itself: Fabric's `UseBlockCallback` runs
  before vanilla's own checks for those.
- The mod acts in the main-hand pass only. A vanilla client predicts PASS and then sends offhand use-on-block and
  use-item packets, which would place an offhand torch or eat offhand bread. For 2 ticks after a harvest, that
  connection's offhand use packets are refused, and the block and both hand slots are resent so nothing stays
  predicted.
- Unripe crop: vanilla.
- Sound and particles are vanilla: one crop-break sound and the vanilla break particles.
- Holding right-click repeats every 4 ticks, as in vanilla, so the player can walk down a row and pick it.

### 5.2 Hoe sweep (right-click, hoe)
- Who sweeps: the hand table (§5.1). Hoes are `#minecraft:hoes`. The sweep uses that hoe's enchantments and
  durability.
- The arc is a band perpendicular to the player's yaw snapped to 8 directions, centred on the clicked crop and
  reaching away from the player. The clicked crop is always in it. On diagonals the band is rasterised to the
  block centres inside the rotated rectangle. Server and client use one shared function. Looking straight down
  uses the body yaw.
  Riding (horse, camel) works with the rider's yaw; the mount doesn't move.
- Arc size by tier, width × depth (guess, tune at feel check 1). Tiers come from item tags
  `#harvestsweep:tier_1` … `tier_7` (6 gold and 7 copper have their own size since 2026-11-30; defaults as wood and stone) that list the vanilla hoes; in 26.3 a hoe's material isn't readable from the
  stack. A hoe with no tier tag (modded) is sized by its tool material tag, else its durability (`Tiers.infer`). Hoes are `#minecraft:hoes` or anything that tills like a hoe.

| Tier | Vanilla hoes | Width | Depth | Max crops |
|---|---|---|---|---|
| 1 | wood | 3 | 1 | 3 |
| 6 | gold | 3 | 1 | 3 |
| 2 | stone | 3 | 2 | 6 |
| 7 | copper | 3 | 2 | 6 |
| 3 | iron | 5 | 2 | 10 |
| 4 | diamond | 5 | 3 | 15 |
| 5 | netherite | 7 | 3 | 21 |
- No separate crop cap (removed 2026-11-30): width and depth alone bound a sweep (at most 9 x 5, 46 cells on a diagonal).
- Each cell is one x,z column. Its candidate is the ripe crop closest to the clicked crop's Y within −1 … +1
  (terraces); a tie goes to the upper one. A cell must be within the player's block reach + 1. Cells outside are
  dropped, never moved.
- Only ripe supported crops in the arc change. Everything else is skipped.
- Wave: columns break in the direction of the blade (right to left for a right-handed main hand, mirrored for
  left), depth second, spread evenly over the strike window (§4 pillar 2).
- The wave runs from `ServerTickEvents.END_LEVEL_TICK`, guarded by `level.tickRateManager().runsNormally()`. The
  level tick runs even when frozen, so the guard is what pauses the wave under `/tick freeze`; it also lets the
  wave advance under `/tick step`.
- Waves are a list per level. A second sweep never replaces a running one (Mining Fatigue III swings outlast the
  cooldown).
- Every crop is checked again on its own tick: same block, still ripe, chunk loaded, not claimed by another
  pending wave. One that fails is skipped.
- Start check: if no cell passes ripeness, protection (§7) and the seed rule (§5.3), nothing happens: no swing,
  no sound, no durability, no cooldown, and one actionbar reason (§5.7).
- Cost: 1 durability, charged at the start once the start check passes (through `hurtAndBreak`, so Unbreaking and
  the unbreakable component apply). Exhaustion 0.005 per crop, as in vanilla. No cost in creative.
- Cooldown: 10 ticks per player after a sweep that passed the start check (guess, tune at feel check 1). Clicks
  during the cooldown do nothing.
- The tool is snapshotted at the start. Swapping or breaking the hoe mid-wave doesn't change the wave; a hoe broken
  by this sweep's durability finishes its wave.
- Each crop's delivery checks the player again: alive, not removed, same level, within reach + 4 of the crop.
  If any of these fails (death, logout, dimension change, teleport), that crop's drops become plain ground items
  with no owner. Logout or death breaks the rest of the wave at once.
- Sound: one `entity.player.attack.sweep` at contact (pitch 0.9-1.1). Crop-break sounds at most one per 3 crops,
  pitch rising along the wave. One aggregated item-pickup sound per sweep.
- Particles: block particles of each crop via `sendParticles` (5 per crop, guess), which honours the client's
  Particles setting. Not the vanilla break event, which spawns 64 per crop and ignores the setting. No sweep-attack
  sprite: it is full-bright with random brightness and reads as a white flash under shaders.
- One sculk game event (`block_destroy`) per sweep at the arc centre, not one per crop.

### 5.3 Crops, ripeness, replant
| Crop | Ripe | Replant |
|---|---|---|
| `CropBlock` subclasses (wheat, carrots, potatoes, beetroot, modded) | `isMaxAge` (beetroot max 3, others 7) | age 0, same block |
| nether wart | age 3 | age 0 |
| cocoa | age 2 | `setValue(AGE, 0)` on the old state, facing kept |
| melon, pumpkin | an attached stem faces the block | none (the stem stays and straightens by itself) |
| plant with an `age` property (modded, no CropBlock) | age at the property's max, and tagged or on farmland | youngest age |
| fruit of any stem (modded gourds) | its own attached stem faces it | none |
| crop with its own right-click picking (modded vines) | as above | its mod's picking is run; empty hand left to the mod |
| two-block-tall plants | never | — |
| `#harvestsweep:excluded` | never | — |
- Drops are the vanilla loot table, rolled with the snapshotted tool (Fortune applies; Silk Touch on melon gives
  the melon block, as in vanilla). An empty hand rolls with no tool.
- The seed item is the crop's `getCloneItemStack` (public, works for non-CropBlock crops). The replant takes one
  from the drops. Vanilla ripe crops always drop at least one (wheat and beetroot seeds start at 1 before the
  bonus roll). For modded crops and `block_drops` false the seed comes from the inventory. With no seed anywhere,
  the crop is left ripe and nothing is taken: the field never gets a hole.
- Before replanting, `canSurvive` must pass: light ≥ 8 or open sky, the right soil (farmland, soul sand, a jungle
  log). If it fails, the crop is left ripe.
- `block_drops` false → no drops; the seed comes from the inventory (rule above). Creative: no drops, the replant is
  free (vanilla creative placement).
- Replanting happens on the break tick. Vanilla clients see the ripe crop turn into a seedling.
- Excluded on purpose: sweet berry bushes and cave vines (vanilla harvests them already), torchflower and pitcher
  (§16), sugar cane, cactus and bamboo (§15). Kelp, sea pickles and chorus are never harvested.

### 5.4 Item delivery
- The drops of each crop are merged per item, spawned as item entities at the crop with no pickup delay, owned by
  the harvester (`target` = UUID) and silent. Then the vanilla pickup path (`playerTouch`) runs, so the items reach
  the inventory with vanilla stats, advancements and pickup events (Tidy Pockets and other inventory mods see a
  normal pickup) and the vanilla 3-tick fly-in. It also records in Flashback.
- What doesn't fit stays on the ground at the crop, with the owner cleared after 40 ticks (guess). The actionbar
  says "Inventory full" once per sweep (`translatableWithFallback`, so vanilla clients read English).
- On a modded client the fly-in becomes a longer arc toward the player (~8 ticks, guess) layered on the vanilla
  packet. Without the mod the vanilla fly-in plays.

### 5.5 Client animation (optional client)
- Two stalk approaches are spiked in M2 and the cleaner one ships: (A) a client render of the old crop, below;
  (B) server-spawned `block_display` stalks, the technique Timber uses. B is seen by vanilla clients and recorded
  by Flashback with no render hooks, but it costs entities and means a 6-tick gap of air before the replant.
- The server sends `harvestsweep:sweep` (sweep id, origin, snapped yaw, hand, size, start tick, swing length, cell
  list ≤ `maxCropsPerSweep`) to every tracking player whose client registered the payload (`canSend`). Other
  players and Flashback replays animate from it.
- The sweeper's own client predicts: if its own check passes (ripe crops in the shared arc function, cooldown from
  the last confirmed sweep), it plays the swing and the stalks from its local click. The server payload confirms
  them. A stalk for a crop the server refused rises back over 3 ticks (no pop). If the local check fails, the
  client waits for the server.
- Falling stalk: for each harvested crop the client renders the old ripe state for 6 ticks (guess). It leans away
  in the blade's direction, drops and scales out, rigid with no squash. The real seedling stays hidden until the
  stalk is gone, then grows in over 4 ticks.
- No one-frame pops: the copy appears in the same frame the terrain mesh drops the crop (Sodium section rebuild,
  risk §12) and uses the terrain's block-render path and light, so the tone doesn't jump under shaders.
- Melon and pumpkin pop up 2 px and fall apart into the drop. The stem straightens in the same frame.
- At most `maxCropsPerSweep` stalks per sweep and 45 on screen animate at once. Crops beyond 32 blocks get the
  vanilla visual. Particles "Minimal" or the reduce-motion option → no stalk animation.
- All client motion runs on game time + partial tick: right at 30 and 240 fps, in slow motion, paused and under
  `/tick rate`.

### 5.6 First-person sweep (optional client)
- The hoe swings horizontally across the view from the hand's side to the other: windup 0-0.3 S, strike 0.3-0.7 S
  with contact at 0.4 S (~115 ms at the vanilla 6 ticks), a hand-only hold of 1 tick at contact, recovery over the
  rest.
- At contact the hoe's sideways travel is ≥ 3× its forward travel (no stab), measured in scene `beat`.
- No camera kick, no FOV punch, no shake. The hold stops the hand only. The durability change must not trigger
  the held-item re-equip bob.
- The modded client predicts the swing under the rule in §5.5 and ignores its own server echo.
- Punchy: the sweep overrides Punchy's pose for that one swing. Left-click attacks with the hoe stay Punchy's.
  Without the mod on the server, the client never alters a swing.
- Third person: the vanilla arm swing (Fresh Animations Player animates it its own way). A custom third-person
  pose is in §15.

### 5.7 Discovery
- Modded client: hoes get the tooltip line "Right-click ripe crops to sweep".
- Advancement "Clean Sweep" (child of "A Seedy Place"), granted on the first sweep. Its text uses translate +
  fallback, so vanilla clients read it.
- A failed sweep explains itself once per 5 s on the actionbar: "Nothing ripe in reach", "3 crops are protected",
  "No seeds to replant".

### 5.8 Config
- Server `config/harvestsweep.json`, authoritative, synced to modded clients for the shared arc function: `single`, `sweep`,
  the tier table, `yRange`, `cooldownTicks`, `maxCropsPerSweep` (clamped 1-45), width clamped to odd 1-9, depth
  1-5, `durabilityPerSweep`, `fakePlayers`, `replantFromInventory`.
- Client (Mod Menu, YACL from the profile): `animations`, `reduceMotion`, `firstPersonSweep`.
- `/harvestsweep reload` (op 2). `/harvestsweep tune <key> <value>` for live tuning at feel checks and
  `/harvestsweep grow [radius]` to ripen the crops around the player (dev builds and op 2).
- Bad values are clamped and logged. A config without a version key gets the defaults merged in.

## 6. Controls
| Input | Context | Action |
|---|---|---|
| Right-click | empty main hand, ripe crop | single harvest + replant |
| Right-click | hoe (main, or offhand with empty main), ripe crop | sweep |
| Right-click | any other item | vanilla |
| Sneak + right-click | anything | vanilla |
| Right-click held | empty hand | repeats every 4 ticks (vanilla rate) |
| Right-click held | hoe | one sweep per cooldown |
| Controller | Controlify use = left trigger | same as right-click |
Hand combinations: the table in §5.1.
No new keys. The profile has `t`, `u` and `0` free; none are needed.

## 7. Multiplayer and security
- Server: all harvesting. Client: animation, tooltip. Client-only on a vanilla server: does nothing and
  shows nothing (no tooltip line).
- Every crop in a sweep goes through the same checks as a player breaking it: spawn protection, `mayInteract`,
  `blockActionRestricted` (adventure `can_break`), world border, and Fabric `PlayerBlockBreakEvents.BEFORE` (claim
  mods hook it; a cancel skips that crop), then `AFTER`. The replant counts as part of the harvest, not as a new
  placement.
- `UseBlockCallback` is first-non-PASS-wins. Ours registers in a phase after the default one, so a claim mod's
  interaction protection answers first.
- Denied crops are skipped silently, plus one "N crops are protected" message.
- Adventure: no harvest without `can_break`. Spectator: rejected by the mod itself (§5.1).
- A claim mod is tested in M1 if its download is approved by then, otherwise in M5. Until then the release notes
  say claim protection is untested, and `single`/`sweep` let admins switch either off.
- Fake players: off by default. When on, they get single harvest only; a sweep needs a real player.
- Rate: at most one sweep per player per 10 ticks and ≤ 21 crops per sweep at default config.
- Other players see the swing, the breaks and the drops flying to the sweeper. Modded viewers also see the stalks
  fall. The drops are owned by the sweeper.

## 8. Data and persistence
- No blocks, items, block entities or saved data. Pending waves (≤ 0.7 S) live in memory as a list per `ServerLevel`, holding
  player UUIDs, and are cleared on logout and on `SERVER_STOPPING`. No static field holds a player or a level.
- Config files only. Advancement progress sits in player files; after uninstall it is ignored with a log line.
- Uninstall: the world loads unchanged and nothing is lost.

## 9. Compatibility
| Mod | Expected | Checked by | Milestone |
|---|---|---|---|
| Sodium | stalk copy without a double or ghost crop | `wb img flicker` on captured sweeps | M2 |
| Iris + Complementary | no tone jump on the stalk, no white flash | stills at time 11500 | M2 |
| Punchy | sweep overrides one swing, attacks unchanged | scene `punchy` | M3 |
| EMF/ETF + Fresh Animations Player | vanilla third-person swing plays | stills | M3 |
| Flashback | replay shows stalks and fly-in | record + re-render one sweep | M3 |
| Controlify | trigger sweeps | `mt.py --addon pad` | M4 |
| Tidy Pockets | pickups counted, sort unaffected | scene `pickup` | M4 |
| Timber, Veinminer (jars) | no trigger on crops; theirs unchanged | scene `family` | M5 |
| RightClickHarvest, Actually Harvest | log warning; the first handler wins, no double drop | scene `rival` (download OK needed) | M5 |
| FTB Chunks or Open Parties and Claims | foreign-claim crops skipped | `mp.py` (download OK needed) | M5 |
| Farmer's Delight-style modded crop | tag route works | test crop registered in the dev jar | M4 |

## 10. Performance
- Server: ≤ 0.2 ms per wave tick for a 21-crop sweep; 20 players sweeping at once ≤ 4 ms per tick. Scene `perf`
  drives 20 fake sweepers over a 50×50 field and reads the tick time.
- Client: ≤ 0.5 ms per frame with 21 stalks animating (Sodium, 1080p). At most `maxCropsPerSweep` per sweep, 45 on screen.
- Network: one `sweep` payload ≤ 300 bytes per viewer per sweep; particles grouped per column (≤ 9 packets, the width clamp).

## 11. Technical design
- Build template: `mods/HotAirBalloons` (Fabric 26.3, Mod Menu, dedicated-server test). The client-optional
  pattern comes from `mods/BeltLantern` (Traveler's Lantern ships server-only and client+server modes).
- Packages: `harvest` (CropKind table, ripeness, replant, loot), `sweep` (arc geometry, wave scheduler, guards),
  `net` (payloads), `client.anim` (stalks, first-person), `config`, `command`.
- Hook: `UseBlockCallback` (Fabric) for the main hand, returning PASS for anything that isn't ours. The offhand
  follow-up guard runs in the same callback and in `UseItemCallback`. The alternative, a mixin on
  `BlockBehaviour.useWithoutItem`, gets picked in M1 by the hand/item matrix test.
- Wave scheduler: per-`ServerLevel` list, ticked from `ServerTickEvents.END_LEVEL_TICK`, guarded by
  `tickRateManager().runsNormally()` (the level tick itself runs while frozen; checked 2026-10-29).
- Arc origin (clicked crop or feet) is a parameter of the shared arc function, so feel check 1 can flip it
  without new tests.
- Callback phase: `UseBlockCallback` registered after the default phase (`addPhaseOrdering`).
- Breaking: for each cell, the protection checks (§7), `BEFORE`, loot via `Block.getDrops(state, level, pos, be,
  player, tool)`, `setBlock` to the replant state (flags: update neighbours once), our own particles and sounds,
  `AFTER`, stat `BLOCK_MINED`, exhaustion. The vanilla `destroyBlock` is avoided: 64 particles and a full-volume
  sound per crop.
- Payloads: `harvestsweep:hello` (client → server, version), `harvestsweep:sweep` (server → client),
  `harvestsweep:config` (server → client).
- Client stalk render: a level render stage draws the cached ripe block state with the terrain block renderer.
  Seedling hiding by a block-model override on that position for N ticks (approach decided in M2).
- Vanilla paths checked 2026-10-29 (`wb src` 26.3): `ServerGamePacketListenerImpl.handleUseItemOn` (spawn
  protection only for the clicked pos, `ANY_BLOCK_USE` only on a consumed action), `ServerPlayerGameMode.useItemOn`
  (spectator return, sneak suppression only with an item in hand), `ItemEntity.playerTouch`, `CropBlock.canSurvive`
  (raw light ≥ 8), the crop max ages (beetroot 3, nether wart 3, cocoa 2, torchflower 1 → flower, pitcher 4),
  `AttachedStemBlock.updateShape`, `LivingEntity` swing broadcast, the hoe `SwingAnimation` (6 ticks).

## 12. Risks and spikes
| Risk | Spike | Milestone | Fallback |
|---|---|---|---|
| Vanilla client follow-up packets (offhand place, item use) can't be fully guarded | hand/item matrix on `mp.py` with a vanilla client | M1 | require the mod on both sides (the user's second option) |
| Sodium removes the crop mesh frames after the block update → double or ghost crop | approach A (client copy + seedling hiding) vs B (`block_display` stalks), `wb img flicker` | M2 | the other approach; if neither is clean, the user decides whether to publish the mechanic without stalks |
| Punchy owns first-person poses; the override fights it | scene `punchy` | M3 | first-person sweep off when Punchy is present; third-person and world juice remain |
| Claim mods hook `destroyBlock` by mixin, not the Fabric event | real claim mod on `mp.py` | M1 if the download is approved, else M5 | also call the claim mod's API through an optional compat class |
| Complementary shades the stalk copy differently from terrain | stills at 11500 | M2 | fade the first 2 ticks from terrain light |

## 13. Milestones
Each milestone: build green, version bump, installed in the Fabric 26.3 profile, committed.

| | Milestone | Exit check |
|---|---|---|
| M0 | Scaffold | builds; `mt.py HarvestSweep quick` boots; the server starts with no client mod |
| M1 | Server mechanic + vanilla-client spike | unit tests: arc geometry for 8 snapped yaws and both hands, column/Y rule, tier tags, clamps. Scenes `yield` (1,000 harvests per crop type within 4σ of the loot expectation), `spam` (20 sweeps, each crop once; death mid-wave leaves ground items), `decor` (loose pumpkins, flowers, berries untouched), `hands` (generated from the §5.1 table + bread, shield, pearl, torch, bone meal, sneak, spectator; the sender receives the swing packet), `perf` probe (one netherite sweep ≤ 0.2 ms/tick). `/harvestsweep grow` and `tune` work. `mp.py` with injected jitter: vanilla client harvests, arm swings, no follow-up side effects. Claim mod denies foreign crops (if the download is approved). **Go** if all pass. **Switch** to both-sides-required if the vanilla follow-up can't be guarded. **Stop** if the hook can't avoid stealing item use |
| M2 | Falling stalks spike | approaches A and B (§5.5) each: `wb img flicker` clean over 3 sweeps with Sodium and with Iris + Complementary; no seedling before its stalk is gone; ≤ 0.5 ms/frame for 21 stalks; vanilla-client view of B. **Go** with the cleaner one. If neither is clean, the user decides whether to publish without stalks |
| M3 | First-person sweep + feel | scene `beat`: timings of §4 pillar 2 for Haste 0-5 and Fatigue 0-3, sideways ≥ 3× forward at contact; `mp.py` at 100 ms: first stalk ≤ 1 tick after contact; Punchy scene; Flashback replay shows the sweep; feel check 2 |
| M4 | Breadth | scenes for every crop row in §5.3, creative/adventure/spectator, `block_drops`, `/tick freeze`, `step` and `rate`, inventory full, fake player off, config clamp + reload, advancement, tooltip, reduce motion, `pickup` with Tidy Pockets, Controlify pad |
| M5 | Compat + performance | scene `perf` within §10; `family` with Timber and Veinminer; `rival` and claim tests if the downloads are approved; `mt.py full` green |
| M6 | Release prep | `polish` pass; `mt.py release`; release kit (§14) ready for the user's OK |

Feel check 1 (end of M1, ~3 minutes, vanilla visuals, Fabric 26.3 profile, any world):
1. `/give` each hoe tier; plant a 9×9 wheat field and ripen it with `/harvestsweep grow 5`.
2. Empty hand: walk a row holding right-click. Does the pick rate feel right?
3. Iron, then netherite: sweep across the field. Is the band the size you expect for each tier?
4. Hold right-click with the netherite hoe while walking. Is a 10-tick cooldown too slow or too fast?
5. Click a crop at the edge of reach. Should the arc start at the clicked crop or at your feet?
Tunables: `/harvestsweep tune width.<tier>|depth.<tier>|cooldown|yRange <value>`.

Feel check 2 (end of M3, ~3 minutes, with sound on):
1. Sweep ripe wheat at time 11500 with shaders on. Does the wave follow the blade?
2. Watch the stalks fall: weighty, or floaty? Any flicker?
3. Listen: is the sweep thump right, are the crop sounds too many or too few, is the pickup sound pleasant?
4. Sweep 30 times in a row: does anything get annoying?
5. F5: does the third-person swing look acceptable with Fresh Animations Player?
Tunables: `tune stalkTicks|flyTicks|particles|soundEvery <value>`.

Parallel work: M2 and the unit tests of M1 touch disjoint files (`client.anim` vs `sweep`) and can go to separate
builders once M1's hook is settled.

## 14. Release
- Name fixed: Harvest Sweep / `harvestsweep` / slug `harvest-sweep` (free on Modrinth 2026-10-29); recheck the slug on both stores before the drafts.
- Icon + banner (`pack-icon-animation`): vanilla wheat, hoe and farmland textures.
- Clips (`pack-showcase`, 60 fps WebP, framed): netherite sweep at golden hour, tier ladder, single-pick row walk,
  vanilla vs mod. Short idea: "1 swing, 21 crops" timed to a track (`viral-shorts`).
- README through the Description Kit, Ko-fi, BisectHosting, AI disclosure, CurseForge description and logo by hand.
- Store drafts and the GitHub repo only after the user's OK.

## 15. Roadmap
- 1.1: arc preview (outline of the crops a sweep would take); unripe-crop shake.
- 1.1: sugar cane, cactus and bamboo (cut from the top down in one tick, the base kept, height ≥ 2; leaving them
  out avoids vanilla cascade drops and decor loss). Berry bushes and cave vines in the sweep through their own
  vanilla interaction.
- 1.2: a custom third-person sweep pose; mounted-sweep polish.
- 2.0: 26.2 and NeoForge through Stonecutter; dispenser and Create interop.

## 16. Cut
- Torchflower and pitcher: grown, they are ordinary flowers in builds and drop no seed, so a sweep would wreck
  flower gardens.
- XP reward for harvesting: vanilla crops give none; it would be a balance change, not feel.
- Item magnet pulling ground items: steppy on the 20-tick item tracker, laggy at scale; the pickup path replaces
  it.
- Efficiency widening the arc: one rule (tier) is enough to learn.
- Client-only mode that sends break and place packets: looks like automation to anti-cheat and breaks the honesty
  rule.

## 17. Prior art
Checked 2026-10-29. Modrinth numbers from the API. CurseForge from a web search, no numbers (the Core API key
isn't set).
- RightClickHarvest (jamalam): 13.49M, 1.14-26.3, Fabric/Forge/NeoForge/Quilt, server required, needs Architectury
  + JamLib; hoe radius by tier on by default, Fortune, hunger/XP options; no gallery.
- Actually Harvest: 285K, 1.20-26.3, both sides, no dependencies; hoe range by tier and Efficiency, XP chance.
- Simple Harvesting: 49K, 1.21-26.3, Fabric/Forge; 2-block hoe area of the same crop type, the hoe clears grass.
- Simply Harvesting 46K (Forge/NeoForge); ClientHarvest 42K and The Right Click Harvest 12K (client-only packet
  senders); Better Farming Right Click 85K (client input tweaks).
- CurseForge: Crop Harvest, Right Click to Harvest, Harvest with Ease, Replanter Plus, Right Click Get Crops, Reap
  Mod; Harvest Scythes and Scythebound add a scythe item; AMS' Crop Sweeper is a hoe enchantment.
- Sowback (CurseForge, 26.3 Fabric): area harvest by holding a dedicated key and right-clicking a field. Reap Mod,
  Reaping and The Crop Reaping Mod: right-click harvest (why no "Reap" name).
- None animates the harvest. All show it as instant block removal.
- Name check: Modrinth slug `harvest-sweep` free (or hidden); no CurseForge title "Harvest Sweep" found (web search,
  2026-10-29).

## 18. Coverage
| Dimension | Answered in |
|---|---|
| Sides | §1, §7 |
| Multiplayer | §7, §5.5 |
| Persistence | §8 |
| Data safety | §4 pillar 1, §5.2, §5.3, §5.4 |
| Uninstall | §8 |
| Updates | §5.8 (config merge); no stored stacks or blocks, so no datafixes |
| Config | §5.8 |
| Performance | §10 |
| Compatibility | §9 |
| Versions | §3, §15 |
| Controls | §6 |
| Discoverability | §5.7 |
| Accessibility | §5.5 (reduce motion, particles), §6 (controller), §5.7 (actionbar text); sounds use vanilla subtitles |
| Localisation | §5.4, §5.7: every string in lang files, `translatableWithFallback` for server text |
| Game modes | §5.3, §7 |
| Dimensions | works in any dimension; nether wart in the Nether; arc Y clamped to build limits |
| Command bypass | N/A: the mod only reads crop states; `/setblock` crops harvest like any other, replant checks `canSurvive` |

## 19. Open questions
- Download OK for RightClickHarvest, Actually Harvest and one claim mod (FTB Chunks or Open Parties and Claims)
  for the claim test in M1 and the rival tests in M5. Default: those rows stay untested and the release notes say so.
- Arc origin: the clicked crop or the player's feet (feel check 1, question 5). Default: the clicked crop.
