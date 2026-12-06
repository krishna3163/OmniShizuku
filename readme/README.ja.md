<div align="center">

<img src="../manager/src/main/res/mipmap-xxxhdpi/ic_launcher.webp" width="128" height="128" alt="OmniShizuku Logo">

#オムニ雫

**強化されたモジュール、最新の UI、拡張されたシステム制御機能を備えた、強力で機能豊富な Shizuku のフォーク。**

[![GitHub](https://img.shields.io/badge/GitHub-krishna3163%2FOmniShizuku-blue?logo=github&style=for-the-badge)](https://github.com/krishna3163/OmniShizuku)
[![License: GPL v3](https://img.shields.io/badge/License-GPLv3-blue.svg?style=for-the-badge)](../LICENSE)
[![Android](https://img.shields.io/badge/Android-5.0%2B-green?logo=android&style=for-the-badge)](https://developer.android.com)
[![API](https://img.shields.io/badge/API%20Level-21%2B-brightgreen?style=for-the-badge)](https://developer.android.com/guide/topics/manifest/uses-sdk-element)
[![Shizuku](https://img.shields.io/badge/Powered%20by-Shizuku%20API-orange?style=for-the-badge)](https://github.com/RikkaApps/Shizuku)

🌐 **Documentation available in:** [English](../README.md) • [हिन्दी](./README.hi.md) • [Español](./README.es.md) • [Français](./README.fr.md) • [中文（简体）](./README.zh.md) • [中文（繁體）](./README.zh_tw.md) • [Русский](./README.ru.md) • [العربية](./README.ar.md) • [日本語](./README.ja.md) • [Português](./README.pt.md) • [Қазақша](./README.kk.md) • [Qazaqşa](./README.kk-Latn.md)

</div>

---

## 📖 目次

- [概要](#-概要)
- [スクリーンショット](#-スクリーンショット)
- [OmniShizukuを使用する理由](#-why-use-omnishizuku)
- [主な機能](#-主な機能)
  - [ラボ - 高度なシステム ツール (40 ツール)](#labs---高度なシステム ツール)
  - [モジュール システム](#modules-system)
  - [通話録音 (Call Recorder 統合)](#call-recording-Call Recorder-integration)
  - [AI と開発者の機能](#ai--developer-features)
  - [UI/UX の強化](#uiux-enhancements)
- [機能比較](#-feature-comparison-with-other-shizuku-forks)
- [システム要件](#-system-requirements)
- [インストール](#-インストール)
- [はじめに](#-getting-started)
- [ソースから構築](#-building-from-source)
- [アーキテクチャとセキュリティ](#-アーキテクチャ--セキュリティ)
- [権限の説明](#-permissions-explained)
- [貢献中](#-貢献中)
- [クレジットと謝辞](#-クレジット--謝辞)
- [ライセンス](#-ライセンス)
- [サポート](#-サポート)

---

## 🔍 概要

**オムニ雫** は、オリジナルの [Shizuku](https://github.com/RikkaApps/Shizuku) プロジェクトの大幅に強化されたオープンソース フォークです。これは、Shizuku の強力なシステムレベル API アクセスを、実用的なユーティリティ、システム調整、プライバシー制御、および直感的な最新インターフェイスの膨大なコレクションと組み合わせることで拡張します。

🌐 **Documentation available in:** [English](../README.md) • [हिन्दी](./README.hi.md) • [Español](./README.es.md) • [Français](./README.fr.md) • [中文（简体）](./README.zh.md) • [中文（繁體）](./README.zh_tw.md) • [Русский](./README.ru.md) • [العربية](./README.ar.md) • [日本語](./README.ja.md) • [Português](./README.pt.md) • [Қазақша](./README.kk.md) • [Qazaqşa](./README.kk-Latn.md)
**マテリアル デザイン 3 表現力** で構築された OmniShizuku により、ユーザーは、Shizuku の ADB/ルート ブリッジング機能を利用して、ほとんどの場合完全な root アクセスを必要とせずに Android デバイスを完全に制御できるようになります。ディスプレイのカスタマイズやバッテリーの最適化から、アプリ管理、デブローティング、通話録音、高度な自動化まで、OmniShizuku はオールインワンのシステム ユーティリティ スイートです。

---

## 📸 スクリーンショット

| **ホームとステータス** | **アプリの権限** | **ADB モジュール** | **ラボカタログ** | **コンピューティング (ターミナルと AI)** | **設定** |
|:---:|:---:|:---:|:---:|:---:|:---:|
| <img src="../screenshots/home.png" width="165" alt="Home Screen" /> | <img src="../screenshots/manage_apps.png" width="165" alt="Manage Authorized Apps" /> | <img src="../screenshots/modules.png" width="165" alt="ADB Modules" /> | <img src="../screenshots/labs.png" width="165" alt="Labs Catalog" /> | <img src="../screenshots/comput.png" width="165" alt="Comput Console" /> | <img src="../screenshots/settings.png" width="165" alt="Settings Screen" /> |
| リアルタイムのサービスステータスとワイヤレスADBペアリング | ホワイトリスト モード、詳細な権限、セッションのみのアクセス | Magisk/KernelSU スタイルの ZIP モジュール インストーラーおよびマネージャー | 39 以上の強力なシステム コントロールと微調整 | Gemini/AI 生成を備えた特権シェル端末 | デバイス所有者、バックアップ、自動化、セキュリティ構成 |

---

### 🔬 注目のラボとシステム機能

| **システム制御と電動工具** | **ネイティブ ShizuWall ファイアウォール** |
|:---:|:---:|
| <img src="../screenshots/labs_tools.png" width="260" alt="Labs System Tools" /> | <img src="../screenshots/shizuwall.png" width="260" alt="ShizuWall Firewall" /> |
| Doze、混合オーディオ、プライベート DNS、画面セキュリティ、Root & Privilege Check を強制する | トラッカー スキャナーとアプリ ルールを備えたゼロ VPN ネイティブ ファイアウォール |

---

## 💡 OmniShizukuを使用する理由

- **オールインワン ソリューション** - 複数の root/ADB アプリは必要ありません。デブレーションから表示の調整まですべてを 1 か所で行えます。
- **ルートは必要ありません** - ワイヤレス ADB (Android 11 以降) または ADB 経由でShizuku と連携し、より幅広いユーザーがアクセスできるようになります。
- **モダンで直感的な UI** - クリーン マテリアル 3 スムーズなアニメーション、ダイナミックなテーマ、携帯電話、タブレット、テレビ、Wear OS 向けに最適化されたレイアウトを備えた表現力豊かなインターフェイス。
- **積極的に強化** - 新機能、バグ修正、オリジナルのShizukuを超える改善を含む定期的なアップデート。
- **プライバシー重視** - アプリの権限、アプリ、非表示機能、システムレベルの制限をきめ細かく制御します。
- **安全かつ可逆的** - ほとんどの変更は元に戻すことができ、デブローティングおよびモジュール管理のためのバックアップ/復元機能を備えています。
- **拡張モジュール システム** - カタログ、検出、インストールのサポートが組み込まれたコミュニティ主導のモジュール。
- **エンタープライズ グレードの安定性** - 防御的なコーディング手法、クラッシュ処理、タイムアウト保護機能、および OEM 互換性修正。

---

## ✨ 主な特長

### ラボ - 高度なシステム ツール

Labs カタログには、アプリ管理、システム コントロール、ユーティリティにわたって明確に分類された 40 のシステム レベル ツールが含まれています。

#### 📱 アプリ管理 (8 つのツール)
| 特徴 | 説明 |
| --- | --- |
| **アプリ運用** | 非表示のアプリ権限、ランタイム操作ゲート、バックグラウンド権限をきめ細かく制御します。 |
| **ファイアウォール** | VPN スロットを消費せずに、アプリケーションごとに Wi-Fi とモバイル データをブロックするネットワーク レベルのアプリ ファイアウォール。 |
| **自動起動** | デバイスの起動時にアプリケーションが自動的に起動したりサービスを開始したりすることを制限します。 |
| **非表示モード** | 開発者向けオプション、USB/ワイヤレス デバッグ、アクセシビリティ サービス、プライベート DNS、および VPN 状態を検出から非表示にします。 |
| **ダークモードを強制する** | ネイティブのダーク テーマがサポートされていない場合でも、サードパーティ アプリケーション全体でシステム全体で強制的なダーク テーマ。 |
| **ユニバーサル デブローター (UAD)** | 安全性の評価、説明、1 タップの復元を備えた、コミュニティの安全性ランクのパッケージ デブローターです。 |
| **アプリフリーザー** | バックグラウンドアプリケーションを即座にフリーズおよび一時停止して、RAMを再利用し、バッテリーの消耗を防ぎます。 |
| **Axeron ゲーミング オプティマイザー** | システムレベルのパフォーマンス調整、ゲームブースト、アニメーション調整、プロセスの最適化。 |

#### ⚙️ システムコントロール (18 ツール)
| 特徴 | 説明 |
| --- | --- |
| **パワーメニュー** | システム、リカバリ、ブートローダー/ファーストブート、セーフ モードへの特権再起動、または即時電源オフ。 |
| **表示調整機能** | ディスプレイ解像度をオーバーライドし、画面密度 (DPI) を変更し、カスタム リフレッシュ レートを強制します。 |
| **Wi-Fi パスワード** | 特権シェルを介して、保存された Wi-Fi ネットワーク認証情報を直接表示、コピー、エクスポートします。 |
| **SystemUI チューナー** | ステータス バー アイコンの表示、バッテリー アイコンのスタイル、時計の秒数、没入型ナビゲーションをカスタマイズします。 |
| **居眠り（深い睡眠）を強制する** | 画面がオフになるたびに、即座に積極的な Doze ディープ スリープ モードを強制します。 |
| **プライベート DNS コントローラー** | 自動復帰タイマーを使用して、暗号化された DNS プロバイダー (Cloudflare、AdGuard、Quad9、Google、NextDNS、Custom) を切り替えます。 |
| **オーディオ ストリーム マスター** | メディア、着信音、アラーム、通話、音声、システム オーディオ ストリーム用の独立したきめ細かい音量スライダー。 |
| **キャリアテザリング** | Wi-Fi ホットスポットと USB テザリングに関するキャリアの資格チェックと制限をバイパスします。 |
| **混合オーディオ** | 複数アプリの同時オーディオ再生バイパス (別のアプリがオーディオを再生するときにバックグラウンド アプリが一時停止しないようにします)。 |
| **サウンドマスター** | アプリごとのオーディオ フォーカスとボリューム ルーティング ミキサー。 |
| **ユニバーサル ピクチャ イン ピクチャ** | 仮想ディスプレイ投影を使用して、サポートされていないアプリを強制的にピクチャ イン ピクチャ (PiP) モードにします。 |
| **画面のセキュリティと DRM** | 「FLAG_SECURE」制限をバイパスして、セキュリティ/バンキング アプリでのスクリーンショットと画面録画を許可します。 |
| **自動 DND (Zen モード)** | フォアグラウンド アプリのフォーカス、カスタム スケジュール、トリガーに基づく自動化されたサイレント ルール。 |
| **Root & Privilege Check** | Built-in environment inspector for Shizuku UID and `su` binaries. |
| **クイック設定タイル** | 18 個のカスタム クイック設定タイルのインタラクティブ マネージャーとセットアップ スイート。 |
| **ShizuWall ファイアウォール** | 統合されたトラッカーとテレメトリー スキャナーおよびソケット モニターを備えた高度なファイアウォール インターフェイス。 |
| **カフェイン含有** | タイルと読み取りまたはナビゲーションのための永続的な通知により、デバイスの画面を起動したままにします。 |
| **テーマパッチャー** | システムレベルのアクセントカラー、フォントスタイル、UIテーマの変更。 |

#### 🛠️ ユーティリティ (14 ツール)
| 特徴 | 説明 |
| --- | --- |
| **シェル** | リアルタイムのストリーミング出力を備えた対話型の特権コマンドライン ターミナル。 |
| **ログビューア** | タグ、パッケージ、レベル フィルタリング、およびエクスポート機能を備えたリアルタイム システム Logcat ビューア。 |
| **デバイス情報** | 包括的なハードウェア、カーネル、バッテリーの状態、温度センサー、SoC ダッシュボード。 |
| **アクティビティランチャー** | エクスポートされた、エクスポートされていない、または非表示になっている Android アクティビティとインテントを検査して起動します。 |
| **ファイル** | 保護された `/data` およびアプリ ディレクトリへの読み取り/書き込みアクセス権を持つ特権ファイル システム ブラウザー。 |
| **アプリ インストーラー プロ** | APK、APKS 分割バンドル、および XAPK 形式をサポートする特権パッケージ インストーラー。 |
| **ターミナル アプリ** | 外部端末エミュレータ用のクイックスイッチャーおよびランチャー。 |
| **ローカルシェル** | スタンドアロンのローカル シェル インターフェイス。 |
| **意図** | カスタムの明示的または暗黙的なシステム インテント、ブロードキャスト レシーバー、およびサービスを起動します。 |
| **ステルスモード** | ターゲット アプリがShizuku、root、またはデバッグ状態を検出できないようにする検出対策。 |
| **権限マネージャー** | インストールされているすべてのパッケージにわたる昇格されたアクセス許可の概要と取り消し/付与。 |
| **しずくストア** | Shizuku 用に構築されたオープンソース アプリを見つけてダウンロードするための組み込みカタログ。 |
| **通話録音（Call Recorder）** | 特権シェルオーディオキャプチャによるネイティブ双方向通話録音。 |
| **WallYou 壁紙** | アプリ内壁紙ブラウザ、フェッチャー、壁紙スイッチャー。 |

### モジュールシステム

OmniShizuku は、Magisk/KernelSU モジュールからインスピレーションを得た強力で拡張可能なモジュール システムを備えていますが、Shizuku ベースの MOD 用に設計されています。

- **モジュール カタログ** - 検索、フィルタリング、並べ替えを使用して、厳選された GitHub ベースのカタログからコミュニティ モジュールを参照します。
- **モジュールの検出** - 「shevery-modules」または公式ソースでタグ付けされた GitHub リポジトリからモジュールを自動的に検出します。
- **ワンタップ インストール** - 進行状況を追跡しながら、アプリからモジュールを直接ダウンロード、検証、インストールします。
- **モジュール マネージャー** - インストールされているモジュールを簡単に有効化、無効化、更新、削除します。
- **WebUI サポート** - 多くのモジュールには、アプリ内からアクセスできる Web ベースの構成インターフェイスが含まれています。
- **モジュール スクリプト** - 適切なログ記録とエラー処理を使用して、インストール、アンインストール、サービス、およびブート スクリプトを実行します。
- **更新チェッカー** - GitHub リリースからインストールされたモジュールの自動更新検出。
- **安全なインストール** - インストール前のモジュール構造、プロパティ、およびスクリプトの検証。
- **クロスプラットフォーム UI** - 携帯電話、タブレット、テレビ、Wear OS 用に最適化されたモジュール画面。

### 通話録音 (Call Recorder 統合)

Shizuku の特権アクセスによる通話録音の組み込みサポート:

- **シェルベースの録音エンジン** - 信頼性の高いオーディオ キャプチャのために特権シェル サービスを使用します。
- **フォアグラウンド サービス** - 適切な通知を備えた永続的な記録サービス。
- **InCallService 統合** - 自動通話検出と録音管理。
- **録画管理** - 直感的な UI で録画を表示、再生、名前変更、削除します。
- **設定可能なオプション** - 録音フォーマット、コーデック、ソース、保存場所をカスタマイズします。
- **AIDL インターフェイス** - 録画制御のためのアプリ コンポーネント間の安全な IPC。
- **権限の処理** - 通話録音要件に対する適切な実行時の権限管理。
- **バックグラウンド操作** - アプリをバックグラウンドで使用しても確実に録画します。

### AI と開発者の機能

- **AI マネージャー** - 複数のプロバイダーをサポートする統合 AI 機能 (設定で構成可能)。
- **開発者向けオプション** - 高度な開発者ツール、デバッグ ユーティリティ、実験的な機能。
- **バグ レポート システム** - ログ、デバイス情報、クラッシュ レポートを含む組み込みのバグ レポート。
- **ラボの再適用** - 更新または再起動後に永続的なラボの変更を再適用します。
- **デバイス情報ダッシュボード** - 詳細なハードウェア、ソフトウェア、およびシステム プロパティを含む包括的なデバイス情報。
- **ログ ビューア** - フィルタリングおよび検索機能を備えたリアルタイムの logcat ビューア。

### UI/UXの強化

- **マテリアル 3 表現力豊かなデザイン** - ダイナミックなカラー テーマ (マテリアル ユー) をサポートする最新のマテリアル デザイン。
- **マルチ フォーム ファクターのサポート** - 携帯電話、タブレット、折りたたみ式デバイス、Android TV、Wear OS 用に最適化されています。
- **ダーク モードと AMOLED ブラック** - AMOLED ディスプレイ用のピュア ブラック オプションを備えた完全なダーク テーマのサポート。
- **スムーズなアニメーション** - 洗練されたトランジション、遅延モーション ブラーの最適化、および滑らかなインタラクション。
- **アダプティブ レイアウト** - 画面のサイズと向きに適応するレスポンシブ UI。
- **ローカリゼーション** - 広範な多言語サポート (英語、ヒンディー語、スペイン語、フランス語、中国語、ロシア語、日本語、アラビア語、カザフ語など)。
- **アクセシビリティ** - アクセシビリティ サービスのサポートを備えたワイヤレス ADB 自動 PIN (オプトインのみ)。
- **パフォーマンスの最適化** - 遅延読み込み、制限付きデータのフェッチ、タイムアウト保護機能、効率的なメモリ使用。
- **クラッシュ耐性** - 防御的なバインダー アクセス、キャッチされない例外処理、OEM 固有の問題に対する適切な機能低下。

---

## 📊 他のShizukuフォークとの機能比較

| 特徴 | **オムニ雫** | **雫（オリジナル）** | **次の雫** | **しずく** | **シェベリー** | **しずくプラス** | **ステラ** |
| --- | :------------: | :--------------------: | :------------: | :--------: | :--------: | :------------: | :--------: |
| **基本機能** | ✅ | ✅ | ✅ | ✅ | ✅ | ✅ | ✅ |
| **ワイヤレス ADB / TCP モード** | ✅ | ✅ | ✅ | ✅ | ✅ | ✅ | ✅ |
| **ルートサポート** | ✅ | ✅ | ✅ | ✅ | ✅ | ✅ | ✅ |
| **ディズクサポート** | ✅ | ❌ | ❌ | ❌ | ✅ | ✅ | ❌ |
| **自動起動** | ✅ | ✅ | ✅ | ✅ | ✅ | ✅ | ✅ |
| **モジュールシステム** | ✅ | ❌ | ❌ | ✅ | ✅ | ❌ | ❌ |
| **ラボの高度なツール (40 ツール)** | ✅ | ❌ | 部分的 | 部分的 | 部分的 | ❌ | 部分的 |
| **アプリ デブローター (UAD)** | ✅ | ❌ | ❌ | ❌ | ❌ | ❌ | ❌ |
| **アプリフリーザー** | ✅ | ❌ | ❌ | ❌ | ❌ | ❌ | ❌ |
| **ファイアウォール (ゼロ VPN)** | ✅ | ❌ | ❌ | ❌ | ❌ | ❌ | ❌ |
| **クイック設定タイル スイート (18 タイル)** | ✅ | ❌ | ❌ | ❌ | ❌ | ❌ | ❌ |
| **ShizuWall ネイティブ ファイアウォール** | ✅ | ❌ | ❌ | ❌ | ❌ | ❌ | ❌ |
| **トラッカーおよびテレメトリ スキャナ** | ✅ | ❌ | ❌ | ❌ | ❌ | ❌ | ❌ |
| **カフェインを含む画面のステイアウェイク** | ✅ | ❌ | ❌ | ❌ | ❌ | ❌ | ❌ |
| **プライベート DNS の自動復帰とサイクル** | ✅ | ❌ | ❌ | ❌ | ❌ | ❌ | ❌ |
| **Root & Privilege Check** | Built-in environment inspector for Shizuku UID and `su` binaries. |
| **WallYou ダイナミック壁紙** | ✅ | ❌ | ❌ | ❌ | ❌ | ❌ | ❌ |
| **ユニバーサル ピクチャ イン ピクチャ** | ✅ | ❌ | ❌ | ❌ | ❌ | ❌ | ❌ |
| **表示調整機能** | ✅ | ❌ | ❌ | ❌ | ❌ | ❌ | ❌ |
| **通話録音** | ✅ | ❌ | ❌ | ❌ | ❌ | ❌ | ❌ |
| **テーマパッチャー** | ✅ | ❌ | ❌ | ❌ | ❌ | ❌ | ❌ |
| **内蔵端子** | ✅ | ❌ | ✅ | ❌ | ✅ | ❌ | ✅ |
| **AI の統合** | ✅ | ❌ | ❌ | ❌ | ✅ | ❌ | ❌ |
| **マテリアル 3 表現力豊か** | ✅ | ❌ | 資料3 | 資料3 | 資料3 | ❌ | ❌ |
| **TV/Wear OS のサポート** | ✅ | 部分的 | 部分的 | 部分的 | ❌ | ❌ | ❌ |
| **オンボーディングの流れ** | ✅ | ❌ | ❌ | ✅ | ❌ | ❌ | ❌ |
| **ステルス機能** | ✅ | ❌ | ❌ | ❌ | ❌ | ❌ | ❌ |
| **ワイヤレス ADB 自動 PIN** | ✅ | ❌ | ❌ | ❌ | ❌ | ❌ | ❌ |
| **ライセンス** | アパッチ-2.0 | アパッチ-2.0 | アパッチ-2.0 | アパッチ-2.0 | アパッチ-2.0 | アパッチ-2.0 | MPL-2.0 |

*比較は、執筆時点で公開されている機能に基づいています。機能は時間の経過とともに変更される可能性があります。*

---

## 📱 システム要件

| コンポーネント | 要件 |
| --- | --- |
| **Android バージョン** | Android 5.0 (Lollipop) API 21 以降 |
| **アーキテクチャ** | arm64-v8a、armeabi-v7a、x86、x86_64 |
| **しずく** | Shizuku サービスが実行されている必要があります (ワイヤレス デバッグ、USB 経由の ADB、またはルート経由) |
| **権限** | ほとんどの機能にはShizukuの権限付与が必要です |
| **ストレージ** | インストールに約 50 ～ 80 MB (機能によって異なります) |
| **オプション** | Wireless ADB Auto-PIN 機能のアクセシビリティ サービス |

---

## 📥 インストール

### GitHub リリースから (推奨)

1. [リリースページ](https://github.com/krishna3163/OmniShizuku/releases)にアクセスします。
2. 最新の「manager-debug.apk」または「manager-release.apk」をダウンロードします。
3. Android デバイスに APK をインストールする
4. セットアッププロセスに従ってください

### ADB経由

```bash
adb install -r OmniShizuku.apk
```

### 重要な注意事項

- オリジナルのShizukuがインストールされている場合は、通常、OmniShizukuを一緒にインストールするか、置き換えることができます。ユースケースの互換性を確認してください。
- 一部の機能には、特定の Android バージョンまたはデバイスの機能が必要です。
- 通話録音機能については、Android のバージョンに応じて追加の権限が必要になる場合があります。

---

## 🚀 はじめに

1. **OmniShizuku をインストールします** - APK をダウンロードしてインストールします
2. **Shizuku のセットアップ** - ワイヤレス デバッグ (Android 11 以降) または ADB/Root 経由で Shizuku サービスを開始します。
3. **権限の付与** - OmniShizuku を開き、プロンプトが表示されたらShizuku の権限を付与します。
4. **探索** - [ホーム]、[アプリ]、[モジュール]、[ラボ]、および [設定] タブを移動します。
5. **カスタマイズ** - Essentials Hub または Labs にアクセスして、必要な機能を有効にします
6. **安全を確保** - システムレベルの変更を適用する前に機能の説明をお読みください

**ワイヤレス デバッグの場合 (Android 11 以降):**
- 「設定 > 開発者向けオプション > ワイヤレス デバッグ」に移動し、OmniShizuku または Shizuku とペアリングします。

**ADB の場合 (PC 経由):**
```bash
adb shell sh /storage/emulated/0/Android/data/moe.shizuku.privileged.api/start.sh
```
*(または、セットアップに適した開始コマンドを使用してください)*

---

## 🔨 ソースから構築する

### 前提条件

- [Android Studio](https://developer.android.com/studio) (最新の安定版) または [Android SDK](https://developer.android.com/studio#command-tools)
- [JDK 17](https://adoptium.net/) 以降
- 【Git】(https://git-scm.com/)
- Gradle (ラッパーを含む)

### クローンとビルド

```bash
# Clone the repository
git clone https://github.com/krishna3163/OmniShizuku.git
cd OmniShizuku

# Build debug APK
./gradlew :manager:assembleDebug

# Build release APK (requires signing configuration)
./gradlew :manager:assembleRelease

# Install to connected device
./gradlew :manager:installDebug
```

デバッグ APK は次の場所にあります: `manager/build/outputs/apk/debug/manager-debug.apk`

### ビルド要件

- `compileSdk`: 36
- `minSdk`: 21
- `ターゲットSDK`: 36
- Jetpack Compose を使用した Kotlin
- リリース ビルド用の R8/ProGuard

---

## 🔐 アーキテクチャとセキュリティ

### セキュリティ対策

- **防御的なプログラミング** - Null セーフ バインダー アクセス、重要な操作の周りの try-catch ブロック、および適切なフォールバック
- **権限の範囲** - 必要に応じて実行時の権限要求による権限の使用を最小限に抑えます。
- **セキュア IPC** - 適切なサービス バインディングを使用したプロセス間通信のための AIDL インターフェイス
- **テレメトリなし** - 分析、追跡、データ収集はありません
- **オープンソース** - 完全に透過的で監査可能なコードベース
- **元に戻せる変更** - ほとんどの変更はアプリから元に戻すことができます
- **検証** - モジュールの検証、パッケージの検証、および安全なインストール方法
- **OEM 互換性** - 積極的なバッテリー最適化を備えた Realme、OPPO、Xiaomi、OnePlus、およびその他の OEM に対する特別な処理

### アーキテクチャのハイライト

- **MVVM パターン** - ViewModel と UI 状態に関する懸念の明確な分離
- **Jetpack Compose** - 最新の宣言型 UI フレームワーク
- **Kotlin コルーチン** - 適切なライフサイクル処理による非同期操作
- **部屋/環境設定** - ローカル データの永続化
- **ヒルト/ダガー** - 依存関係の注入 (該当する場合)
- **モジュラー設計** - 優れた構成と保守性を実現する機能モジュール

---

## 🔑 権限の説明

| 許可 | 目的 | 必須 |
| --- | --- | --- |
| `QUERY_ALL_PACKAGES` | インストールされているアプリの一覧表示と管理 | アプリ運用、デブローター、フリーザー、モジュール |
| `READ_EXTERNAL_STORAGE` / `MANAGE_EXTERNAL_STORAGE` | ファイルアクセス | ファイルエクスプローラー、APKのインストール |
| `POST_NOTIFICATIONS` | 通知を表示する | サービス、カフェイン、録音 |
| `FOREGROUND_SERVICE` | バックグラウンドサービスを実行する | 通話録音、ShizuWall、カフェイン |
| `READ_PHONE_STATE`、`RECORD_AUDIO` | 通話の検出と録音 | Call Recorder |
| `BIND_ACCESSIBILITY_SERVICE` | ワイヤレス ADB PIN の自動入力 | ワイヤレス ADB 自動 PIN (オプトイン) |
| `PACKAGE_USAGE_STATS` | 使用状況データへのアクセス | いくつかの最適化機能 |
| `REQUEST_INSTALL_PACKAGES` | APKをインストールする | パッケージインストーラープロ |
| `SYSTEM_ALERT_WINDOW` | オーバーレイ表示 | ユニバーサル PiP、スクリーン オーバーレイ |

*ほとんどの権限は、特定の機能に必要な場合にのみ要求されます。*

---

## 🤝 貢献する

貢献は大歓迎です!それがバグレポート、機能リクエスト、ドキュメントの改善、コードの貢献などです。

### 貢献方法

1. リポジトリを **フォーク**
2. **機能ブランチを作成** (`git checkout -b feature/Amazing特徴`)
3. **変更をコミット**します (`git commit -m 'Add some Amazing特徴'`)
4. **ブランチにプッシュ** (`git Push Origin feature/Amazing特徴`)
5. **プルリクエストを開く**

### ガイドライン

- 既存のコードスタイルと規約に従う
- 明確なコミットメッセージを書く
- 変更を徹底的にテストする
- 必要に応じてドキュメントを更新する
- 主要な機能については、まず問題を開いて議論してください

See [CONTRIBUTING.md](../CONTRIBUTING.md) for more details.

---

## 🙏 クレジットと謝辞

### コアプロジェクト

- **[RikkaApps/Shizuku](https://github.com/RikkaApps/Shizuku)** - これらすべてを可能にしたオリジナルのプロジェクト。 Rikka とすべての貢献者に多大な感謝を申し上げます。
- **[Dhizuku](https://github.com/iamr0s/Dhizuku)** - Dhizuku API 統合サポート用。

### コミュニティとインスピレーション

- **[Universal Android Debloater (UAD)](https://github.com/0x192/universal-android-debloater)** - 安全性ランキングとデブローティング手法
- **[LSPosed](https://github.com/LSPosed/LSPosed)** - モジュール システムのコンセプトのインスピレーション
- **[Magisk](https://github.com/topjohnwu/Magisk)** - モジュール システム アーキテクチャのインスピレーション
- **[KernelSU](https://github.com/tiann/KernelSU)** - 最新のルート ソリューションのインスピレーション

### モジュール開発者と統合

- **[legendsayantan/ShizuTools](https://github.com/legendsayantan/ShizuTools)** & **[you-apps/WallYou](https://github.com/you-apps/WallYou)** & **[unvoiddd/Dolphy-App](https://github.com/unvoiddd/Dolphy-App)** (GPL-3.0)
- **[RBN-Apps/Quick-Tile-Settings](https://github.com/RBN-Apps/Quick-Tile-Settings)** - コンパニオン アプリの統合
- **[AhmetCanArslan/ShizuWall](https://github.com/AhmetCanArslan/ShizuWall)** - コンパニオン アプリの統合
- **[Shevery Modules Community](https://github.com/topics/shevery-modules)** - コミュニティ モジュール エコシステム

### 特別な感謝の気持ち

以下の方々に心から感謝します。

- **Shizuku コミュニティ** - 継続的なサポート、フィードバック、テスト用
- **すべての貢献者** - バグを報告したり、機能を提案したり、PR を提出したり、OmniShizuku の改善に協力したすべての人
- **翻訳者** - OmniShizuku を多言語で利用できるようにするため
- **ベータ テスター** - バグの発見と安定性の確保を支援します。
- **OEM コミュニティ** - デバイス固有の回避策と修正を共有するための

###オムニ雫が選ばれる理由

OmniShizuku は、Shizuku のパワーと実用的なツールの包括的なスイートを 1 つの美しくデザインされたアプリに組み合わせた点で際立っています。 OmniShizuku は、デバイスのデブリング、調整、最適化、管理のために複数のアプリをやりくりするのではなく、一貫したエクスペリエンスですべてを 1 つにまとめます。ブロートウェアを無効にしたいカジュアル ユーザーであっても、システムの詳細なカスタマイズを求めるパワー ユーザーであっても、OmniShizuku は、安全性、可逆性、使いやすさを核として必要なツールを提供します。

---

## 📄 ライセンス

This project is licensed under the **GNU General Public License v3.0 (GPL-3.0)**. See the [LICENSE](../LICENSE) and [NOTICE](../NOTICE) files for full details.

```
Copyright (C) 2024-2026 krishna3163 and contributors

This program is free software: you can redistribute it and/or modify
it under the terms of the GNU General Public License as published by
the Free Software Foundation, either version 3 of the License, or
(at your option) any later version.

This program is distributed in the hope that it will be useful,
but WITHOUT ANY WARRANTY; without even the implied warranty of
MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
GNU General Public License for more details.

You should have received a copy of the GNU General Public License
along with this program.  If not, see <https://www.gnu.org/licenses/>.
```

---

## 💬 サポート

- **GitHub の問題**: [バグの報告または機能のリクエスト](https://github.com/krishna3163/OmniShizuku/issues)
- **GitHub ディスカッション**: [質問してアイデアを共有](https://github.com/krishna3163/OmniShizuku/Discussions)
- **ドキュメント**: ご希望の言語で README を確認してください。
- **ソースコード**: [github.com/krishna3163/OmniShizuku](https://github.com/krishna3163/OmniShizuku)

---

<div align="center">

**[krishna3163](https://github.com/krishna3163) と素晴らしい OmniShizuku コミュニティによる ❤️ で作成されました**

*OmniShizuku が役立つと思われる場合は、GitHub で ⭐ を付けることを検討してください!*

</div>
