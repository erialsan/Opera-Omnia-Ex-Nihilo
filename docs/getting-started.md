---
type: Development Guide
title: 開発環境と起動
description: Minecraft 1.7.10 向けのビルド、開発クライアント・サーバーの起動、静的解析、CI・リリース、依存関係。
tags: [development, build, ci, release, dependencies]
generated: { by: "antigravity/gemini", at: "2026-12-27T04:16:00Z" }
---

# 開発環境と起動

## 基準構成を起動する

Minecraft **1.7.10**、Forge **10.13.4.1614**、MCP **stable 12** を使う。ビルドは **JDK 25** と同梱の **Gradle 9.7.1**、GTNH
settings convention **2.0.37**。`gradle.properties` の `enableModernJavaSyntax = jvmDowngrader` で **JvmDowngrader**
を使用する。生成する MOD のベースクラスは Java 8 向けのバイトコードに変換する。GTNH のビルドツールを使うことと、ゲーム側に
GTNH パックを必須にすることは別である。

1. JDK 25 で以下を実行する。初回は Gradle、ツールチェーン、Minecraft、Forge 等の取得にネット接続が必要。Git
   タグのない作業コピーでは開発用の版を指定する。

   ```sh
   export VERSION=0.0.0-dev
   ./gradlew --version
   ./gradlew build
   ```

2. Wayland 環境に合わせ、クライアントは **`./gradlew runClient25`** でタイトルまで起動する（クライアントの実行環境は Java
   25）。JAOPCA を追加していない基準構成では、FML ログに `Materia metals: count=2 names=[Gold, Iron]` が出る。
3. `./gradlew runServer25` で開発用専用サーバーも起動する。初回の EULA 確認には、内容に同意する場合のみ応答する。サーバーでも同じログを確認し、
   `stop` で終了する。本番ワールドは使わない。

`./gradlew build` が出力する配布用ファイルは `build/libs/opera-omnia-ex-nihilo-<version>.jar`
。Fundamentum、Materia、Cribrum、Malleus、Transmutatio、Vita、Genesis、Nexus、Compressio、Industria がこの1本に入る。版番号の後ろにさらに
`-dev`、`-predowngrade`、`-sources` が付く JAR は開発用。

## Kotlin の静的解析

CI は Nix 開発シェルの Detekt で `src/main/kotlin` を解析する。リポジトリのルートで次を実行すると、同じチェックを再現できる。指摘がある場合の終了コードは
`2`。

```sh
nix develop .#lint --command detekt --input src/main/kotlin \
  --build-upon-default-config --config config/detekt/detekt.yml
```

[`config/detekt/detekt.yml`](../config/detekt/detekt.yml) の `MagicNumber` では、ブロック更新フラグの `3`、ブロック中心の
`0.5`、毎秒の tick 数の `20` など、Minecraft 1.7.10／Forge でよく使う値を許可している。例外は値単位で解析対象全体に適用される。

## CI とリリース

`./gradlew regressionTest` は画面やワールドを起動せず、Forge のクラスを使用してメッシュ・エンチャント、JSONC データ／レシピシステム、GTNHLib コンフィグ、樽の状態と NBT、粉砕・機械連携、RF 機械の進捗と搬出待ち、奈落救済、テクスチャスプライトなどを検証する。`check` と `build` からも実行される。

PR と `main`・`master` への push では、CI の `build-and-test` ジョブが以下を順に実行する。

1. Kotlin ファイル（`.kt`・`.kts`）内の非 null アサーション `!!` を禁止チェック（コメントや文字列内も検出）
2. Nix 環境での Detekt 静的解析（`nix develop .#lint`）
3. Nix 環境での Gradle ビルドと回帰テスト（`scripts/nix-gradle.sh --stacktrace build`）
4. 配布用 JAR の構成および Java 8 バイトコード（major 52 以下）の検証（`scripts/verify-dist-jar.sh`）
5. Wayland ヘッドレス環境でのクライアント起動確認（`nix develop .#clientSmoke --command scripts/check-client-startup.sh`）

