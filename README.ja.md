---
type: Project Overview
title: Opera Omnia Ex Nihilo（日本語）
description: Minecraft 1.7.10 向け SkyBlock MOD の導入、遊び方、モジュール一覧。
---

# Opera Omnia Ex Nihilo

[English](README.md) · **日本語** · [简体中文](README.cn.md)

**Opera Omnia Ex Nihilo（OOEN）** は Minecraft 1.7.10 向けの SkyBlock 資源獲得・加工 MOD です。木と葉から糸と土を作り、篩で種や鉱石を集め、圧縮や
RF 機械で作業を自動化できます。

## 導入と遊び方

1. Minecraft **1.7.10** と Forge **10.13.4.1614** の環境を用意し、
   [GitHub Releases](https://github.com/erialsan/Opera-Omnia-Ex-Nihilo/releases/latest) または
   [CurseForge](https://www.curseforge.com/minecraft/mc-mods/opera-omnia-ex-nihilo) から配布 JAR を取得します。
2. OOEN **0.1.4 以降**では、OOEN と、Forgelin・GTNHLib・ModularUI2 および各ライブラリが指定する依存 MOD を `mods/`
   に置きます。マルチプレイではクライアントとサーバーの両方に導入します。 [必要バージョンと配布元](docs/getting-started.md#必須依存)
3. 新規ワールドで **Void World**
   を選ぶと、木1本から始められます。通常ワールドでも遊べます。クロークで葉からシルクワームを集め、糸のメッシュと堆肥の土を用意して、最初の篩にかけましょう。 [プレイガイド](docs/playtest.md)

**任意の連携**として、CoFH Core を入れると RF 機械、Waila で照準先の状態表示、NEI でレシピ、GuideNH で日英のゲーム内ガイドが使えます。JAOPCA
は金属の判定と別名の照合に使えます。 [連携と使い方](docs/playtest.md)

OOEN **0.1.4 以降**では FalsePatternLib は任意です。併用する MOD が要求する場合に追加してください。

**0.2.0 への更新前に**、ワールドと設定をバックアップし、通常篩・圧縮篩からメッシュと素材を取り出してください。Materia
の鉱石砂利・砂・塵ブロックは在庫・設置分とも精錬し、Magical Dirt は使い切るか撤去してください。これらの旧ブロック ID
と篩の中身は移行されません。現行版の設定は `config/ooen/materia.cfg`（0.2.0 以前は `config/ooen_materia.cfg`）に保存されるため、削除せずに引き継いでください。[0.2.0 リリースノート](.changelogs/0.2.0.md)

**0.1.1 以前からの更新**では、旧ブロックメタデータや旧 NBT
だけに保存された樽の内容・進捗は引き継がれません。更新前に該当する樽の中身を回収してください。 [0.1.2 リリースノート](https://github.com/erialsan/Opera-Omnia-Ex-Nihilo/releases/tag/0.1.2)

## OOEN の長所

- **`!!` なしの Kotlin 実装。** MOD 本体の実装を Kotlin で書き（GTNHLib の `@Config` 定義のみ仕様上 Java を使用）、非 null アサーションを CI で禁止しています。外部 API
  から値が得られない場面を明示的に扱い、null に強い実装にしています。
- **必須ライブラリは 100% モダンな 1.7.10 向け。** Forgelin、GTNHLib、ModularUI2
  を採用しています。 [依存関係](docs/getting-started.md#必須依存)
- **幅広い MOD 互換と、後発の Ex Nihilo 派生 MOD からのバックポート。** OreDictionary や JAOPCA を利用し、AE2 や Thermal
  系などと連携します。Creatio の篩・変換、Ex Compressum の圧縮・動物のエサ、Ex Deorum を参考にした散水などを 1.7.10
  で遊べます。 [クレジットと参照元](docs/credits.md)

## 各モジュール

全10モジュールが1つの JAR に入っています。外部 MOD 向けの機能は対応 MOD の導入時に使えます。

| モジュール       | ゲーム内の役割                                                                                                                      |
|------------------|-------------------------------------------------------------------------------------------------------------------------------------|
| **Fundamentum**  | クローク、シルクワーム、虫食いの葉、堆肥バレル。木と葉から糸と土を作る。                                                            |
| **Cribrum**      | 手動篩と強化できるメッシュ。土・砂・砂利・塵・葉などから種や素材を集める。                                                          |
| **Materia**      | ホワイトリストと金属カタログ。鉱石小片をまとめ、鉱石砂利・砂・塵をインゴットに精錬する。                                            |
| **Malleus**      | ハンマーと Ore Smasher。丸石を砂利・砂・塵へ砕き、鉱石ブロックを加工する。                                                          |
| **Transmutatio** | 石の樽、木と磁器のるつぼ、ウィッチウォーター、エンドケーキ。液体やブロックを変換する。                                              |
| **Industria**    | CoFH Core の RF で動く自動篩と自動ハンマー。ホッパーで素材や生成物を運ぶ。                                                          |
| **Compressio**   | 圧縮ブロック、圧縮篩、圧縮ハンマー。まとめた素材を一度に加工する。                                                                  |
| **Vita**         | じょうろ、動物のエサ、召喚ドール。作物を育て、動物や Mob を呼び寄せる。                                                             |
| **Genesis**      | 木1本から始まる Void World。専用サーバーでは `level-type=ooen_void` を指定する。                                                    |
| **Nexus**        | AE2 のプレスやスカイストーン、Thermal 系のドール、Redstone Arsenal の電動工具、IC2・MineFactory Reloaded のゴムの木などを連携する。 |

## ドキュメントと開発

[プレイガイド](docs/playtest.md) · [ドキュメントの目次](docs/index.md) · [更新履歴](docs/log.md) · [クレジットとライセンス](docs/credits.md) · [OKF バンドル](index.md)

開発クライアントは JDK 25 で起動します。 [開発環境と起動](docs/getting-started.md)

```sh
VERSION=0.0.0-dev ./gradlew runClient25
```
