# Nyaitmatica for Minecraft 1.21.4

Minecraft Java Edition 1.21.4 用の非公式 Fabric クライアント Mod です。[Nyaitmatica 1.12.2 v0.20](https://github.com/cheattoolymt/nyaitmatica/tree/v0.20) の構成を引き継ぎ、Litematica 0.21.7 の設計図機能、MaLiLib 0.23.5、Printer を一つの JAR にまとめました。

**[ダウンロード](https://github.com/cheattoolymt/nyaitmaticafor1.21.4/releases) · [検証結果](TEST-RESULTS.md) · [移植元と実装の詳細](PORTING.md)**

## Prism Launcher への導入

| 項目 | 動作確認に使用したバージョン |
| --- | --- |
| Minecraft Java Edition | 1.21.4 |
| Java | 21 |
| Fabric Loader | 0.16.14 |
| [Fabric API](https://modrinth.com/mod/fabric-api/versions?g=1.21.4) | 0.119.4+1.21.4 |
| Nyaitmatica | `nyaitmatica-0.20.0+mc1.21.4.jar` |

1. Minecraft 1.21.4 の Fabric インスタンスを作成し、Java 21 を指定します。既存のインスタンスで試す場合は、先に複製してワールドをバックアップしてください。
2. 「編集」→「MOD」で通常版 Litematica を外します。MaLiLib 0.23.5 は内蔵されているため、単体の MaLiLib は不要です。
3. Fabric API と上記の Nyaitmatica JAR を追加して起動します。サーバー側への追加は不要です。

Mod ID は **`nyaitmatica`** です。通常版 Litematica との同時起動は Fabric Loader が拒否します。`litematica` を必須とする既存アドオンの依存条件は満たしません。この移植版向けに開発するアドオンは `nyaitmatica` を依存先に指定してください。

## Printer を使う

1. インスタンスの `schematics` に 1.21.4 用の `.litematic` を置き、ゲーム内で **M** を押して読み込みます。「設計図の配置」で有効な配置を一つ選びます。
2. **M + C** から設定を開き、「ホットキー」の「プリンターの切り替え」に空いているキーを割り当てます。初期状態では未割り当てで施工は停止しています。
3. サバイバルでは建材をインベントリに入れます。配置に近づき、割り当てたキーで開始・停止します。初期設定ではホットバーの **6〜9 番** を持ち替えに使います。クリエイティブではこの範囲のアイテムが置き換わることがあります。
4. 「プリンター」で設置間隔、再試行待ち、距離、使用スロットなどを設定します。「描画レイヤー」で施工範囲を絞れます。全体描画をオフにしても施工は続きます。配置の無効化や選択解除で停止します。
5. 同じファイルを開き直すと、ワールドとディメンションごとに保存された配置を再利用します。自動配置がオンのときに Shift を押しながら読み込むと、新しい無効状態の配置を作成できます。

砂、砂利、コンクリートパウダーは下の支えが確認できるまで保留します。向きや足場の条件を満たせないときは、立ち位置や視線を変えてください。

**初期設定ではブロック破壊と NBT 復元はオフです。** クリエイティブで破壊を有効にすると、選択した領域内で設計図の空気に当たる既設ブロックも壊します。「NBT復元動作」を有効にすると、権限がある場合は通常のコマンドブロックの命令文もコピーします。信頼できる設計図でのみ使用してください。マルチプレイではサーバーのルールに従ってください。

## ソースからビルド

JDK 21 と初回ダウンロード用のネットワーク接続が必要です。リポジトリ直下で実行します。

```sh
./gradlew clean build
```

Windows PowerShell では `.\gradlew.bat clean build` を実行します。プレイ用のファイルは **`build/libs/nyaitmatica-0.20.0+mc1.21.4.jar`** です。`-sources.jar` やテスト用の `-smoke.jar` は通常のインスタンスに入れないでください。

## English quick start

Unofficial Minecraft 1.21.4 Fabric fork with the original Nyaitmatica Printer port and bundled MaLiLib. Use Java 21, Fabric Loader 0.16.14, Fabric API 0.119.4+1.21.4 and the Nyaitmatica JAR. Remove standalone Litematica. Open **M**, load a schematic, select an enabled placement and assign **Toggle Printer** under **M + C → Hotkeys**. Press the assigned key near your build. Hotbar slots 6–9 are used by default. Only enable block destruction or NBT restoration for trusted schematics. See [test coverage and limitations](TEST-RESULTS.md).

## ライセンス

[GNU LGPL v3](LICENSE.txt) と [GNU GPL v3](COPYING.txt) の条文、[MIT 著作権表示](licenses/) を収録しています。原作者、固定コミット、改変箇所は [PORTING.md](PORTING.md) に記載しています。
