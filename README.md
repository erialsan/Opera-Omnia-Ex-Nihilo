---
type: Project Overview
title: Opera Omnia Ex Nihilo
description: Installation, gameplay, and modules for a Minecraft 1.7.10 SkyBlock mod.
---

# Opera Omnia Ex Nihilo

**English** · [日本語](README.ja.md) · [简体中文](README.cn.md)

**Opera Omnia Ex Nihilo (OOEN)** is a Minecraft 1.7.10 SkyBlock mod. Start with wood and leaves, make string and dirt,
sieve for seeds and ores, then scale up with compression and RF machines.

## Install and play

# Now Available CurseForge!!!

https://www.curseforge.com/minecraft/mc-mods/opera-omnia-ex-nihilo

1. Set up Minecraft **1.7.10** with Forge **10.13.4.1614**. Download the JAR
   from [GitHub Releases](https://github.com/erialsan/Opera-Omnia-Ex-Nihilo/releases/latest).
2. For OOEN **0.1.4 or later**, place OOEN, Forgelin, GTNHLib, ModularUI2, and their required dependencies in `mods/`.
   For multiplayer, install them on both the client and
   server. [Required versions and downloads](docs/getting-started.md#必須依存)
3. Choose **Void World** to start from a single tree, or play in a regular world. Use a crook on leaves to find
   silkworms, make a string mesh, compost dirt, and run it through your first
   sieve. [Play guide (Japanese)](docs/playtest.md)

Optional integrations include CoFH Core for RF machines, Waila for tooltips, NEI for recipes, GuideNH for the English
and Japanese in-game guide, and JAOPCA for metal classification and aliases.

FalsePatternLib is optional in OOEN **0.1.4 or later**. Add it if another installed mod requires it.

**Before upgrading to 0.2.0**, back up your worlds and config, empty manual and compressed sieves, and smelt all stored
or placed Materia ore gravel, sand, and dust blocks. Use up or remove any Magical Dirt. Those old block IDs and sieve
contents do not migrate. Keep `config/ooen_materia.cfg` when
upgrading. [0.2.0 release notes (Japanese)](.changelogs/0.2.0.md)

When updating from **0.1.1 or earlier**, empty barrels whose contents or progress were saved only in legacy block
metadata or legacy NBT. Those values will be lost on
upgrade. [0.1.2 release notes (Japanese)](https://github.com/erialsan/Opera-Omnia-Ex-Nihilo/releases/tag/0.1.2)

## What OOEN offers

- **Pure Kotlin without `!!`.** The entire mod is written in Kotlin. CI forbids non-null assertions, and the code
  explicitly handles missing values at integration points.
- **100% modern Minecraft 1.7.10 libraries for required dependencies.** OOEN uses Forgelin, GTNHLib, and
  ModularUI2. [Dependencies](docs/getting-started.md#必須依存)
- **Broad mod compatibility and backports from later Ex Nihilo forks.** OOEN supports OreDictionary and optional JAOPCA
  and integrates with mods such as AE2 and the Thermal series. Features include Creatio sieving and conversions, Ex
  Compressum-style compression and animal bait, and watering inspired by Ex
  Deorum. [Credits and sources](docs/credits.md)

## Modules

All ten modules ship together in one JAR. Integrations become available when the corresponding mods are installed.

| Module           | What it does                                                                                                                               |
|------------------|--------------------------------------------------------------------------------------------------------------------------------------------|
| **Fundamentum**  | Crooks, silkworms, infested leaves, and compost barrels turn wood and leaves into string and dirt.                                         |
| **Cribrum**      | Manual sieves and upgradeable meshes recover seeds and resources from dirt, sand, gravel, dust, and leaves.                                |
| **Materia**      | The metal catalogue and allowlist govern ore fragments and ore blocks, which can be smelted into ingots.                                   |
| **Malleus**      | Hammers and the Ore Smasher crush stone and process ore blocks.                                                                            |
| **Transmutatio** | Stone barrels, wooden and porcelain crucibles, witch water, and End Cake provide conversions and access to the End.                        |
| **Industria**    | Automatic sieves and hammers run on RF with CoFH Core and support hopper automation.                                                       |
| **Compressio**   | Compressed blocks, sieves, and hammers process materials in batches.                                                                       |
| **Vita**         | Watering cans, animal bait, and summoning dolls support farming and mob spawning.                                                          |
| **Genesis**      | Void World starts you with one tree. Dedicated servers can use `level-type=ooen_void`.                                                     |
| **Nexus**        | Integrations include AE2 presses and sky stone, Thermal dolls, Redstone Arsenal tools, and rubber trees from IC2 and MineFactory Reloaded. |

## Docs and development

[Play guide](docs/playtest.md) · [Documentation index](docs/index.md) · [Changelog](docs/log.md) · [Credits and licenses](docs/credits.md) · [OKF bundle](index.md)

Run the development client with JDK 25. [Development setup (Japanese)](docs/getting-started.md)

```sh
VERSION=0.0.0-dev ./gradlew runClient25
```
