# Opera Omnia Ex Nihilo

**English** · [日本語](README.ja.md) · [简体中文](README.cn.md)

**Opera Omnia Ex Nihilo (OOEN)** is a Minecraft 1.7.10 SkyBlock mod. Start with wood and leaves, make string and dirt,
sieve for seeds and ores, then scale up with compression, rotary power, and RF machines.

## Install and play

1. Set up Minecraft **1.7.10** with Forge **10.13.4.1614**. Download the JAR from
   [GitHub Releases](https://github.com/erialsan/Opera-Omnia-Ex-Nihilo/releases/latest) or
   [CurseForge](https://www.curseforge.com/minecraft/mc-mods/opera-omnia-ex-nihilo).
2. Place OOEN, Forgelin, GTNHLib, ModularUI2, and their required dependencies in `mods/`.
   For multiplayer, install them on both the client and
   server. [Required versions and downloads (Japanese)](docs/getting-started.md#必須依存)
3. Choose **Void World** to start from a single tree, or play in a regular world. Use a crook on leaves to find
   silkworms, make a string mesh, compost dirt, and run it through your first
   sieve. [Play guide (Japanese)](docs/playtest.md)

Optional integrations include CoFH Core for RF machines, Waila for tooltips, NEI for recipes, GuideNH for the English
and Japanese in-game guide, and JAOPCA for metal classification and aliases. FalsePatternLib is optional and only needed
when another installed mod requires it.

Pre-1.0 updates may include breaking changes. Back up your world and `config/ooen/` before updating, and check the
[release notes](https://github.com/erialsan/Opera-Omnia-Ex-Nihilo/releases) for your target version.

## What OOEN offers

- All mod logic is written in Kotlin (only GTNHLib `@Config` definitions use Java as required by its field scanner). CI
  forbids non-null assertions (`!!`), and missing values at integration points are handled explicitly.
- Required dependencies are Forgelin, GTNHLib, and ModularUI2. [Dependencies](docs/getting-started.md#必須依存)
- All 10 modules expose synced GTNHLib configs alongside streaming JSONC registries and conditional recipes under
  `config/ooen/`. [Customization guide (Japanese)](docs/customization.md)
- OreDictionary, optional JAOPCA, and integrations with mods such as AE2 and the Thermal series are supported alongside
  mechanics inspired by Ex Nihilo: Creatio (sieving, rotary power, conversions), Ex Compressum (compression, animal
  bait), and Ex Deorum (watering). [Credits and sources](docs/credits.md)

## Modules

All ten modules ship together in one JAR. Integrations become available when the corresponding mods are installed.

| Module           | What it does                                                                                                                               |
|------------------|--------------------------------------------------------------------------------------------------------------------------------------------|
| **Fundamentum**  | Crooks, silkworms, infested leaves, and compost barrels turn wood and leaves into string and dirt.                                         |
| **Cribrum**      | Manual sieves, strainers, and upgradeable meshes recover seeds and resources from dirt, sand, gravel, dust, and leaves.                    |
| **Materia**      | The metal catalogue and allowlist govern ore fragments and ore blocks, which can be smelted into ingots.                                   |
| **Malleus**      | Hammers and the Ore Smasher crush stone and process ore blocks.                                                                            |
| **Transmutatio** | Stone and glass barrels, wooden and porcelain crucibles, witch water, and End Cake provide conversions and access to the End.              |
| **Industria**    | Rotary power, Mana Sieve, and CoFH Core RF machines (Auto Sieve, Auto Hammer, Auto Compactor) automate processing with hopper support.     |
| **Compressio**   | Compressed blocks, compressed mobs, sieves, and hammers process materials in batches.                                                      |
| **Vita**         | Watering cans, animal bait, and summoning dolls support farming and mob spawning.                                                          |
| **Genesis**      | Void World starts you with one tree, with configurable void dimensions and Forgiving Void. Dedicated servers use `level-type=ooen_void`.   |
| **Nexus**        | Integrations include AE2 presses and sky stone, Thermal dolls, Redstone Arsenal tools, and rubber trees from IC2 and MineFactory Reloaded. |

## Docs and development

[Documentation (OKF v0.3 bundle)](docs/index.md) · [Play guide](docs/playtest.md) · [Customization](docs/customization.md) · [Changelog](docs/log.md) · [Credits and licenses](docs/credits.md)

Run the development client with JDK 25. [Development setup (Japanese)](docs/getting-started.md)

```sh
VERSION=0.0.0-dev ./gradlew runClient25
```
