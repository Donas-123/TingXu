# 听序 · TingXu

听序是一款 Android 本地音频播放器，适合听力练习、跟读和分段复习。你可以给每首音频单独设置播放次数，整张歌单播完后自动停止。

**v1.9** · Android 8.0（API 26）及以上 · 离线使用

## 快速上手

1. 打开「我的歌单」，或轻点「新建歌单」给这次练习取个名字。
2. 轻点「导入音频」，在系统文件选择器中选取一个或多个音频文件。
3. 轻点音频右侧的「1 遍」，选择 1～5 遍，或通过「自定义次数」输入 1～9999。
4. 长按右侧的 `≡` 拖动排序，轻点「播放歌单」开始播放。

**次数指总播放遍数。** 设置为 1 遍时，播完一次就进入下一首。

### 示例：听一遍原文，跟读三遍

| 顺序 | 音频 | 播放次数 | 播放方式 |
| --- | --- | ---: | --- |
| 01 | 原文 | 1 遍 | 顺序播放 |
| 02 | 中文讲解 | 1 遍 | 仅点播 |
| 03 | 分句跟读 | 3 遍 | 顺序播放 |
| 04 | 全文复习 | 1 遍 | 顺序播放 |

轻点「播放歌单」后，听序会播放原文，跳过中文讲解，播放三遍分句跟读，最后播放一遍全文复习并停止。

想听讲解时，直接点「中文讲解」即可。讲解播完后会接着播放分句跟读和全文复习，下次顺播仍会跳过讲解。

## 操作指南

| 想做什么 | 操作 |
| --- | --- |
| 从指定音频开始 | 轻点音频名称，从第 1 遍开始。再点当前音频会从头重播 |
| 设置仅点播 | 轻点右侧 `≡`，开启「顺序播放时跳过」 |
| 批量改次数或删除 | 长按音频名称进入多选，逐个勾选或全选，再点底部操作按钮 |
| 调整顺序 | 长按 `≡` 拖动，或轻点 `≡` 选择上移、下移 |
| 快进或快退 | 播放或暂停时拖动进度条，松手后定位，当前遍数保留 |
| 切换或管理歌单 | 点顶部歌单名称切换，点「管理」重命名或删除 |

播放期间可以切到后台。编辑音频或切换歌单前，请先轻点「停止」。如果整张歌单都设为「仅点播」，请直接轻点想听的音频。

## 文件与数据

- 导入时会将音频复制到应用私有目录，占用额外存储空间。文件名后缀仅在界面中隐藏。
- 歌单、顺序、播放次数和仅点播设置保存在本机。删除歌单或移除音频会删除对应副本，手机中的原文件会保留。
- 卸载应用或清除应用数据会移除歌单和导入的副本，请保留原始音频。

## 从源码构建

仓库提供 Windows PowerShell 构建脚本。APK、Android SDK 和签名文件均未纳入版本控制。

### 1. 准备环境

使用 Windows、PowerShell 7.4 或更高版本、JDK 17、Android SDK Platform 35 和 Build Tools 35.0.0。脚本直接调用 Android 构建工具，无需 Gradle。

~~~powershell
git clone https://github.com/Donas-123/TingXu.git
Set-Location TingXu
~~~

检查 [build.ps1](build.ps1) 开头的三个路径。如果已通过 Android Studio 安装 SDK，可直接将变量改为本机实际位置。

| 变量 | 默认路径 | 用途 |
| --- | --- | --- |
| `$j` | `C:/Program Files/Java/jdk-17/bin` | JDK 工具目录 |
| `$b` | `sdk/android-15` | 包含 `aapt2.exe`、`zipalign.exe` 和 `lib/` 的 Build Tools 目录 |
| `$a` | `sdk/android-35/android.jar` | Android 35 平台库 |

### 2. 测试与打包

~~~powershell
./build.ps1
~~~

脚本先运行 [逻辑测试](tests/SequenceTest.java)，覆盖播放次数、跳转、仅点播、排序、时间格式和文件名显示，再编译、对齐、签名并验证 APK。成功后可将仓库根目录的 `TingXu.apk` 复制到手机安装。

> **签名提醒**
> 首次构建会在本地生成密钥库 `local.p12` 和明文密码文件 `local.pass`。请妥善备份并限制访问，不要提交或公开这些文件。覆盖安装需要沿用原签名，新生成的密钥无法覆盖其他签名的安装包。

## 源码导航

| 文件 | 职责 |
| --- | --- |
| [Main.java](app/src/main/java/local/loop/Main.java) | 歌单界面、文件导入、批量编辑和进度条 |
| [Player.java](app/src/main/java/local/loop/Player.java) | 后台播放、音频焦点和通知 |
| [Sequence.java](app/src/main/java/local/loop/Sequence.java) | 播放遍数、点播跳转和顺播跳过 |
| [Order.java](app/src/main/java/local/loop/Order.java) | 拖动排序 |
| [PlaybackTime.java](app/src/main/java/local/loop/PlaybackTime.java) · [TrackName.java](app/src/main/java/local/loop/TrackName.java) | 时间格式和音频名称显示 |
