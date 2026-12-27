---
type: Code Review
title: Opera Omnia Ex Nihilo 1.0 前のコードレビュー（0.2.0hotfix2）
description: 0.2.0hotfix2（051902d）時点の 1.0 前コードレビュー記録。主要指摘は 0.3.x で対応済み。
tags: [archive, review]
status: deprecated
generated: { by: "antigravity/gemini", at: "2026-12-27T04:16:00Z" }
---

# Opera Omnia Ex Nihilo 1.0 前のコードレビュー

> **アーカイブ注記**: 0.2.0hotfix2（`051902d`）時点のレビュー記録です。配布 JAR の検証・Detekt の CI 組み込み・循環依存解消・篩／樽／エンドケーキの不具合など主要な指摘は 0.3.5 までに対応済みのため、履歴として保管しています。

対象は `main` の `051902d`（`0.2.0hotfix2`）。優先度は P1 がリリース条件、P2 が機能または保守性への影響、P3
が個別の整理を示す。 [対象コミット](https://github.com/erialsan/Opera-Omnia-Ex-Nihilo/commit/051902dcc7f8280941038d8bd5b01e941c899ce2)

## リリースと動作

- **P1 配布 JAR の起動を公開前に確認する。** 回帰テストは JDK 25 で開発用のクラスを読み込む。クライアントの起動確認は
  `runClient25` でタイトル画面まで進み、タグの公開ジョブではスキップされる。配布用 JAR をサポート対象の Forge
  構成で起動し、専用サーバーでワールドの作成と再読み込みまで確認するチェックを公開条件に加えたい。1.0 から維持する登録
  ID、メタデータ、NBT、設定の代表例も回帰テストに残せる。 [回帰テスト](../../build.gradle.kts#L24-L40) · [CI](../../.github/workflows/build-and-test.yml#L49-L63) · [互換性方針](../../AGENTS.md#互換性)
- **P2 篩から取り外したメッシュや処理結果が失われる経路がある。** 篩はメッシュや投入物をタイルから先に消去する。持ち物に収まらない分は地面に出すが、
  `collectBlockOutput` は `spawnEntityInWorld` の戻り値を使わない。併用 MOD が Forge
  のエンティティ生成イベントをキャンセルすると、未回収分が消える。回収の成否を呼び出し元に返し、残った分を保持する。 [篩の取り外しと処理](../../src/main/kotlin/ooen/cribrum/Sieve.kt#L112-L119) · [回収処理](https://github.com/erialsan/Opera-Omnia-Ex-Nihilo/blob/051902dcc7f8280941038d8bd5b01e941c899ce2/src/main/kotlin/ooen/ItemStacks.kt#L25-L49) · [Forge の生成イベント](https://github.com/MinecraftForge/MinecraftForge/blob/1.7.10/src/main/java/net/minecraftforge/event/entity/EntityJoinWorldEvent.java#L8-L22)
- **P2 エンドケーキが予定より早く回復する。** Minecraft 1.7.10 の `BlockCake` はコンストラクタでランダム tick
  を有効にする。継承したフラグにより、1切れを回復する `updateTick` が、予約した 12,000 tick に加えてランダム tick
  からも実行される。ランダム tick
  を無効にし、ガイドの回復間隔をテストに固定する。 [EndCake](../../src/main/kotlin/ooen/transmutatio/EndCake.kt#L16-L41) · [プレイガイド](../playtest.md#エンドケーキ)
- **P2 醸造中に菌糸がなくなると樽が停止し、排水もできない。** 菌糸が 0
  個になるとウィッチウォーターへの進捗が止まる。進捗が正の間、排水と新しい投入は両方拒否される。醸造の中断または排水のルールを決め、菌糸の撤去とセーブ再読み込みを検証する。堆肥、液体反応、醸造、召喚を一つのクラスが管理しているため、各工程で可能な操作を状態として明示すると見通しがよくなる。 [樽の状態](../../src/main/kotlin/ooen/fundamentum/BarrelContents.kt#L38-L104) · [醸造の更新](../../src/main/kotlin/ooen/fundamentum/BarrelContents.kt#L240-L261) · [排水](../../src/main/kotlin/ooen/fundamentum/BarrelContents.kt#L332-L362)

## 責務と整理

- **P2 機能パッケージ間に循環参照がある。** `Compressio` は `Cribrum` の `Sieve` を利用し、`Cribrum` のレシピは逆に
  `CompressedBlocks` を参照する。圧縮ブロックを通常入力に変換する責務を `Compressio` に置くと参照を一方向にできる。また、
  `Fundamentum` の Waila アダプターは、それに依存する `Cribrum` などを直接参照する。Waila の統合登録を `Nexus`
  側に置けば、基礎モジュールの責務を絞れる。 [Compressio](../../src/main/kotlin/ooen/compressio/Compressio.kt#L11-L35) · [SieveRecipes](../../src/main/kotlin/ooen/cribrum/SieveRecipes.kt#L108-L117) · [WailaTooltips](https://github.com/erialsan/Opera-Omnia-Ex-Nihilo/blob/051902dcc7f8280941038d8bd5b01e941c899ce2/src/main/kotlin/ooen/fundamentum/WailaTooltips.kt#L18-L44)
- **P2 Detekt の結果を PR で確認する。** 同梱設定と Nix が指定する Detekt 1.23.8 で `src/main/kotlin`
  を解析し、73件（終了コード2）を確認した。例として `BarrelRenderer.register` の循環的複雑度は17、
  `ThaumcraftResearch.registerInfusionResearch` は66行で、どちらも設定上の基準を超えている。挙動を追いにくい箇所から整理し、Detekt
  を CI
  の検証に加える。 [解析手順](../getting-started.md#kotlin-の静的解析) · [BarrelRenderer](../../src/main/kotlin/ooen/fundamentum/BarrelRenderer.kt#L24) · [ThaumcraftResearch](../../src/main/kotlin/ooen/nexus/ThaumcraftResearch.kt#L237)
- **P3 警告抑制の理由をコールバックの近くに書く。** `@Suppress("UnusedParameter")` は複数の Forge ライフサイクル処理で使われている。
  `Nexus` には「Forge が引数型で処理を選ぶ」と説明があり、`Cribrum` や `Industria`
  の同じ抑制にもこの理由を添えられる。反射で呼ばれるインスタンスファクトリーの抑制には理由が記載されている。 [Cribrum](../../src/main/kotlin/ooen/cribrum/Cribrum.kt#L155-L158) · [Industria](../../src/main/kotlin/ooen/industria/Industria.kt#L56-L59) · [Nexus のコメント](../../src/main/kotlin/ooen/nexus/Nexus.kt#L42-L50)
- **P3 検証用 Gradle オプションを整理する。** `-PooenProbe=jaopca` などは `probes/<名前>/probe.gradle`
  を読み込むが、対象コミットのツリーには `probes/`
  が存在しない。新規チェックアウトでは設定段階で失敗する。継続使用するなら必要なスクリプトを収録し、終了した実験なら分岐を削除する。 [Gradle 設定](https://github.com/erialsan/Opera-Omnia-Ex-Nihilo/blob/051902dcc7f8280941038d8bd5b01e941c899ce2/build.gradle.kts#L97-L125)

篩のドロップ表と金属ホワイトリストは既に同梱 JSON に分離されている。既存の回帰テストは JSON レシピ、NBT、RF
機械の搬出待ちなどをカバーしている。 [篩のドロップ表](../../src/main/resources/ooen/cribrum/sieve_drops.json) · [金属ホワイトリスト](../../src/main/resources/ooen/materia/metal_whitelist.json) · [回帰テストの範囲](../getting-started.md#ci-とリリース)

## 検証範囲

同じコミットの GitHub Actions でビルド、回帰テスト、開発用クライアントのタイトル画面描画、リリース公開の成功を確認した。公開
JAR は GitHub Release の SHA-256 と一致し、基本クラス236件は Java 8 形式だった。ゲーム内の不具合は静的レビューによる指摘で、配布
JAR
を使った専用サーバー起動は未検証。 [Build and test](https://github.com/erialsan/Opera-Omnia-Ex-Nihilo/actions/runs/47078500592) · [Release](https://github.com/erialsan/Opera-Omnia-Ex-Nihilo/actions/runs/47078501676) · [公開 JAR](https://github.com/erialsan/Opera-Omnia-Ex-Nihilo/releases/tag/0.2.0hotfix2)

## Kotlin 2.4.10 の非推奨 API と記法

JetBrains 公式 Kotlin Skills の `kotlin-tooling-java-to-kotlin` を使い、Java API の挙動を保ったまま Kotlin
の記法を適用できる箇所を確認した。同梱スキルと参照資料は公式リポジトリの `087f568` と一致した。公式ドキュメント MCP では
Kotlin 2.4 の互換性ガイド、Java
相互運用、列挙型、範囲、コンパイラ設定を参照した。 [公式スキル](https://github.com/Kotlin/kotlin-agent-skills/tree/087f5689c1934135ed58718cdf524525e452b7e9/skills/kotlin-tooling-java-to-kotlin) · [公式 Kotlin AI Skills の説明](https://kotlinlang.org/docs/kotlin-ai-skills.html) · [2.4 の互換性ガイド](https://kotlinlang.org/docs/compatibility-guide-24.html)

- **既存の Kotlin ソースに、置き換えが必要な非推奨 API は確認されなかった。** 全体の `build` と Forge 回帰テストがローカルで成功した。さらに
  Kotlin 2.4.10 の `-Wextra` と診断名表示を一時的に有効にして本体と回帰テストを再コンパイルし、Kotlin
  の警告は出なかった。定番の旧式呼び出しも確認し、独自の列挙型には `entries`、文字列の小文字化には `lowercase()`、Gradle には
  `compilerOptions`
  が使われている。 [Kotlin の設定](../../settings.gradle.kts#L18-L22) · [コンパイラ設定](../../build.gradle.kts#L6-L9) · [MeshTier](../../src/main/kotlin/ooen/cribrum/MeshTier.kt#L21-L25) · [コンパイラ診断オプション](https://kotlinlang.org/docs/compiler-reference.html)
- **P3 `Sieve` の `getWorldObj()` は `worldObj` に統一できる。** 4箇所にメソッド形式が残っている。同じ Forge
  クラスを使った試験では、両方の記法が同じ `TileEntity.getWorldObj()`
  呼び出しにコンパイルされた。 [Sieve](../../src/main/kotlin/ooen/cribrum/Sieve.kt#L186-L217) · [Java の getter と合成プロパティ](https://kotlinlang.org/docs/java-interop.html#getters-and-setters)
- **`FluidStack.getFluid()` は維持する。** Kotlin 2.4.10 で `stack.fluid` を試すと、getter と同名の非推奨 Java
  フィールドへの直接アクセスが生成される。Forge 1.7.10 の getter
  は登録情報を参照し、フィールドはワールドを読み込んだ後に古い値を返し得る。 [使用箇所](https://github.com/erialsan/Opera-Omnia-Ex-Nihilo/blob/051902dcc7f8280941038d8bd5b01e941c899ce2/src/main/kotlin/ooen/FluidItems.kt#L104-L118) · [Forge の FluidStack](https://github.com/MinecraftForge/MinecraftForge/blob/1.7.10/src/main/java/net/minecraftforge/fluids/FluidStack.java#L19-L30)
- **P3 上限を含まない範囲の表記を揃えられる。** 既に `..<` を使う入力検証がある。 `0 until sizeInventory` のような箇所も
  `0..<sizeInventory` と書ける。どちらも Kotlin 2.4.10 で利用できる。 `0`
  や整数の境界値を含む試験で同じ範囲になることを確認した。 [従来表記](../../src/main/kotlin/ooen/industria/AutoMachineTile.kt#L192-L203) · [既存の新表記](../../src/main/kotlin/ooen/cribrum/SieveRecipes.kt#L250-L253) · [範囲と進行](https://kotlinlang.org/docs/ranges.html)
- **P3 `Math.round` に Kotlin 標準ライブラリの選択肢がある。** 釣果の計算では `Double.roundToLong()`
  が使える。整数の中間値を含む有限値の試験で同じ丸め結果を確認した。`NaN`
  を受けた場合の挙動は異なるため、置き換えるなら入力の前提を確認する。 [釣果の計算](../../src/main/kotlin/ooen/cribrum/SieveRecipes.kt#L132-L143) · [roundToLong](https://kotlinlang.org/api/core/kotlin-stdlib/kotlin.math/round-to-long.html)