Linux で同じ配布 JAR 検証とクライアント起動確認を行うには次を実行する。

```sh
scripts/verify-dist-jar.sh
nix develop .#clientSmoke --command scripts/check-client-startup.sh
```

`wlheadless-run` が Weston を起動し、`runClient25` の lwjgl3ify クライアントは Wayland で動く。このテストでは HotSwap
を無効にし、EndlessIDs と単体の FalsePatternLib を除いた構成で起動する。テスト用 MOD は単体の FalsePatternLib
がロードされていないことを検証し、タイトル画面を描画した時点でクライアントを終了する。ログは
`build/client-smoke/startup.log` に残る。

Linux では `nix develop` で `flake.lock` に固定された JDK 8・17・21・25 を利用できる。配布 JAR
の再現性を確認するには、対象の変更をコミットした上で次を実行する。

```sh
nix develop --command scripts/check-reproducible-build.sh
```

スクリプトは HEAD を別々の作業ディレクトリに取り出し、同じバージョン番号で2回ビルドして、配布 JAR の SHA-256 と全バイトを比較する。初回は
Gradle と依存ライブラリの取得にネット接続を使い、2回目は共有キャッシュを使う。Nix は JDK と開発環境を固定し、Gradle Wrapper
は配布 ZIP の SHA-256 を検証する。リリース用 CI も同じ Nix シェルでビルドする。特定のリリースを再ビルドする場合はタグをチェックアウトし、
`VERSION=<タグ> nix develop --command scripts/nix-gradle.sh build` を実行する。

外部 GitHub Actions はコミット SHA に固定している。Dependabot が毎週 GitHub Actions の更新を確認し、更新 PR を作成する。

GitHub の **Actions → Release → Run workflow** で対象ブランチを選び、`version` に `0.3.5` や `0.3.5-rc.1` などを入力する。同じ形式のタグを
push しても実行できる。`build-and-test.yml` の全検証（Detekt・ビルド・回帰テスト・配布 JAR の Java 8 バイトコード検証・クライアント起動確認）を通過後、ワークフローを実行したコミットに対応するタグで JAR 付きの GitHub Release を公開する。
`0.3.5-rc.1` のように接尾辞が付く版はプレリリースになる。

