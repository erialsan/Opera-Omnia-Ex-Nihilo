# OOEN 更新履歴

0.2.0 以降の各リリースの変更履歴は [`.changelogs/`](../.changelogs/) および [GitHub Releases](https://github.com/erialsan/Opera-Omnia-Ex-Nihilo/releases) に収録しています。以下は 0.1.x までの初期開発ログです。

## 0.1.4

- 配布版の FalsePatternLib を任意化し、開発環境に Inventory Bogo Sorter の GTNH
  版を追加。 [0.1.4 リリースノート](https://github.com/erialsan/Opera-Omnia-Ex-Nihilo/releases/tag/0.1.4)

## 0.1.3（2026-11-30）

- 通常・圧縮篩の枠が隣の枠に接するようにし、木製・焼成るつぼも Creatio の寸法に調整。CI に回帰テスト、JAR の再現性チェック、Wayland
  の起動確認を追加。 [0.1.3 リリースノート](https://github.com/erialsan/Opera-Omnia-Ex-Nihilo/releases/tag/0.1.3)

## 0.1.2（2026-11-30）

- Creatio 準拠の篩抽選、自動機械の搬出待ち、樽と Malleus の JSON レシピ、圧縮ブロックと素材 ID
  の登録、樽の保存形式を更新。 [0.1.2 リリースノート](https://github.com/erialsan/Opera-Omnia-Ex-Nihilo/releases/tag/0.1.2)

## 2026-11-27

- 糸のメッシュを火打ち石・鉄・金・ダイヤモンド・エメラルドに強化できるようにした。ネザライトインゴットが登録された環境では、さらにネザライトへ強化できる。[テストプレイ](playtest.md)
- 堆肥バレルに底と側板のある凹みを描画し、投入した葉と完成した土を器の内側に表示するようにした。[テストプレイ](playtest.md)
- 篩を脚付きの木枠として描画し、メッシュと土を枠の内側に表示するようにした。[テストプレイ](playtest.md)
- 素手でスニークしながら篩を右クリックすると、メッシュと投入済みの土を取り外せるようにした。[テストプレイ](playtest.md)
- Fundamentum と Cribrum のアイテムとブロックをまとめた OOEN クリエイティブタブを追加した。[テストプレイ](playtest.md)
- シルクワームを葉に右クリックで使う方式に変更した。虫食いは 100%
  まで段階的に進み、完全に虫食いになった葉をクロークで壊すと糸を回収できる。[テストプレイ](playtest.md)
- 虫食いの進行度と堆肥化の状態を Waila
  に表示できるようにした。堆肥バレルと篩をバニラの木材6種で作り分けられるようにした。[テストプレイ](playtest.md)
- README を OKF のプロジェクト概要に整理し、開発ガイド、プレイ手順、検証記録、クレジットを `docs/`
  に集約した。[ドキュメントの目次](index.md)
- 白い羊毛から糸のメッシュの格子を生成し、アイテムと篩の両方に適用した。木のクロークと蚕蛾の幼虫には Ex Nihilo: Creatio の
  PNG を採用した。[クレジット](credits.md)
- Fundamentum のクローク、幼虫、虫食いの葉、堆肥バレルと、Cribrum
  の篩、糸のメッシュを追加した。統合サーバーで木材と葉から小麦の種までの進行を確認した。[テストプレイ](playtest.md)
- Materia に JAOPCA
  の金属カタログとホワイトリストを追加した。鉄と銅で既存の加工形態の照合と、許可外の合金の除外を確認した。[金属カタログ](materia.md) · [依存検証](https://github.com/erialsan/Opera-Omnia-Ex-Nihilo/blob/0.1.1/docs/dependency-tests.md)

## 2026-11-26

- Materia を Kotlin に移行した。Forgelin と JvmDowngrader を設定し、Java 8 向けバイトコードを含む JAR
  をビルドした。[開発環境と起動](getting-started.md)
- 開発クライアントで鉄の基準値を採取し、JAOPCA
  で既存の鉱石砂利を再利用する試験を実施した。[依存検証](https://github.com/erialsan/Opera-Omnia-Ex-Nihilo/blob/0.1.1/docs/dependency-tests.md)

## 2026-11-25

- リポジトリを作成し、モジュール構成、素材設計、実装順を開発計画書にまとめた。[開発計画書 v0.2](development-plan.md)
