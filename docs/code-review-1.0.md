# Opera Omnia Ex Nihilo 1.0 前のコードレビュー

対象は `main` の `051902d`（`0.2.0hotfix2`）。優先度は P1 がリリース条件、P2 が機能または保守性への影響、P3 が個別の整理を示す。 [対象コミット](https://github.com/erialsan/Opera-Omnia-Ex-Nihilo/commit/051902dcc7f8280941038d8bd5b01e941c899ce2)

## リリースと動作

- **P1 配布 JAR の起動を公開前に確認する。** 回帰テストは JDK 25 で開発用のクラスを読み込む。クライアントの起動確認は `runClient25` でタイトル画面まで進み、タグの公開ジョブではスキップされる。配布用 JAR をサポート対象の Forge 構成で起動し、専用サーバーでワールドの作成と再読み込みまで確認するチェックを公開条件に加えたい。1.0 から維持する登録 ID、メタデータ、NBT、設定の代表例も回帰テストに残せる。 [回帰テスト](../build.gradle.kts#L24-L40) · [CI](../.github/workflows/build-and-test.yml#L49-L63) · [互換性方針](../AGENTS.md#互換性)
- **P2 篩から取り外したメッシュや処理結果が失われる経路がある。** 篩はメッシュや投入物をタイルから先に消去する。持ち物に収まらない分は地面に出すが、`collectBlockOutput` は `spawnEntityInWorld` の戻り値を使わない。併用 MOD が Forge のエンティティ生成イベントをキャンセルすると、未回収分が消える。回収の成否を呼び出し元に返し、残った分を保持する。 [篩の取り外しと処理](../src/main/kotlin/ooen/cribrum/Sieve.kt#L112-L119) · [回収処理](../src/main/kotlin/ooen/ItemStacks.kt#L25-L49) · [Forge の生成イベント](https://github.com/MinecraftForge/MinecraftForge/blob/1.7.10/src/main/java/net/minecraftforge/event/entity/EntityJoinWorldEvent.java#L8-L22)
- **P2 エンドケーキが予定より早く回復する。** Minecraft 1.7.10 の `BlockCake` はコンストラクタでランダム tick を有効にする。継承したフラグにより、1切れを回復する `updateTick` が、予約した 12,000 tick に加えてランダム tick からも実行される。ランダム tick を無効にし、ガイドの回復間隔をテストに固定する。 [EndCake](../src/main/kotlin/ooen/transmutatio/EndCake.kt#L16-L41) · [プレイガイド](playtest.md#エンドケーキ)
- **P2 醸造中に菌糸がなくなると樽が停止し、排水もできない。** 菌糸が 0 個になるとウィッチウォーターへの進捗が止まる。進捗が正の間、排水と新しい投入は両方拒否される。醸造の中断または排水のルールを決め、菌糸の撤去とセーブ再読み込みを検証する。堆肥、液体反応、醸造、召喚を一つのクラスが管理しているため、各工程で可能な操作を状態として明示すると見通しがよくなる。 [樽の状態](../src/main/kotlin/ooen/fundamentum/BarrelContents.kt#L38-L104) · [醸造の更新](../src/main/kotlin/ooen/fundamentum/BarrelContents.kt#L240-L261) · [排水](../src/main/kotlin/ooen/fundamentum/BarrelContents.kt#L332-L362)

## 責務と整理

- **P2 機能パッケージ間に循環参照がある。** `Compressio` は `Cribrum` の `Sieve` を利用し、`Cribrum` のレシピは逆に `CompressedBlocks` を参照する。圧縮ブロックを通常入力に変換する責務を `Compressio` に置くと参照を一方向にできる。また、`Fundamentum` の Waila アダプターは、それに依存する `Cribrum` などを直接参照する。Waila の統合登録を `Nexus` 側に置けば、基礎モジュールの責務を絞れる。 [Compressio](../src/main/kotlin/ooen/compressio/Compressio.kt#L11-L35) · [SieveRecipes](../src/main/kotlin/ooen/cribrum/SieveRecipes.kt#L108-L117) · [WailaTooltips](../src/main/kotlin/ooen/fundamentum/WailaTooltips.kt#L18-L44)
- **P2 Detekt の結果を PR で確認する。** 同梱設定と Nix が指定する Detekt 1.23.8 で `src/main/kotlin` を解析し、73件（終了コード2）を確認した。例として `BarrelRenderer.register` の循環的複雑度は17、`ThaumcraftResearch.registerInfusionResearch` は66行で、どちらも設定上の基準を超えている。挙動を追いにくい箇所から整理し、Detekt を CI の検証に加える。 [解析手順](getting-started.md#kotlin-の静的解析) · [BarrelRenderer](../src/main/kotlin/ooen/fundamentum/BarrelRenderer.kt#L24) · [ThaumcraftResearch](../src/main/kotlin/ooen/nexus/ThaumcraftResearch.kt#L237)
- **P3 警告抑制の理由をコールバックの近くに書く。** `@Suppress("UnusedParameter")` は複数の Forge ライフサイクル処理で使われている。`Nexus` には「Forge が引数型で処理を選ぶ」と説明があり、`Cribrum` や `Industria` の同じ抑制にもこの理由を添えられる。反射で呼ばれるインスタンスファクトリーの抑制には理由が記載されている。 [Cribrum](../src/main/kotlin/ooen/cribrum/Cribrum.kt#L155-L158) · [Industria](../src/main/kotlin/ooen/industria/Industria.kt#L56-L59) · [Nexus のコメント](../src/main/kotlin/ooen/nexus/Nexus.kt#L42-L50)
- **P3 検証用 Gradle オプションを整理する。** `-PooenProbe=jaopca` などは `probes/<名前>/probe.gradle` を読み込むが、対象コミットのツリーには `probes/` が存在しない。新規チェックアウトでは設定段階で失敗する。継続使用するなら必要なスクリプトを収録し、終了した実験なら分岐を削除する。 [Gradle 設定](../build.gradle.kts#L97-L125)

篩のドロップ表と金属ホワイトリストは既に同梱 JSON に分離されている。既存の回帰テストは JSON レシピ、NBT、RF 機械の搬出待ちなどをカバーしている。 [篩のドロップ表](../src/main/resources/ooen/cribrum/sieve_drops.json) · [金属ホワイトリスト](../src/main/resources/ooen/materia/metal_whitelist.json) · [回帰テストの範囲](getting-started.md#ci-とリリース)

## 検証範囲

同じコミットの GitHub Actions でビルド、回帰テスト、開発用クライアントのタイトル画面描画、リリース公開の成功を確認した。公開 JAR は GitHub Release の SHA-256 と一致し、基本クラス236件は Java 8 形式だった。ゲーム内の不具合は静的レビューによる指摘で、配布 JAR を使った専用サーバー起動は未検証。 [Build and test](https://github.com/erialsan/Opera-Omnia-Ex-Nihilo/actions/runs/47078500592) · [Release](https://github.com/erialsan/Opera-Omnia-Ex-Nihilo/actions/runs/47078501676) · [公開 JAR](https://github.com/erialsan/Opera-Omnia-Ex-Nihilo/releases/tag/0.2.0hotfix2)
