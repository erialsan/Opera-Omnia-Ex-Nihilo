---
type: Credits
title: クレジットとライセンス
description: 同梱テクスチャと参照した実装の出所、クレジット、適用ライセンス。
---
# クレジットとライセンス

## プロジェクト

Beta 0.2 から OOEN 本体には GNU GPL v3（GPL-3.0-only）を適用する。同梱する第三者素材の著作権表示と個別ライセンスは以下の出典に記載する。本文は [LICENSE](../LICENSE) を参照。

## 篩の操作

手動で振るう間隔、メッシュの効率強化による進捗補正、5×5 の篩への素材配布と連鎖処理は **Ex Nihilo: Creatio** の挙動を参照し、Kotlin で実装した。参照元は MIT ライセンスで、著作権表示とライセンス本文を [ExNihiloCreatio-MIT.txt](../src/main/resources/META-INF/licenses/ExNihiloCreatio-MIT.txt) として JAR に同梱する。

- [Creatio の篩の操作と連鎖処理](https://github.com/BloodyMods/ExNihiloCreatio/blob/1.12/src/main/java/exnihilocreatio/blocks/BlockSieve.java)
- [Creatio の篩のクールダウンと進捗処理](https://github.com/BloodyMods/ExNihiloCreatio/blob/1.12/src/main/java/exnihilocreatio/tiles/TileSieve.java)
- [小石の排出率の参照元になった Creatio の既定レシピ](https://github.com/BloodyMods/ExNihiloCreatio/blob/1.12/src/main/java/exnihilocreatio/recipes/defaults/ExNihilo.kt)
- 通常・圧縮篩の枠と脚の寸法を参照した。 [Creatio の篩モデル](https://github.com/BloodyMods/ExNihiloCreatio/blob/75f60692a4257a62ba9f6831866e456d8526ec9d/src/main/resources/assets/exnihilocreatio/models/block/block_sieve.json)

## じょうろ

1 mB を4 tick ごとに消費する散水間隔は、thedarkcolour の **Ex Deorum** の挙動を参考にした。Vita の実装とテクスチャはこのプロジェクトで作成した。 [Ex Deorum のじょうろ](https://github.com/thedarkcolour/ExDeorum/blob/1.21.1/src/main/java/thedarkcolour/exdeorum/item/WateringCanItem.java)

## 動物のエサ

Vita のエサは、BlayTheNinth の **Ex Compressum** のレシピとスポーン条件を参考に、Minecraft 1.7.10 向けに実装した。エサのテクスチャはこのプロジェクトで作成した。 [Minecraft Japan Wiki の Ex Compressum 解説](https://minecraftjapan.miraheze.org/wiki/MOD%E8%A7%A3%E8%AA%AC/ExNihilo/Ex_Compressum)

## ドールと木のるつぼ

Vita と Nexus のドールは **Ex Nihilo** の召喚方法と **Ex Nihilo: Creatio** のレシピを参考にした。木のるつぼの配置も Creatio に準拠する。 [Ex Nihilo Wiki のドール解説](https://ex-nihilo-minecraft.fandom.com/wiki/Dolls) · [Minecraft Japan Wiki の Ex Nihilo 解説](https://minecraftjapan.miraheze.org/wiki/MOD%E8%A7%A3%E8%AA%AC/ExNihilo) · [Creatio の木のるつぼのレシピ](https://github.com/BloodyMods/ExNihiloCreatio/blob/75f60692a4257a62ba9f6831866e456d8526ec9d/src/main/resources/assets/exnihilocreatio/recipes/crucible_wood.json)

木製・焼成るつぼの寸法は Creatio の標準モデルを参照した。 [Creatio のるつぼモデル](https://github.com/BloodyMods/ExNihiloCreatio/blob/75f60692a4257a62ba9f6831866e456d8526ec9d/src/main/resources/assets/exnihilocreatio/models/block/block_crucible_big.json)

## AE2 連携レシピ

Nexus の AE2 連携は、NovaMachina Mods の **Ex Nihilo: Sequentia - AE Addon** の粉砕・篩・溶岩バレルのレシピを参考に、Minecraft 1.7.10 の AE2 と OOEN のメッシュ構成に合わせて実装した。 [ExNihiloAE のレシピ](https://github.com/NovaMachina-Mods/ExNihiloAE/tree/e1fd3601645a66ac493eaba2c995ec80a274e799/src/generated/resources/data/exnihiloae/recipes)

## Nexus の連携

自動篩のアップグレード、篩やるつぼのレシピ、硬化石などは **Ex Astris Rebirth** のレシピと挙動を参考に、OOEN のメッシュ、鉱石辞書、機械 GUI に合わせて Kotlin で実装した。鉱石辞書で表せるレシピは本体に置き、特定 MOD の登録 ID や API を使う連携は Nexus に置く。 [Ex Astris Rebirth のソース](https://github.com/Ex-Astris-Rebirth/Ex-Astris-Rebirth/tree/e3db7b9f957fe71855d51c8b255c73f7447c9f87)

Tinkers’ Construct の精錬炉で鉱石の各段階を溶かせる挙動は **Ex Fusile** も参照した。OOEN の鉱石ブロックは 144 mB、小片は 36 mB を生成する。 [Ex Fusile の溶解レシピ登録](https://github.com/WanionCane/ExFusile/blob/master/src/main/java/wanion/exfusile/ExFusile.java)

Botania の素材で作るハンマーとクローク、マナでの耐久回復は **Ex Naturae** を参考にした。 [Ex Naturae の道具](https://github.com/ChaoticTrials/ExNaturae/blob/1.19.x/src/main/java/de/melanx/exnaturae/item/ModItems.java)

Metallurgy の鉱石を振るう素材は **Ex Astris** のオーバーワールド・ネザー・エンドの配分を参考にした。 [Ex Astris の Metallurgy 連携](https://github.com/MikeLydeamore/Ex-Astris/blob/fe6bd1b736c1eaf87306ccfc4a1e1ac7b39e811c/src/main/java/ExAstris/Bridge/Metallurgy.java)

人工蜂の巣、種油への浸漬、周囲のブロックによる巣の変化、葉や腐植土から出る蜂のレシピは **Ex Nihilo: Creatio** を参考にした。 [巣のレシピ](https://github.com/BloodyMods/ExNihiloCreatio/blob/75f60692a4257a62ba9f6831866e456d8526ec9d/src/main/resources/assets/exnihilocreatio/recipes/artifical_hive.json) · [Forestry のレシピ](https://github.com/BloodyMods/ExNihiloCreatio/blob/75f60692a4257a62ba9f6831866e456d8526ec9d/src/main/java/exnihilocreatio/recipes/defaults/Forestry.java)

Thaumcraft の苗木は、浸魔祭壇を組み立てる前でも入手できるよう、ウィッチウォーターでジャングルの苗木をグレートウッドに変え、グレートウッドからシルバーウッドを浸魔する。

## ワールド生成

Genesis の Void World は、Ex Deorum の初期スポーン時の植樹と、LexManos の YUNoMakeGoodMap の空のワールドタイプを参考に、Forge 1.7.10 向けに実装した。 [Ex Deorum のスポーン処理](https://github.com/thedarkcolour/ExDeorum/blob/1.21.1/src/main/java/thedarkcolour/exdeorum/event/EventHandler.java) · [YUNoMakeGoodMap のワールドタイプ](https://github.com/LexManos/YUNoMakeGoodMap/blob/master/src/main/java/net/minecraftforge/lex/yunomakegoodmap/VoidWorldType.java)

## テクスチャ

この節で Creatio 由来と記した PNG は、ウィッチウォーター入りバケツの合成を除き、**Ex Nihilo: Creatio** から画像を変更せずに収録した。上流のライセンスに記載されたテクスチャのクレジットは **© 2019 Wolforce**。MIT ライセンスと上流の著作権表示の全文を [ExNihiloCreatio-MIT.txt](../src/main/resources/META-INF/licenses/ExNihiloCreatio-MIT.txt) として JAR に同梱する。

- 木のクローク → [Creatio の `crook_wood.png`](https://github.com/BloodyMods/ExNihiloCreatio/blob/75f60692a4257a62ba9f6831866e456d8526ec9d/src/main/resources/assets/exnihilocreatio/textures/items/tools/crook/crook_wood.png)
- 蚕蛾の幼虫 → [Creatio の `silkworm.png`](https://github.com/BloodyMods/ExNihiloCreatio/blob/75f60692a4257a62ba9f6831866e456d8526ec9d/src/main/resources/assets/exnihilocreatio/textures/items/silkworm.png)
- 焼いた蚕蛾の幼虫 → [Creatio の `silkwormcooked.png`](https://github.com/BloodyMods/ExNihiloCreatio/blob/75f60692a4257a62ba9f6831866e456d8526ec9d/src/main/resources/assets/exnihilocreatio/textures/items/silkwormcooked.png)
- 木の種7種（ゴムノキを含む） → [Creatio のアイテムテクスチャ](https://github.com/BloodyMods/ExNihiloCreatio/tree/75f60692a4257a62ba9f6831866e456d8526ec9d/src/main/resources/assets/exnihilocreatio/textures/items)。各画像を変更せずに収録した。Nexus の苗木の選び方と登録名は Ex Nihilo 1.7.10 を参考にした。 [ゴムノキの種](https://github.com/LegacyModdingMC/ex-nihilo/blob/e470c46d20386d28e6934e90bc794cb4d872e876/src/main/java/exnihilo/items/seeds/ItemSeedRubber.java) · [IC2 連携](https://github.com/LegacyModdingMC/ex-nihilo/blob/e470c46d20386d28e6934e90bc794cb4d872e876/src/main/java/exnihilo/compatibility/IC2.java) · [MineFactory Reloaded 連携](https://github.com/LegacyModdingMC/ex-nihilo/blob/e470c46d20386d28e6934e90bc794cb4d872e876/src/main/java/exnihilo/compatibility/MineFactoryReloaded.java)
- 作物の種4種、草の種、菌糸の胞子 → `seedcactus.png`、`seedsugarcane.png`、`seedcarrot.png`、`seedpotato.png`、`grassseeds.png`、`ancientspores.png`。 [Creatio のアイテムテクスチャ](https://github.com/BloodyMods/ExNihiloCreatio/tree/75f60692a4257a62ba9f6831866e456d8526ec9d/src/main/resources/assets/exnihilocreatio/textures/items)
- 金のハンマーと圧縮金のハンマー → [Creatio の `hammergold.png`](https://github.com/BloodyMods/ExNihiloCreatio/blob/75f60692a4257a62ba9f6831866e456d8526ec9d/src/main/resources/assets/exnihilocreatio/textures/items/hammergold.png)
- エンドケーキとウィッチウォーター → `end_cake_top.png`、`end_cake_bottom.png`、`end_cake_side.png`、`end_cake_inner.png`、`fluidwitchwaterstill.png`、`fluidwitchwaterflow.png`。液体は上流のアニメーション設定も収録した。 [Creatio のブロックテクスチャ](https://github.com/BloodyMods/ExNihiloCreatio/tree/75f60692a4257a62ba9f6831866e456d8526ec9d/src/main/resources/assets/exnihilocreatio/textures/blocks)
- ウィッチウォーター入りバケツの液面は、Creatio のアニメーションからバニラの水入りバケツに合う範囲を切り出した。Forge 1.12 の汎用バケツと同様に、クライアントでバニラの空バケツに重ねて表示する。 [Creatio の液面テクスチャ](https://github.com/BloodyMods/ExNihiloCreatio/blob/75f60692a4257a62ba9f6831866e456d8526ec9d/src/main/resources/assets/exnihilocreatio/textures/blocks/fluidwitchwaterstill.png) · [Forge の汎用バケツモデル](https://github.com/MinecraftForge/MinecraftForge/blob/1.12.x/src/main/java/net/minecraftforge/client/model/ModelDynBucket.java)
- ドール6種 → [Creatio のアイテムテクスチャ](https://github.com/BloodyMods/ExNihiloCreatio/tree/75f60692a4257a62ba9f6831866e456d8526ec9d/src/main/resources/assets/exnihilocreatio/textures/items)。`doll.png`、`dollblaze.png`、`dollender.png`、`dollblizz.png`、`dollblitz.png`、`dollbasalz.png` を画像の変更なしで収録。

糸のメッシュはクライアントで白い羊毛のテクスチャから格子を生成する。生成した格子を、アイテムアイコンと篩に張った状態の上面に使う。

磁器バケツには KnightMiner の **Ceramics** 1.12 の `unfired_bucket.png`、`clay_bucket_base.png`、`clay_bucket_cover.png` を収録した。中身入りのアイコンはベースと覆いの間に着色した液面を合成している。MIT ライセンスと著作権表示を [Ceramics-MIT.txt](../src/main/resources/META-INF/licenses/Ceramics-MIT.txt) として JAR に同梱する。 [Ceramics のテクスチャ](https://github.com/KnightMiner/Ceramics/tree/1d91a716a8144474973cf8c246cc06bc341f9372/src/main/resources/assets/ceramics/textures/items)

木製バレルは Creatio の木製バレルと同じく、木材に対応するバニラの板材テクスチャを使う。[Creatio の木製バレルモデル](https://github.com/BloodyMods/ExNihiloCreatio/blob/75f60692a4257a62ba9f6831866e456d8526ec9d/src/main/resources/assets/exnihilocreatio/models/block/block_barrel0.json)

Industria は **Ex Astris** の自動篩の本体・網・GUI のスロットのテクスチャと、自動ハンマーの本体・アームのモデルとテクスチャを使う。Mike Lydeamore（insaneau）と LoveHoly のプロジェクトで、上流 README はテクスチャ協力者として Nark を記載している。各素材は MIT ライセンスで配布された Ex Astris 1.16-36 から変更せずに収録し、[ExAstris-MIT.txt](../src/main/resources/META-INF/licenses/ExAstris-MIT.txt) を同梱する。 [上流のテクスチャ](https://github.com/MikeLydeamore/Ex-Astris/tree/fe6bd1b736c1eaf87306ccfc4a1e1ac7b39e811c/src/main/resources/assets/exastris/textures) · [上流のモデル](https://github.com/MikeLydeamore/Ex-Astris/tree/fe6bd1b736c1eaf87306ccfc4a1e1ac7b39e811c/src/main/resources/assets/exastris/models) · [配布元のライセンス](https://www.curseforge.com/minecraft/mc-mods/ex-astris/license)
