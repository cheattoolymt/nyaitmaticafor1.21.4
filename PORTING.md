# Nyaitmatica 0.20.0+mc1.21.4 の移植記録

Minecraft 1.21.4 Fabric 向けの非公式フォークです。1.12.2 版を構成していた設計図本体、ライブラリ、Printer の三つを同じリポジトリからビルドします。今回の移植、ビルドと検証、文書作成には OpenAI Codex を使用しました。各上流プロジェクトの開発方法について述べるものではありません。

## 収録したコードと出典

| 出典と固定リビジョン | 取り込み先と用途 | ライセンス |
| --- | --- | --- |
| [Litematica 1.21.4-0.21.7](https://github.com/sakura-ryoko/litematica/tree/1ce7d021d62988fe360c81ad037bce7f0a48b850) · masa、Sakura-Ryoko、各貢献者 | `src/main` の土台。設計図、配置、描画、材料リスト、検証、GUI | [LGPL v3](LICENSE.txt) |
| [MaLiLib 1.21.4-0.23.5](https://github.com/sakura-ryoko/malilib/tree/aa2aceafbb50572035c3635e7b6d0c54d9d6b7c1) · masa、Sakura-Ryoko、各貢献者 | `dependencies/malilib/src/main`。設定、キー入力、ウィジェット、イベント | [LGPL v3](dependencies/malilib/LICENSE.txt) |
| [Nyaitmatica v0.20](https://github.com/cheattoolymt/nyaitmatica/tree/eb57df375005d1e11e32a2e24bfb37daba80e091) · cheattoolymt | Printer、配置再利用、日英の追加文言と既存の猫のロゴ。移植元の[出典とライセンス](https://github.com/cheattoolymt/nyaitmatica/blob/eb57df375005d1e11e32a2e24bfb37daba80e091/PORTING.md)も参照 | LGPL v3、下記の MIT 表示を維持 |
| [Schematica dfab015](https://github.com/Lunatrius/Schematica/tree/dfab015f8436d61f7a362052659eb5bfee9f4271) · Jadran “Lunatrius” Kotnik | 移植元の Printer の由来 | [MIT](licenses/Schematica-MIT.txt) |
| [LunatriusCore 99b3846](https://github.com/Lunatrius/LunatriusCore/tree/99b3846181797bf69ff529ebef06f599b0de23da) · Jadran “Lunatrius” Kotnik | 走査処理の由来 | [MIT](licenses/LunatriusCore-MIT.txt) |

LGPL v3 が参照する GPL v3 全文は [COPYING.txt](COPYING.txt) にあります。JAR の `META-INF/licenses/` にはライセンス本文と MIT 表示を同梱します。Minecraft 本体、Fabric API、テストに使った外部 Mod は同梱していません。

## ビルドと依存関係

`settings.gradle` で MaLiLib をサブプロジェクトとして読み込み、`build.gradle` で両方を Java 21・Fabric Loom 1.9.2 でビルドします。Gradle Wrapper は 8.11.1 で配布 ZIP の SHA-256 を固定しました。依存バージョンは [gradle.properties](gradle.properties) を参照してください。

- Minecraft 1.21.4、[Yarn 1.21.4+build.8](https://maven.fabricmc.net/docs/yarn-1.21.4+build.8/)、Loader 0.16.14、[Fabric API 0.119.4+1.21.4](https://maven.fabricmc.net/docs/fabric-api-0.119.4+1.21.4/) を使用します。Mod Menu 13.0.1 と JSR-305 3.0.2 はコンパイル時の参照です。
- Loom の `include` で再マッピング済みの MaLiLib を `META-INF/jars/` に入れます。Fabric Loader は `malilib` として解決するので、同じ版を必要とする他の Mod からも利用できます。ライブラリを差し替えて再ビルドするには、サブプロジェクトのソースとバージョンを更新し、両側のメタデータと互換性を確認します。
- `src/main/resources/fabric.mod.json` と `Reference.java` で本体を `nyaitmatica` として登録します。設定は `config/nyaitmatica.json`、配置は `config/nyaitmatica/` に保存します。既存のクラス名、翻訳キー、アイコン、データタグには上流の名前空間を残しています。通常版とのクラス重複を避けるため `breaks.litematica` を指定しています。
- 外部 Mod がこの移植版を必須にする場合は、[テスト Mod の定義](src/smoke/resources/fabric.mod.json) と同様に `depends` に `nyaitmatica` を指定してください。通常版向けアドオンの互換性は個別に確認が必要です。

## 変更した処理

以下の Java ファイルは `src/main/java/fi/dy/masa/litematica/` からの相対パスです。

| 場所 | 実装と理由 |
| --- | --- |
| `Litematica.java`、`mixin/client/MixinMinecraftClient.java`、`event/WorldLoadListener.java`、`printer/PrinterController.java` | Forge の tick を Fabric の `END_CLIENT_TICK` と描画時の補間位置に移行。元の `ticks-- < 0` を維持。配置の変更時は再構築し、選択変更、無効化、ワールド移動時は停止。コンテナ操作中は持ち替えを保留 |
| `printer/PrinterConfig.java`、`config/`、`gui/GuiConfigs.java`、`event/KeyCallbacks.java`、`event/InputHandler.java`、日英の言語ファイル | 元の17項目、未割り当ての開始・停止キー、設定タブを 1.21.4 版 MaLiLib に接続。初期値は設置間隔 1、再試行待ち 10、距離 5、ホットバー 6〜9 番 |
| `printer/PrinterSchematic.java`、`schematic/placement/SchematicPlacementManager.java` | 選択中の有効なサブ領域のみを既存の `SchematicPlacingUtils.placeToWorldWithinChunk` で専用の設計図ワールドに展開。負の Y 座標、上限高度、レイヤーと実ワールドのロード範囲に対応。領域間の隙間と展開失敗箇所を破壊対象から除外 |
| `printer/schematica/SchematicPrinter.java`、`mixin/network/MixinClientPlayNetworkHandler.java` | X → Z → Y の走査、位置別の待ち回数、持ち替え、スニークの復元を移植。1.21.4 の通常の操作を通じて施工。砂などの支えはブロック更新と複数ブロック更新を受け取ってから利用 |
| `printer/schematica/PlacementRegistry.java`、`mixin/block/PrinterBlockItem.java`、`mixins.litematica.json` | 1.12.2 の数値メタデータや個別の設置表を 1.21.4 のブロック状態と [BlockItem](https://maven.fabricmc.net/docs/yarn-1.21.4+build.8/net/minecraft/item/BlockItem.html) の設置予測に置換。必要な面と向きを検査し、ダブルハーフは2回設置。電源や隣接状態の変化で破壊を繰り返さないように構造に関わるプロパティを比較 |
| `mixin/entity/MixinAbstractSignEditScreen.java`、`SchematicPrinter.java` | 看板は新しく設置してバニラの編集画面が開いた場合に文字列を初期入力。通常のコマンドブロックは権限のあるクリエイティブで、既存の NBT 復元設定が有効な場合だけ命令文を同期。意図しない命令のコピーを防ぐために初期状態では同期しない |
| `gui/GuiSchematicLoad.java`、`schematic/placement/SchematicPlacement*.java` | 自動配置時に同じファイルの配置を選択。削除後も保存した `previous_placements` から座標、回転、反転、ロックを復元。Shift で新規作成 |
| `src/smoke/` | 本体とは別の任意テスト用 Mod。実際の Fabric クライアントと統合サーバーを使用。通常用 JAR から除外 |

## 保守時の注意

1. バージョン更新時は MaLiLib と Litematica の対応するタグを確認し、上流の修正を適用します。クラスのパッケージ名は元のままです。
2. 設置処理に関わる Mixin、アクセス拡張、スロット番号、スニーク入力、ブロック更新パケットを新しい Yarn で照合します。
3. `clean build smokeJar` の後に [動作検証](TEST-RESULTS.md) を実施してください。特に落下ブロック、領域の隙間、回転・反転、サバイバルの消費数を確認します。