GitHub Release の公開後、同じ配布用 JAR
と変更履歴、および必須依存メタデータ（`forgelin-legacy`、`gtnhlib`、`modularui`）を [CurseForge のプロジェクト](https://www.curseforge.com/minecraft/mc-mods/opera-omnia-ex-nihilo)
にアップロードする。認証には GitHub Actions のシークレット `CF_API_TOKEN` を使う。通常版は Release、プレリリースは Beta
として登録する。アップロードに失敗した場合は、CurseForge の Files に対象版が登録済みかを確認してから `publish-curseforge`
ジョブを再実行する。

**Update Gradle** は毎週月曜 9:23（日本時間）に既定ブランチで実行する。**Actions → Update Gradle → Run workflow**
から手動でも実行できる。`updateBuildScript` と `updateDependencies` を順に実行し、差分があれば Detekt とビルドを通してからレビュー用 PR（`codex/gtnh-updates`）
を作成または更新する。依存関係の更新対象は GTNHGradle が対応する GTNH Maven の依存に限る。

更新 PR の作成には、リポジトリの **Settings → Actions → General → Workflow permissions** で **Allow GitHub Actions to
create and approve pull requests** を有効にする必要がある。更新 PR の CI は、GitHub 上で実行の承認が必要になることがある。

## 必須依存

OOEN の配布版を使う場合は、Minecraft 1.7.10 向けの以下の MOD をクライアント・専用サーバーの両方に入れる（括弧内はコード上の最低バージョン、開発環境のビルド時バージョンは [`dependencies.gradle`](../dependencies.gradle) を参照）。

- [Forgelin](https://github.com/LegacyModdingMC/Forgelin/releases/tag/2.4.3-2.4.10)（最低 `2.4.3-2.4.10`）：Kotlin
  コンパイラは提供されるランタイムと同じ 2.4.10 を使う。通常版は初回起動時に Kotlin ランタイムを取得する。
- [GTNHLib](https://www.curseforge.com/minecraft/mc-mods/gtnhlib)（最低 `0.12.26`）：全 10 モジュールの必須依存（コンフィグ GUI・同期、新 BlockState API、JSON モデル、VBO/VAO、JvmDowngrader スタブ等）。手動導入時は GTNHLib が指定する GTNHExtLib と UniMixins も入れる。
- [ModularUI2](https://github.com/GTNewHorizons/ModularUI2)（最低 `2.4.4-1.7.10`、開発時は `2.4.9-1.7.10`）：Industria の機械 GUI に使う必須依存。

単体の [FalsePatternLib](https://github.com/FalsePattern/FalsePatternLib) は、EndlessIDs など同時に使う MOD が要求する場合に追加する。

Forgelin が未導入か必要な版より古い場合、クライアントは Forge の必須 MOD 不足画面に `forgelin` を表示する。専用サーバーでは
Forge のログに不足した依存関係が出て、起動を中断する。

金属カタログは標準構成で OreDictionary を参照する。JAOPCA
の金属判定と別名を使う場合は、実行環境に [JAOPCA 1.7.10-W.0.8.32](https://www.curseforge.com/minecraft/mc-mods/jaopca/files/8859967)
を追加する。

Industria の自動篩と自動ハンマーを有効にするには、クライアントとサーバーに Minecraft 1.7.10
向けの [CoFH Core](https://www.curseforge.com/minecraft/mc-mods/cofh-core) を入れる。開発環境では
`./gradlew runClient25 -PooenCoFHCore` で追加できる。

Materia のホワイトリストの初期値は [同梱 JSON](../src/main/resources/ooen/materia/metal_whitelist.json) にある。既存の
`config/ooen/materia.cfg` にホワイトリストがあれば、その値を使う。

## 開発用の依存関係

開発環境では GTNH Maven の Waila `1.20.4` と NotEnoughItems `2.9.38-GTNH` を使う。配布環境では任意で導入でき、Waila で虫食い、樽とるつぼ、篩、動物のエサ、RF 機械の状態を照準先に表示できる。[Waila の配布元](https://github.com/GTNewHorizons/waila)

開発実行では、インベントリ整理に [Inventory Bogo Sorter 1.4.2-GTNH](https://github.com/GTNewHorizons/InventoryBogoSorter/releases/tag/1.4.2-GTNH)
を使い、描画・最適化・検証用に Angelica `2.2.61`、Hodgepodge `2.8.36`、CoreTweaks `0.3.7-GTNH`、CraftTweaker `3.5.0`、ModularUI `1.4.2`、Baubles-Expanded `2.3.2-GTNH` も読み込む。

`dependencies.gradle` で **BugTorch 1.3.1** と **ArchaicFix 0.8.0** を Modrinth Maven から、**JarJar 0.4.2-beta**、**Supernova 0.1.3**、プロファイラ用の **sparkNH 1.0.7**（`com.github.GTNewHorizons:spark`）を GTNH
Maven から取得する。いずれも `runtimeOnlyNonPublishable` で開発環境の実行時に使う。

通常の開発実行では、テスト用 MOD 間の ID 競合を防ぐため EndlessIDs 1.7.1 と、その依存先の FalsePatternLib 1.12.2
を追加する。ChunkAPI 0.8.1
は [ArchaicFix 0.8.0 のコンパイル時依存](https://github.com/embeddedt/ArchaicFix/blob/0.8.0/dependencies.gradle)
に合わせている。ChunkAPI 0.5.1 には ArchaicFix の照明処理が呼び出す `registerDataManager(DataManager, int)` がなく、起動時に
`NoSuchMethodError` になる。

JarJar の動作確認には、RetroFuturaBootstrap を使う `./gradlew runClient25` または `./gradlew runServer25` を使用する。

ゲーム内の操作は [プレイガイド](playtest.md)、データ設定は [カスタマイズとデータ設定](customization.md)、金属の検出と設定は [Materia の金属カタログ](materia.md) を参照。
