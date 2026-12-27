---
type: Credits
title: クレジットとライセンス
description: 同梱テクスチャと参照した実装の出所、クレジット、適用ライセンス。
tags: [credits, license, assets]
generated: { by: "antigravity/gemini", at: "2026-12-27T04:16:00Z" }
---

# クレジットとライセンス

## プロジェクト

Beta 0.2 から OOEN 本体には GNU GPL
v3（GPL-3.0-only）を適用する。同梱する第三者素材の著作権表示と個別ライセンスは以下の出典に記載する。本文は [LICENSE](../LICENSE)
を参照。

## 篩の操作

手動で振るう間隔、メッシュの効率強化による進捗補正、5×5 の篩への素材配布と連鎖処理は **Ex Nihilo: Creatio** の挙動を参照し、Kotlin
で実装した。参照元は MIT
ライセンスで、著作権表示とライセンス本文を [ExNihiloCreatio-MIT.txt](../src/main/resources/META-INF/licenses/ExNihiloCreatio-MIT.txt)
として JAR に同梱する。

- [Creatio の篩の操作と連鎖処理](https://github.com/BloodyMods/ExNihiloCreatio/blob/1.12/src/main/java/exnihilocreatio/blocks/BlockSieve.java)
- [Creatio の篩のクールダウンと進捗処理](https://github.com/BloodyMods/ExNihiloCreatio/blob/1.12/src/main/java/exnihilocreatio/tiles/TileSieve.java)
- [小石の排出率の参照元になった Creatio の既定レシピ](https://github.com/BloodyMods/ExNihiloCreatio/blob/1.12/src/main/java/exnihilocreatio/recipes/defaults/ExNihilo.kt)
- 通常・圧縮篩の枠と脚の寸法を参照した。 [Creatio の篩モデル](https://github.com/BloodyMods/ExNihiloCreatio/blob/75f60692a4257a62ba9f6831866e456d8526ec9d/src/main/resources/assets/exnihilocreatio/models/block/block_sieve.json)

## じょうろ

1 mB を4 tick ごとに消費する散水間隔は、thedarkcolour の **Ex Deorum** の挙動を参考にした。Vita
の実装とテクスチャはこのプロジェクトで作成した。 [Ex Deorum のじょうろ](https://github.com/thedarkcolour/ExDeorum/blob/1.21.1/src/main/java/thedarkcolour/exdeorum/item/WateringCanItem.java)

## ストレイナーと樽の牛乳

ストレイナーのクラフトと漁獲、およびウシが乗った樽に牛乳がたまる仕組みは **Fabricae Ex Nihilo** の挙動を参考に、Minecraft
1.7.10
向けに実装した。 [ストレイナーの処理](https://github.com/LordDeatHunter/FabricaeExNihilo/blob/333b0fa8b7b5a08e7cd72dd79d1808e89b4edc35/src/main/java/wraith/fabricaeexnihilo/modules/strainer/StrainerBlockEntity.java) · [樽の処理](https://github.com/LordDeatHunter/FabricaeExNihilo/blob/333b0fa8b7b5a08e7cd72dd79d1808e89b4edc35/src/main/java/wraith/fabricaeexnihilo/modules/barrels/BarrelBlock.java)

## 雨水とウィッチウォーター

変換の進捗をバレルの表面に反映する仕組みは Creatio を参考にした。OOEN
では堆肥化、醸造、るつぼでの溶解に、元の素材と生成物を重ねるクロスフェードを使う。 [Creatio の堆肥化](https://github.com/BloodyMods/ExNihiloCreatio/blob/75f60692a4257a62ba9f6831866e456d8526ec9d/src/main/java/exnihilocreatio/barrel/modes/compost/BarrelModeCompost.java) · [Creatio の液体変換](https://github.com/BloodyMods/ExNihiloCreatio/blob/75f60692a4257a62ba9f6831866e456d8526ec9d/src/main/java/exnihilocreatio/barrel/modes/transform/BarrelModeFluidTransform.java)

樽と木のるつぼの雨水収集、ガラス瓶の水量、ウィッチウォーターの土・ネザーラック生成は **Ex Deorum**
の挙動を参考にした。 [Deorum の樽](https://github.com/thedarkcolour/ExDeorum/blob/9b7b15d52d4be942335aac333e8cd402e28cc92d/src/main/java/thedarkcolour/exdeorum/blockentity/BarrelBlockEntity.java) · [流体の接触反応](https://github.com/thedarkcolour/ExDeorum/blob/9b7b15d52d4be942335aac333e8cd402e28cc92d/src/main/java/thedarkcolour/exdeorum/event/EventHandler.java)

## 動物のエサ

Vita のエサは、BlayTheNinth の **Ex Compressum** のレシピとスポーン条件を参考に、Minecraft 1.7.10
向けに実装した。エサのテクスチャはこのプロジェクトで作成した。 [Minecraft Japan Wiki の Ex Compressum 解説](https://minecraftjapan.miraheze.org/wiki/MOD%E8%A7%A3%E8%AA%AC/ExNihilo/Ex_Compressum)

## ドールと木のるつぼ

Vita と Nexus のドールは **Ex Nihilo** の召喚方法と **Ex Nihilo: Creatio** のレシピを参考にした。木のるつぼの配置も
Creatio
に準拠する。 [Ex Nihilo Wiki のドール解説](https://ex-nihilo-minecraft.fandom.com/wiki/Dolls) · [Minecraft Japan Wiki の Ex Nihilo 解説](https://minecraftjapan.miraheze.org/wiki/MOD%E8%A7%A3%E8%AA%AC/ExNihilo) · [Creatio の木のるつぼのレシピ](https://github.com/BloodyMods/ExNihiloCreatio/blob/75f60692a4257a62ba9f6831866e456d8526ec9d/src/main/resources/assets/exnihilocreatio/recipes/crucible_wood.json)

木製・焼成るつぼの寸法は Creatio
の標準モデルを参照した。 [Creatio のるつぼモデル](https://github.com/BloodyMods/ExNihiloCreatio/blob/75f60692a4257a62ba9f6831866e456d8526ec9d/src/main/resources/assets/exnihilocreatio/models/block/block_crucible_big.json)

## 木樽の染み出し、灰、骨のクローク

木樽の染み出しは **Ex Nihilo Omnia** 1.12 の対象ブロック、真下1段の範囲、液量と雨による補正を基に実装した。棒を焼いて得る灰と骨4本を使うクロークのレシピは
Omnia 1.10
を参考にした。 [染み出し処理](https://github.com/Jozufozu/ExNihiloOmnia/blob/de2c582686fcf3014201b208bb68b0f037a4542a/src/main/kotlin/com/jozufozu/exnihiloomnia/common/blocks/barrel/logic/states/BarrelStateFluid.kt) · [灰の製錬レシピ](https://github.com/Jozufozu/ExNihiloOmnia/blob/2102972f182c39fc3e6cd1c477958451a38e2a48/src/main/java/exnihiloomnia/crafting/recipes/MiscRecipes.java) · [骨のクロークのレシピ](https://github.com/Jozufozu/ExNihiloOmnia/blob/2102972f182c39fc3e6cd1c477958451a38e2a48/src/main/java/exnihiloomnia/crafting/recipes/CrookRecipes.java)

## ガラスの樽

透明・色付きガラスの樽とクラフトレシピは **Ex Nihilo Omnia** 1.10 を参考にした。OOEN
の樽モデルにバニラのガラスのテクスチャを使い、側面からも中身が見えるようにした。 [Omnia のガラスの樽](https://github.com/Jozufozu/ExNihiloOmnia/blob/2102972f182c39fc3e6cd1c477958451a38e2a48/src/main/java/exnihiloomnia/blocks/ENOBlocks.java) · [Omnia の樽のレシピ](https://github.com/Jozufozu/ExNihiloOmnia/blob/2102972f182c39fc3e6cd1c477958451a38e2a48/src/main/java/exnihiloomnia/crafting/recipes/BarrelRecipes.java)

## AE2 連携レシピ

Nexus の AE2 連携は、NovaMachina Mods の **Ex Nihilo: Sequentia - AE Addon** の粉砕・篩・溶岩バレルのレシピを参考に、Minecraft
1.7.10 の AE2 と OOEN
のメッシュ構成に合わせて実装した。 [ExNihiloAE のレシピ](https://github.com/NovaMachina-Mods/ExNihiloAE/tree/e1fd3601645a66ac493eaba2c995ec80a274e799/src/generated/resources/data/exnihiloae/recipes)

## Nexus の連携

自動篩のアップグレード、篩やるつぼのレシピ、硬化石などは **Ex Astris Rebirth** のレシピと挙動を参考に、OOEN のメッシュ、鉱石辞書、機械
GUI に合わせて Kotlin で実装した。鉱石辞書で表せるレシピは本体に置き、特定 MOD の登録 ID や API を使う連携は Nexus
に置く。 [Ex Astris Rebirth のソース](https://github.com/Ex-Astris-Rebirth/Ex-Astris-Rebirth/tree/e3db7b9f957fe71855d51c8b255c73f7447c9f87)

Tinkers’ Construct の精錬炉で鉱石の各段階を溶かせる挙動は **Ex Fusile** も参照した。OOEN の鉱石ブロックは 288 mB、小片は
36 mB
を生成する。 [Ex Fusile の溶解レシピ登録](https://github.com/WanionCane/ExFusile/blob/master/src/main/java/wanion/exfusile/ExFusile.java)

Botania の素材で作るハンマーとクローク、マナでの耐久回復は **Ex Naturae**
を参考にした。 [Ex Naturae の道具](https://github.com/ChaoticTrials/ExNaturae/blob/1.19.x/src/main/java/de/melanx/exnaturae/item/ModItems.java)

Metallurgy の鉱石を振るう素材は **Ex Astris**
のオーバーワールド・ネザー・エンドの配分を参考にした。 [Ex Astris の Metallurgy 連携](https://github.com/MikeLydeamore/Ex-Astris/blob/fe6bd1b736c1eaf87306ccfc4a1e1ac7b39e811c/src/main/java/ExAstris/Bridge/Metallurgy.java)

人工蜂の巣、種油への浸漬、周囲のブロックによる巣の変化、葉や腐植土から出る蜂のレシピは **Ex Nihilo: Creatio**
を参考にした。 [巣のレシピ](https://github.com/BloodyMods/ExNihiloCreatio/blob/75f60692a4257a62ba9f6831866e456d8526ec9d/src/main/resources/assets/exnihilocreatio/recipes/artifical_hive.json) · [Forestry のレシピ](https://github.com/BloodyMods/ExNihiloCreatio/blob/75f60692a4257a62ba9f6831866e456d8526ec9d/src/main/java/exnihilocreatio/recipes/defaults/Forestry.java)

Thaumcraft の苗木は、浸魔祭壇を組み立てる前でも入手できるよう、ウィッチウォーターでジャングルの苗木をグレートウッドに変え、グレートウッドからシルバーウッドを浸魔する。

ゴムノキの苗木の選び方と登録名は Ex Nihilo 1.7.10
を参考にした。 [ゴムノキの種](https://github.com/LegacyModdingMC/ex-nihilo/blob/e470c46d20386d28e6934e90bc794cb4d872e876/src/main/java/exnihilo/items/seeds/ItemSeedRubber.java) · [IC2 連携](https://github.com/LegacyModdingMC/ex-nihilo/blob/e470c46d20386d28e6934e90bc794cb4d872e876/src/main/java/exnihilo/compatibility/IC2.java) · [MineFactory Reloaded 連携](https://github.com/LegacyModdingMC/ex-nihilo/blob/e470c46d20386d28e6934e90bc794cb4d872e876/src/main/java/exnihilo/compatibility/MineFactoryReloaded.java)

材質違いのクローク、氷の破片、小石投げ、ウィッチウォーターの2段植物レシピ、ミルクバケツを使ったスライム作り、追加の堆肥素材、粉砕機連携、空洞ネザーの要塞設定は
LegacyModdingMC 版を参考にした。石・鉄・金・ダイヤモンドのクロークと氷の破片の PNG は同版から GPL v3 のもとで取得し、JAR
に出典を同梱した。 [比較元のソース](https://github.com/LegacyModdingMC/ex-nihilo/tree/e470c46d20386d28e6934e90bc794cb4d872e876) · [GPL v3](https://github.com/LegacyModdingMC/ex-nihilo/blob/e470c46d20386d28e6934e90bc794cb4d872e876/LICENSE)

## ワールド生成

Genesis の Void World は、Ex Deorum の初期スポーン時の植樹と、LexManos の YUNoMakeGoodMap の空のワールドタイプを参考に、Forge
1.7.10
向けに実装した。 [Ex Deorum のスポーン処理](https://github.com/thedarkcolour/ExDeorum/blob/1.21.1/src/main/java/thedarkcolour/exdeorum/event/EventHandler.java) · [YUNoMakeGoodMap のワールドタイプ](https://github.com/LexManos/YUNoMakeGoodMap/blob/master/src/main/java/net/minecraftforge/lex/yunomakegoodmap/VoidWorldType.java)

## 奈落救済

Genesis の奈落救済（Forgiving Void）は、BlayTheNinth の **Forgiving Void** `1.12` ブランチ（MIT ライセンス）の挙動と設定項目を参照し、Kotlin
と Minecraft 1.7.10 向けに実装した。参照元の著作権表示と MIT
ライセンス本文を [ForgivingVoid-MIT.txt](../src/main/resources/META-INF/licenses/ForgivingVoid-MIT.txt)
として JAR に同梱する。 [Forgiving Void 1.12 のソース](https://github.com/TwelveIterations/ForgivingVoid/tree/17116f2309c8bf807deb270a51163f894a5a69cc) · [MIT ライセンス](https://github.com/TwelveIterations/ForgivingVoid/blob/17116f2309c8bf807deb270a51163f894a5a69cc/LICENSE)

## テクスチャ

### GNU GPL v3

以下のテクスチャは OOEN 本体と同じ GNU GPL v3 の下で取得し、同梱する。ライセンス本文と出典表記を JAR
に収録する。 [LICENSE](../LICENSE) · [ExNihiloAssets-GPL-3.0.txt](../src/main/resources/META-INF/licenses/ExNihiloAssets-GPL-3.0.txt)

- **Ex Nihilo 1.7.10**（原作者 Erasmus_Crowley、LegacyModdingMC
  のフォーク）。木のクローク、木の種5種（オーク、トウヒ、シラカバ、ジャングル、アカシア）、作物の種4種（サボテン、ニンジン、ジャガイモ、サトウキビ）、草の種、菌糸の胞子、磁器・炎・エンダーのドールを収録した。ダストには
  `IconBlockDust.png` を使う。Materia の鉱石ブロックには `IconGravel*`、`IconSand*`、`IconDust*`
  のベースとテンプレートを使う。ウィッチウォーターの液体ブロックには `IconWitchWaterStill.png` と
  `IconWitchWaterFlow.png`
  およびアニメーション設定を使う。 [アイテム画像](https://github.com/LegacyModdingMC/ex-nihilo/tree/e470c46d20386d28e6934e90bc794cb4d872e876/src/main/resources/assets/exnihilo/textures/items) · [ブロック画像](https://github.com/LegacyModdingMC/ex-nihilo/tree/e470c46d20386d28e6934e90bc794cb4d872e876/src/main/resources/assets/exnihilo/textures/blocks) · [GPL v3](https://github.com/LegacyModdingMC/ex-nihilo/blob/e470c46d20386d28e6934e90bc794cb4d872e876/LICENSE)
- **Ex Nihilo Omnia**（jozufozu）。ダークオークとゴムノキの種には `seed_dark_oak.png` と `seed_rubber.png` を使う。Materia
  の鉱石小片（砂利・砂・塵）には、それぞれ `ore_chunk_*`、`ore_crushed_*`、`ore_powder_*` のベースとテンプレートを使う。灰には
  `ash.png`、骨のクロークには `crook_bone.png` を使う。収録した PNG は GPL v3 表記のある 1.12.2-0.0.2 配布 JAR
  と一致する。 [アイテム画像](https://github.com/Jozufozu/ExNihiloOmnia/tree/de2c582686fcf3014201b208bb68b0f037a4542a/src/main/resources/assets/exnihiloomnia/textures/items) · [配布版と GPL v3 表記](https://www.curseforge.com/minecraft/mc-mods/ex-nihilo-omnia/files/2812778)
- **Ex Deorum**（thedarkcolour）。石の小石 `stone_pebble.png`、蚕蛾の幼虫 `silkworm.png`、焼いた蚕蛾の幼虫
  `cooked_silkworm.png`
  、エンドケーキの上面・底面・側面・断面の4枚を収録した。 [アイテム画像](https://github.com/thedarkcolour/ExDeorum/tree/9b7b15d52d4be942335aac333e8cd402e28cc92d/src/main/resources/assets/exdeorum/textures/item) · [ブロック画像](https://github.com/thedarkcolour/ExDeorum/tree/9b7b15d52d4be942335aac333e8cd402e28cc92d/src/main/resources/assets/exdeorum/textures/block) · [GPL v3](https://github.com/thedarkcolour/ExDeorum/blob/9b7b15d52d4be942335aac333e8cd402e28cc92d/LICENSE.md)
- **Ex Compressum 1.12.2**（BlayTheNinth）。木・石・鉄・金・ダイヤモンドの圧縮ハンマー5種、Ore
  Smasher、および丸石・土・砂利・砂・ダスト・ソウルサンド・ネザーラック・エンドストーン・火打石の圧縮ブロック9種を同じ
  GNU GPL v3 の下で取得し、画像の変更なしで同梱する。Chicken Stick、怒ったニワトリ、圧縮クローク、Bat
  Zapper、石炭と木炭のかけら、おがくず、圧縮ネザー砂利・エンド砂利、自動コンパクターと在庫保持版、マナ篩の GUI にも同じ版の
  PNG
  を使う。 [アイテム画像](https://github.com/TwelveIterations/ExCompressum/tree/44f65d2bbc44a1f2a004cd87702eadd8a5ec69ad/src/main/resources/assets/excompressum/textures/items) · [ブロック画像](https://github.com/TwelveIterations/ExCompressum/tree/44f65d2bbc44a1f2a004cd87702eadd8a5ec69ad/src/main/resources/assets/excompressum/textures/blocks) · [怒ったニワトリの画像](https://github.com/TwelveIterations/ExCompressum/blob/44f65d2bbc44a1f2a004cd87702eadd8a5ec69ad/src/main/resources/assets/excompressum/textures/entity/angry_chicken.png) · [GPL v3](https://github.com/TwelveIterations/ExCompressum/blob/44f65d2bbc44a1f2a004cd87702eadd8a5ec69ad/LICENSE)

Materia の鉱石ブロックと小片は、Ex Nihilo 1.7.10 と Ex Nihilo Omnia
と同様に、金属色をテンプレートに適用し、その透過度を保ってベース画像に重ねる。画像の合成はクライアントのテクスチャ読み込み時に行う。 [Ex Nihilo の合成処理](https://github.com/LegacyModdingMC/ex-nihilo/blob/e470c46d20386d28e6934e90bc794cb4d872e876/src/main/java/exnihilo/images/TextureDynamic.java) · [Omnia の合成処理](https://github.com/Jozufozu/ExNihiloOmnia/blob/de2c582686fcf3014201b208bb68b0f037a4542a/src/main/kotlin/com/jozufozu/exnihiloomnia/client/ores/textures/ExNihiloOreTextures.kt)

- **磁器素材**。磁器粘土には Ex Nihilo 1.7.10 の `ItemPorcelainBall.png` をそのまま使用する。未焼成るつぼのアイコンは
  `ModelCrucibleUnfired.png` を本家の形状に貼って描画し、焼成るつぼの表面には `ModelCrucible.png`
  の側面を使う。 [磁器粘土](https://github.com/LegacyModdingMC/ex-nihilo/blob/e470c46d20386d28e6934e90bc794cb4d872e876/src/main/resources/assets/exnihilo/textures/items/ItemPorcelainBall.png) · [未焼成るつぼ](https://github.com/LegacyModdingMC/ex-nihilo/blob/e470c46d20386d28e6934e90bc794cb4d872e876/src/main/resources/assets/exnihilo/textures/blocks/ModelCrucibleUnfired.png) · [焼成るつぼ](https://github.com/LegacyModdingMC/ex-nihilo/blob/e470c46d20386d28e6934e90bc794cb4d872e876/src/main/resources/assets/exnihilo/textures/blocks/ModelCrucible.png)

### Ex Nihilo: Creatio（MIT）

上流のライセンスに記載されたテクスチャのクレジットは **© 2019 Wolforce**。MIT ライセンスと著作権表示の全文を JAR
に同梱する。 [ExNihiloCreatio-MIT.txt](../src/main/resources/META-INF/licenses/ExNihiloCreatio-MIT.txt)

- ウィッチウォーター入りバケツの液面は、Creatio のアニメーションからバニラの水入りバケツに合う範囲を切り出した。Forge 1.12
  の汎用バケツと同様に、クライアントでバニラの空バケツに重ねて表示する。 [Creatio の液面テクスチャ](https://github.com/BloodyMods/ExNihiloCreatio/blob/75f60692a4257a62ba9f6831866e456d8526ec9d/src/main/resources/assets/exnihilocreatio/textures/blocks/fluidwitchwaterstill.png) · [Forge の汎用バケツモデル](https://github.com/MinecraftForge/MinecraftForge/blob/1.12.x/src/main/java/net/minecraftforge/client/model/ModelDynBucket.java)
- Thermal 連携のドール3種には `dollblizz.png`、`dollblitz.png`、`dollbasalz.png`
  を画像の変更なしで収録した。 [Creatio のアイテムテクスチャ](https://github.com/BloodyMods/ExNihiloCreatio/tree/75f60692a4257a62ba9f6831866e456d8526ec9d/src/main/resources/assets/exnihilocreatio/textures/items)
- 木・石・鉄・金・ダイヤモンドの通常ハンマー5種は Creatio の `1.12` ブランチから MIT
  ライセンスの下で取得し、画像の変更なしで同梱する。エメラルドとネザライトは、通常版には Creatio、圧縮版には Compressum
  の鉄ハンマー画像を描画時に着色して使う。 [Creatio のアイテムテクスチャ](https://github.com/BloodyMods/ExNihiloCreatio/tree/75f60692a4257a62ba9f6831866e456d8526ec9d/src/main/resources/assets/exnihilocreatio/textures/items) · [MIT ライセンス](https://github.com/BloodyMods/ExNihiloCreatio/blob/75f60692a4257a62ba9f6831866e456d8526ec9d/LICENSE)
- 粘土（未焼成・焼成）、ネザーラック、ブレイズ、プルプァ、プリズマリンのクロークの画像とブレイズのアニメーション設定を Creatio
  の MIT ライセンスのもとで収録した。回転動力、羊毛・コンクリートの粉砕、るつぼの追加熱源も Creatio
  の挙動を参考にした。 [クロークの画像](https://github.com/BloodyMods/ExNihiloCreatio/tree/75f6069/src/main/resources/assets/exnihilocreatio/textures/items/tools/crook) · [標準レシピ](https://github.com/BloodyMods/ExNihiloCreatio/blob/75f6069/src/main/java/exnihilocreatio/recipes/defaults/ExNihilo.kt)

### その他のテクスチャ

糸のメッシュはクライアントで白い羊毛のテクスチャから格子を生成する。生成した格子を、アイテムアイコンと篩に張った状態の上面に使う。

磁器バケツには KnightMiner の **Ceramics** 1.12 の `unfired_bucket.png`、`clay_bucket_base.png`、`clay_bucket_cover.png`
を収録した。バケツ本体は Ex Nihilo 1.7.10 の未焼成・焼成るつぼの色に合わせた。中身入りのアイコンはベースと覆いの間に着色した液面を合成している。MIT
ライセンスと著作権表示を [Ceramics-MIT.txt](../src/main/resources/META-INF/licenses/Ceramics-MIT.txt) として JAR
に同梱する。 [Ceramics のテクスチャ](https://github.com/KnightMiner/Ceramics/tree/1d91a716a8144474973cf8c246cc06bc341f9372/src/main/resources/assets/ceramics/textures/items)

木製バレルは Creatio
の木製バレルと同じく、木材に対応するバニラの板材テクスチャを使う。[Creatio の木製バレルモデル](https://github.com/BloodyMods/ExNihiloCreatio/blob/75f60692a4257a62ba9f6831866e456d8526ec9d/src/main/resources/assets/exnihilocreatio/models/block/block_barrel0.json)

Industria は **Ex Astris** の自動篩の本体・網・GUI のスロットのテクスチャと、自動ハンマーの本体・アームのモデルとテクスチャを使う。Mike
Lydeamore（insaneau）と LoveHoly のプロジェクトで、上流 README はテクスチャ協力者として Nark を記載している。各素材は MIT
ライセンスで配布された Ex Astris 1.16-36
から変更せずに収録し、[ExAstris-MIT.txt](../src/main/resources/META-INF/licenses/ExAstris-MIT.txt)
を同梱する。 [上流のテクスチャ](https://github.com/MikeLydeamore/Ex-Astris/tree/fe6bd1b736c1eaf87306ccfc4a1e1ac7b39e811c/src/main/resources/assets/exastris/textures) · [上流のモデル](https://github.com/MikeLydeamore/Ex-Astris/tree/fe6bd1b736c1eaf87306ccfc4a1e1ac7b39e811c/src/main/resources/assets/exastris/models) · [配布元のライセンス](https://www.curseforge.com/minecraft/mc-mods/ex-astris/license)

Ex Deorum 3.12 の篩・樽・粉砕レシピ、苔と石材別の資源入手、機械のレッドストーン設定を参考にした。赤砂や石材の圧縮画像は
OOEN
の既存の圧縮画像から作成した。 [Ex Deorum 3.12](https://github.com/thedarkcolour/ExDeorum/tree/9b7b15d52d4be942335aac333e8cd402e28cc92d) · [GPL v3](https://github.com/thedarkcolour/ExDeorum/blob/9b7b15d52d4be942335aac333e8cd402e28cc92d/LICENSE.md)

Fabricae Ex Nihilo 2.0.0 の血液・塩水・塩のテクスチャは MIT ライセンスのもとで収録した。著作権表示とライセンス全文は JAR
の [FabricaeExNihilo.txt](../src/main/resources/META-INF/licenses/FabricaeExNihilo.txt)
に同梱する。 [Fabricae Ex Nihilo のライセンス](https://github.com/LordDeatHunter/FabricaeExNihilo/blob/333b0fa/LICENSE)

水車、石の回転軸、回転粉砕機、回転篩の設置・インベントリ表示には **Ex Nihilo: Creatio 1.12** の OBJ と MTL
を変更せずに収録して使う。材質には上流の指定どおり、バニラの丸石・オークの板材・原木のテクスチャを割り当てる。回転部の描画順と動きは上流のレンダラーをもとに
Kotlin と Forge 1.7.10 に移植した。著作権表示と MIT ライセンスは JAR の [ExNihiloCreatio-MIT.txt](../src/main/resources/META-INF/licenses/ExNihiloCreatio-MIT.txt)
に同梱する。 [モデルと材質](https://github.com/BloodyMods/ExNihiloCreatio/tree/75f60692a4257a62ba9f6831866e456d8526ec9d/src/main/resources/assets/exnihilocreatio/models/block/obj) · [描画コード](https://github.com/BloodyMods/ExNihiloCreatio/tree/75f60692a4257a62ba9f6831866e456d8526ec9d/src/main/java/exnihilocreatio/client/renderers) · [MIT ライセンス](https://github.com/BloodyMods/ExNihiloCreatio/blob/75f60692a4257a62ba9f6831866e456d8526ec9d/LICENSE)
