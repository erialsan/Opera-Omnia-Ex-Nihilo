---
type: Module Guide
title: Materia の金属カタログ
description: 金属の検出、ホワイトリスト、鉱石素材の登録と加工。
---

# Materia の金属カタログ

タイトル画面の Mods から Materia を選び、Config の「金属のホワイトリスト」で対象を指定する。専用サーバーでは
`config/ooen/materia.cfg` の `materials.metalWhitelist` を編集する。JAOPCA
の素材名を大文字・小文字も含めて指定し、編集後は再起動する。合金や別名で検出された素材にも個別の許可が必要。空のリストでは全素材を無効にできる。

初期値は [同梱ホワイトリスト](../src/main/resources/ooen/materia/metal_whitelist.json) を参照。0.2.0 への更新時も
`config/ooen/materia.cfg`（旧版では `config/ooen_materia.cfg`）は削除しない。保存済みのリストはそのまま使われるため、0.2.0 で初期値に加わった金属も使いたい場合は個別に追記する。

同梱リストにある金属の鉱石ブロックと小片は、ホワイトリストから外したりインゴットの供給元がなくなったりしても ID
が残る。独自に追加した金属は `materials.registeredExtraMetals` に記録する。セーブで使った ID
を残すため、この項目は消さない。マルチプレイでは同じ設定ファイルをクライアントとサーバーで使う。

ホワイトリストにあり、鉱石辞書で対応するインゴットか粉が見つかった素材は、篩のドロップ、鉱石辞書への登録、Materia
の加工レシピ、クリエイティブタブや NEI の表示の対象になる。JAOPCA がある場合は素材の別名も参照する。Forge
がインゴット扱いするバニラのレンガは対象外。

同じ素材・形態の小片アイテム4個を 2×2 に並べると、Materia の鉱石砂利・鉱石砂・鉱石塵ブロックになる。篩やハンマーによる粉砕からは
Materia の小片が出る。OreDictionary に登録された他 MOD の小片もクラフトに使える。かまどの精錬レシピは対応するインゴットがある場合に登録し、同じ
OreDictionary キーではバニラを優先して、登録 ID とメタデータの順で精錬先を決める。

0.2.0 の鉱石ブロックは金属ごとに1つの登録 ID を使う。たとえば銅は `ooen_materia:copper_ore` で、メタデータは砂利が0、砂が1、塵が2。小片の
ID と OreDictionary のキーは従来どおり。

`MetalCatalog.candidates("Iron", MetalForm.GRAVEL)` のように素材名と形態を指定して候補を取得できる。鉱石ブロックの場合は
Materia のブロックが返る。ブロックは `ooenOreGravel`、`ooenOreSand`、`ooenOrePowder`、小片は `ooenSmallOreGravel`、
`ooenSmallOreSand`、`ooenSmallOrePowder` を接頭辞に使う。

鉱石砂利・鉱石砂・鉱石塵は標準の鉱石辞書キー（銅なら `oreCopper`）にも登録され、このキーを入力に使う粉砕レシピに対応する。溶融金属が登録されていれば、磁器るつぼと
Tinkers’ Construct の精錬炉で各ブロックから 288 mB（インゴット2個分）を得られる。

JAOPCA 連携を開発クライアントで確認する場合は、対応する JAOPCA とその依存 MOD を実行環境の `mods/`
に置いて起動する。配布元は [開発環境と起動](getting-started.md#必須依存) を参照。

標準構成では鉄と金を扱える。銅などの追加金属は、導入 MOD が対応インゴットを登録した環境で利用できる。ネザライトは
`ingotNetherite` と `NetheriteIngot` に対応する。既存のホワイトリストで使う場合は `Netherite` を追加する。

ドラコニウムはティア4で、環境に登録された `ingotDraconium` を使う。既存のホワイトリストには `Draconium`
を追加する。覚醒ドラコニウムブロックは Transmutatio のるつぼの熱源として使える。

Metallurgy の鉱石素材は、砂利・砕いたネザーラック・砕いたエンドストーンから Materia
の鉱石砂利の小片として入手できる。既存のホワイトリストでマグネシウムを使う場合は `Magnesium` を追加する。
