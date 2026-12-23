# Harvest Sweep guide

**One swing, and the whole strip is picked and replanted.**

Harvest Sweep is a mod for **Minecraft Java 26.4.1, 26.4, 26.3, 26.2, 26.1.2, 1.21.11, 1.21.1 and 1.20.1** on **Fabric, Quilt, NeoForge and Forge**. The server does the harvesting, so friends can join without installing it.

## How to use

- **Empty hand.** Right-click a ripe crop. It is harvested and replanted. Holding seeds or crops works too (melons, pumpkins and tall plants need an empty hand or a hoe).
- **Hoe.** Right-click a ripe crop with a hoe and a band in front of you is harvested in one swing.
- Hold anything else, or sneak, and right-click works as in vanilla.

| Hoe | Sweep (wide x deep) |
| --- | --- |
| Wood, gold | 3 x 1 |
| Stone, copper | 3 x 2 |
| Iron | 5 x 2 |
| Diamond | 5 x 3 |
| Netherite | 7 x 3 |

## What gets harvested

- Wheat, carrots, potatoes, beetroot, nether wart and cocoa, replanted straight away.
- Melons and pumpkins while their stem is attached.
- Sugar cane two or more blocks tall: it is cut above the bottom block, so it grows back. Cactus and bamboo work the same way and are **off by default**.
- Sweet berries and glow berries stay vanilla's own right-click.
- Left alone: unripe crops, flowers, loose pumpkins and melons, one-block tall plants.

## Rules

- **Replanting** uses one seed from the drops, or from your inventory. With neither, the crop stays standing.
- **Drops** are the normal ones, Fortune and Silk Touch included.
- **Wear:** a sweep costs 1 durability. A short pause sits between swings.
- Land protection mods have not been tested.

## Settings

Open the **Profet Mods** screen from the copper golem button in the Game Menu, or from Mod Menu (optional).

- **Look** (your own game): harvest animation (Pop, Cut or Off), pop strength, pop sound, wide hoe swing.
- **Harvesting** (singleplayer or when you host): hoe sweep, hand picking, crops in hand, seeds from inventory, sugar cane, cactus, bamboo, no crop trampling, XP from crops (with its chance and amount), where the sweep starts (at the aimed crop or at your feet), pause between swings, hoe wear per swing, step height.
- **No crop trampling** (off by default): players and mobs can't ruin farmland by jumping on it.
- **XP from crops** (off by default): replanted crops drop XP when you harvest them with a right-click or a sweep.
- **Hoe reach:** width and depth for every hoe.

On a dedicated server these rules are in `config/harvestsweep.json`. Operators apply changes with `/harvestsweep reload`, or change a single value with `/harvestsweep tune <key> <value>`.

## Modded content

- **Modded hoes** sweep at the size of the material they are made of.
- **Modded crops** that grow like crops work without setup, and so do modded stem fruit. Crops their own mod picks with a right-click keep that behaviour. Two-block-tall crops are left alone.
- Pack makers can force a crop in or out with the `#harvestsweep:harvestable` and `#harvestsweep:excluded` block tags, and set a hoe's size with the `#harvestsweep:tier_1` to `tier_7` item tags (1 wood, 2 stone, 3 iron, 4 diamond, 5 netherite, 6 gold, 7 copper).

## Works with

- **Better Combat:** a hoe sweep swings your whole body in third person.
- **Experienced Crops:** its XP drops when you harvest with a right-click or a sweep.

## Installation

Put the jar for your Minecraft version and loader in the `mods` folder. Fabric and Quilt also need [Fabric API](https://www.curseforge.com/minecraft/mc-mods/fabric-api).

- **Multiplayer:** the server needs it. Players add it only for the animations and their settings; without it they harvest and sweep the same way.
- **A server without it:** nothing happens, because the harvesting runs on the server.

To uninstall, remove the jar.

## License

All rights reserved; see [LICENSE](../LICENSE). Free to use on any server. Modpacks: credit Profet and link the CurseForge page. No re-uploading or selling.

Not an official Minecraft product. Not approved by or associated with Mojang or Microsoft.
