# OOEN 更新履歴

0.2.0 以降の各リリースの変更履歴は [`.changelogs/`](../.changelogs/) および [GitHub Releases](https://github.com/erialsan/Opera-Omnia-Ex-Nihilo/releases) に収録しています。

## 2026-12-27

* **Reorganization**: OKF v0.3 バンドルルートを `docs/` に移し、`docs/index.md` にバンドルメタデータを設定。旧計画書・コードレビュー・Et Futurum 検討メモ・計測記録を [アーカイブ](archive/index.md) に移動し、現行ドキュメント（0.3.5 時点）と `log.md` の日付見出しを OKF v0.3 に準拠させた。

## 2026-12-01

* **Release (0.1.4)**: 配布版の FalsePatternLib を任意化し、開発環境に Inventory Bogo Sorter の GTNH 版を追加。[0.1.4 リリースノート](https://github.com/erialsan/Opera-Omnia-Ex-Nihilo/releases/tag/0.1.4)

## 2026-11-30

* **Release (0.1.3)**: 通常・圧縮篩の枠が隣の枠に接するようにし、木製・焼成るつぼも Creatio の寸法に調整。CI に回帰テスト、JAR の再現性チェック、Wayland の起動確認を追加。[0.1.3 リリースノート](https://github.com/erialsan/Opera-Omnia-Ex-Nihilo/releases/tag/0.1.3)
* **Release (0.1.2)**: Creatio 準拠の篩抽選、自動機械の搬出待ち、樽と Malleus の JSON レシピ、圧縮ブロックと素材 ID の登録、樽の保存形式を更新。[0.1.2 リリースノート](https://github.com/erialsan/Opera-Omnia-Ex-Nihilo/releases/tag/0.1.2)

## 2026-11-27

* **Update**: 糸のメッシュを火打ち石・鉄・金・ダイヤモンド・エメラルドに強化できるようにした。ネザライトインゴットが登録された環境では、さらにネザライトへ強化できる。[プレイガイド](playtest.md)
* **Update**: 堆肥バレルに底と側板のある凹みを描画し、投入した葉と完成した土を器の内側に表示するようにした。[プレイガイド](playtest.md)
* **Update**: 篩を脚付きの木枠として描画し、メッシュと土を枠の内側に表示するようにした。[プレイガイド](playtest.md)
* **Update**: 素手でスニークしながら篩を右クリックすると、メッシュと投入済みの土を取り外せるようにした。[プレイガイド](playtest.md)
* **Update**: Fundamentum と Cribrum のアイテムとブロックをまとめた OOEN クリエイティブタブを追加した。[プレイガイド](playtest.md)
* **Update**: シルクワームを葉に右クリックで使う方式に変更した。虫食いは 100% まで段階的に進み、完全に虫食いになった葉をクロークで壊すと糸を回収できる。[プレイガイド](playtest.md)
* **Update**: 虫食いの進行度と堆肥化の状態を Waila に表示できるようにした。堆肥バレルと篩をバニラの木材6種で作り分けられるようにした。[プレイガイド](playtest.md)
* **Creation**: 開発ガイド、プレイ手順、検証記録、クレジットを `docs/` に集約し、OKF バンドルとして整理した。[ドキュメントの目次](index.md)
* **Update**: 白い羊毛から糸のメッシュの格子を生成し、アイテムと篩の両方に適用した。木のクロークと蚕蛾の幼虫には Ex Nihilo: Creatio の PNG を採用した。[クレジット](credits.md)
* **Creation**: Fundamentum のクローク、幼虫、虫食いの葉、堆肥バレルと、Cribrum の篩、糸のメッシュを追加した。統合サーバーで木材と葉から小麦の種までの進行を確認した。[プレイガイド](playtest.md)
* **Creation**: Materia に JAOPCA の金属カタログとホワイトリストを追加した。鉄と銅で既存の加工形態の照合と、許可外の合金の除外を確認した。[金属カタログ](materia.md) · [依存検証](https://github.com/erialsan/Opera-Omnia-Ex-Nihilo/blob/0.1.1/docs/dependency-tests.md)

## 2026-11-26

* **Update**: Materia を Kotlin に移行した。Forgelin と JvmDowngrader を設定し、Java 8 向けバイトコードを含む JAR をビルドした。[開発環境と起動](getting-started.md)
* **Experiment**: 開発クライアントで鉄の基準値を採取し、JAOPCA で既存の鉱石砂利を再利用する試験を実施した。[依存検証](https://github.com/erialsan/Opera-Omnia-Ex-Nihilo/blob/0.1.1/docs/dependency-tests.md)

## 2026-11-25

* **Initialization**: リポジトリを作成し、モジュール構成、素材設計、実装順を開発計画書にまとめた。[開発計画書 v0.2](archive/development-plan.md)
