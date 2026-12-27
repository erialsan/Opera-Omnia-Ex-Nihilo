---
type: Design Note
title: Et Futurum Requiem 互換の検討用リスト
description: Ex Deorum 5.1 から Et Futurum Requiem 連携候補を洗い出した検討メモ。1.7.10 向け要素は実装済み。
tags: [archive, et-futurum, compatibility]
status: deprecated
superseded_by: /playtest.md
generated: { by: "antigravity/gemini", at: "2026-12-27T04:16:00Z" }
---

# Et Futurum Requiem 互換の検討用リスト

> **アーカイブ注記**: 1.7.10 の Et Futurum Requiem で利用できる要素（岩種別の小石、粉砕深層岩・粉砕ブラックストーン、真紅・歪んだナイリウムの胞子、苔ブロックの篩・圧縮レシピなど）は実装済みです。現行の仕様は [プレイガイド](../playtest.md) を参照してください。

Ex Deorum 5.1（Minecraft 26.2）の要素のうち、Minecraft 1.7.10 より新しい素材やエンティティを使い、Et Futurum Requiem
連携を検討するときに参照できるものを挙げる。

| 要素                                 | Ex Deorum での用途                                                                                                                                                                                                                                                                                                                                                                                                                                              |
|--------------------------------------|-----------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|
| 岩種別の小石と粉砕岩                 | 花崗岩・閃緑岩・安山岩、深層岩・凝灰岩・方解石、ブラックストーン・玄武岩の小石。深層岩とブラックストーンには粉砕ブロックもある。 [アイテム](https://github.com/thedarkcolour/ExDeorum/blob/1c6af39a375ab5d9c83532bb0bbcc964c2731456/src/main/java/thedarkcolour/exdeorum/registry/EItems.java) · [ブロック](https://github.com/thedarkcolour/ExDeorum/blob/1c6af39a375ab5d9c83532bb0bbcc964c2731456/src/main/java/thedarkcolour/exdeorum/registry/EBlocks.java) |
| ネザー菌糸の胞子                     | 真紅・歪んだナイリウムを作る胞子。 [アイテム](https://github.com/thedarkcolour/ExDeorum/blob/1c6af39a375ab5d9c83532bb0bbcc964c2731456/src/main/java/thedarkcolour/exdeorum/item/NyliumSpreaderItem.java)                                                                                                                                                                                                                                                        |
| スカルクコア                         | スカルクシュリーカーをウォーデン召喚が可能な状態にする。 [実装](https://github.com/thedarkcolour/ExDeorum/blob/1c6af39a375ab5d9c83532bb0bbcc964c2731456/src/main/java/thedarkcolour/exdeorum/item/SculkCoreItem.java)                                                                                                                                                                                                                                           |
| クリーピングのコア                   | クリーピングの心臓の入手経路。 [実装](https://github.com/thedarkcolour/ExDeorum/blob/1c6af39a375ab5d9c83532bb0bbcc964c2731456/src/main/java/thedarkcolour/exdeorum/item/CreakingCoreItem.java)                                                                                                                                                                                                                                                                  |
| ランダムな壺の欠片・防具装飾の鍛冶型 | アイテム使用時に、対応するタグからランダムに1つ得る。 [アイテム登録](https://github.com/thedarkcolour/ExDeorum/blob/1c6af39a375ab5d9c83532bb0bbcc964c2731456/src/main/java/thedarkcolour/exdeorum/registry/EItems.java) · [抽選処理](https://github.com/thedarkcolour/ExDeorum/blob/1c6af39a375ab5d9c83532bb0bbcc964c2731456/src/main/java/thedarkcolour/exdeorum/item/RandomResultItem.java)                                                                   |
| 新しい篩の素材とドロップ             | 苔ブロックなどを入力に使う篩レシピと、新しい作物・装飾素材の入手経路。 [篩レシピ](https://github.com/thedarkcolour/ExDeorum/blob/1c6af39a375ab5d9c83532bb0bbcc964c2731456/src/main/java/thedarkcolour/exdeorum/data/recipe/SieveRecipes.java)                                                                                                                                                                                                                   |
| 新しい Mob の変換                    | ウィッチウォーターでフグをガーディアンに変えたり、ウーパールーパーを青色にしたりする。 [変換の設定](https://github.com/thedarkcolour/ExDeorum/blob/9b7b15d52d4be942335aac333e8cd402e28cc92d/src/main/java/thedarkcolour/exdeorum/config/EConfig.java)                                                                                                                                                                                                           |
