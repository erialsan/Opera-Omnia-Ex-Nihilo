---
type: Project Overview
title: Opera Omnia Ex Nihilo（简体中文）
description: Minecraft 1.7.10 空岛模组的安装、玩法和模块介绍。
---

# Opera Omnia Ex Nihilo

[English](README.md) · [日本語](README.ja.md) · **简体中文**

**Opera Omnia Ex Nihilo（OOEN）** 是一款适用于 Minecraft 1.7.10 的空岛模组。从木材和树叶起步，制作线和泥土，用筛子获取种子和矿物，再用压缩与
RF 机器扩大生产。

## 安装与游玩

1. 准备 Minecraft **1.7.10** 和 Forge **10.13.4.1614**，从
   [GitHub Releases](https://github.com/erialsan/Opera-Omnia-Ex-Nihilo/releases/latest) 或
   [CurseForge](https://www.curseforge.com/minecraft/mc-mods/opera-omnia-ex-nihilo) 下载 JAR。
2. 使用 OOEN **0.1.4 或更高版本**时，将 OOEN、Forgelin、GTNHLib、ModularUI2 及这些库要求的依赖放入 `mods/`
   。多人游戏需要在客户端和服务端同时安装。 [依赖版本和下载地址（日语）](docs/getting-started.md#必須依存)
3. 新建世界时选择 **Void World**
   ，即可从一棵树开始。也可以在普通世界游玩。用钩子从树叶中收集蚕，制作线网和堆肥泥土，再用筛子获取第一批资源。 [游玩指南（日语）](docs/playtest.md)

可选联动包括 CoFH Core 的 RF 机器、Waila 的方块状态、NEI 的配方查询、GuideNH 的日英双语游戏内手册，以及 JAOPCA 的金属识别和别名匹配。

从 OOEN **0.1.4** 起，FalsePatternLib 为可选依赖。其他模组需要时再安装。

**更新到 0.2.0 前**，请备份存档和配置，取出普通筛和压缩筛中的筛网与材料，并熔炼库存及世界中已放置的 Materia
矿石砂砾、矿砂和矿粉方块。请用完或移除魔法泥土（Magical Dirt）。这些旧方块 ID 和筛中物品不会迁移。更新时请保留
`config/ooen/materia.cfg`（0.2.0 及更早版本为 `config/ooen_materia.cfg`）。[0.2.0 发布说明（日语）](.changelogs/0.2.0.md)

从 **0.1.1 或更早版本**更新前，请取出仅以旧版方块元数据或旧版 NBT
保存的木桶内容。这些旧格式中的内容和进度无法恢复。 [0.1.2 发布说明（日语）](https://github.com/erialsan/Opera-Omnia-Ex-Nihilo/releases/tag/0.1.2)

## OOEN 的特点

- **Kotlin 核心实现，不使用 `!!`。** 模组核心逻辑全部使用 Kotlin 编写（仅 GTNHLib `@Config` 配置类按其字段扫描要求使用 Java）。CI 禁止非空断言，代码显式处理外部接口可能返回的空值。
- **必需依赖 100% 采用面向 1.7.10 的现代库。** 使用 Forgelin、GTNHLib 和
  ModularUI2。 [依赖说明（日语）](docs/getting-started.md#必須依存)
- **广泛的模组兼容与 Ex Nihilo 后续分支的功能移植。** 支持矿物词典与可选的 JAOPCA，并与 AE2、Thermal 系列等联动。移植或参考了
  Creatio 的筛选和转化、Ex Compressum 的压缩和动物诱饵，以及 Ex Deorum 的浇水机制。 [鸣谢和来源（日语）](docs/credits.md)

## 模块

全部十个模块随同一个 JAR 发布。安装对应模组后即可使用相关联动。

| 模块             | 游戏内功能                                                                                                              |
|------------------|-------------------------------------------------------------------------------------------------------------------------|
| **Fundamentum**  | 提供钩子、蚕、虫蛀树叶和堆肥桶，从木材和树叶获取线与泥土。                                                              |
| **Cribrum**      | 手动筛子与可升级的筛网，从泥土、沙子、沙砾、粉尘和树叶收集种子与材料。                                                  |
| **Materia**      | 管理金属目录与白名单，提供矿物碎片和可冶炼成锭的矿物方块。                                                              |
| **Malleus**      | 使用锤子和 Ore Smasher 粉碎石料、加工矿物方块。                                                                         |
| **Transmutatio** | 石桶、木坩埚、瓷坩埚、巫水和末地蛋糕，用于物质转化和进入末地。                                                          |
| **Industria**    | 借助 CoFH Core 的 RF 驱动自动筛和自动锤，支持漏斗自动化。                                                               |
| **Compressio**   | 压缩方块、压缩筛与压缩锤，用于批量加工。                                                                                |
| **Vita**         | 用浇水壶、动物诱饵和召唤人偶辅助种植和生成生物。                                                                        |
| **Genesis**      | 在 Void World 中从一棵树起步。专用服务器可设置 `level-type=ooen_void`。                                                 |
| **Nexus**        | 联动 AE2 的压印模板和陨石、Thermal 系列的人偶、Redstone Arsenal 的电动工具，以及 IC2 和 MineFactory Reloaded 的橡胶树。 |

## 文档与开发

[游玩指南](docs/playtest.md) · [文档目录](docs/index.md) · [更新记录](docs/log.md) · [鸣谢和许可证](docs/credits.md) · [OKF 文档包](index.md)

开发客户端使用 JDK 25 启动。 [开发环境（日语）](docs/getting-started.md)

```sh
VERSION=0.0.0-dev ./gradlew runClient25
```
