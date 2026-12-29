# 誓言印章 · Shiyin for Android

「我愿**每**年春天种一棵树。」如果有人把「每」换成「今」，原签名还能通过核对吗？

誓言印章是一款原生 Android 应用。写下约定，署名并签署。收到完整 HTML 凭证的人可以断网核对原话，无需安装同一款应用。

**Android 2.2（5）**　Android 8.0 起　·　Kotlin　·　Jetpack Compose　·　[使用与构建](Android/README.md)

[官网直接下载 APK](https://quietengine.site/shiyin/Shiyin-2.2-5-release.apk)　·　[GitHub Releases](https://github.com/zzkws/Shiyin-Android/releases)　·　[添加静水载舟 F-Droid 独立源](https://quietengine.site/fdroid/repo?fingerprint=D0AD5543854878E8C5FAC7EEDEF58ED1AC863C760B7C64157F4EF223BFCEC1B4)

如需用 F-Droid 安装，请将上方软件源链接复制到 F-Droid 的「设置 → 软件源」中添加，刷新后搜索「誓言印章」。本源由静水载舟签署和维护，当前未收录到 F-Droid 主仓库。

> 自有代码和阅读器以 [GPL-2.0-or-later](Android/COPYING.md) 开源。如已安装开发证书签名的试用版，请保留原安装和设备。文件只能恢复原件，不能恢复签署用的私钥。

本版有生成式 AI 参与 Android 界面代码、测试和文案的编写。提交到其他仓库或商店前，请如实说明开发方式，核对相应的收录条件。

## 先试一次核对

1. 在浏览器打开[《春日之约》示例凭证](https://quietengine.site/shiyin/spring.html)，保存 HTML 后断网重开。查找「离线核验通过」。
2. 在 Android 版点「誓言簿 → 导入凭证」，选择同一份 HTML。查看预览后关闭，点「证明过程 → 查看每次确认」。
3. 想看改字会发生什么，在下方的工程里跑 `DocumentTest.signAndDetectEdits`。测试生成临时密钥和合成原件，分别修改标题、正文和署名，检查应用拒绝内容不符的副本。

只想写一份样例，可以[体验网页版](https://shiyanyinzhang.zzkws.chatgpt.site/)。网页版、iOS 和 Android 独立保存原件与密钥。请使用虚构内容。

## 构建调试版

保留整个目录结构，用 Android Studio 打开 `Android/`。需要 JDK 17、Android SDK Platform 36、Build Tools 35.0.0 和 Platform Tools。首次构建需联网下载依赖，无需 Xcode。

```sh
cd Android
./gradlew assembleDebug testDebugUnitTest
```

调试 APK 位于 `app/build/outputs/apk/debug/app-debug.apk`，应用标识带 `.debug`，可以和试用版并存。原有用户请保留原设备、应用和数据，卸载或清除数据会丢失私钥。

| 想了解什么 | 从哪里读 |
| --- | --- |
| 三个入口和界面状态 | [App.kt](Android/app/src/main/java/app/shiyin/vow/ui/App.kt) · [ShiyinModel.kt](Android/app/src/main/java/app/shiyin/vow/ShiyinModel.kt) |
| 标题、正文、署名如何一起签署 | [Document.kt](Android/app/src/main/java/app/shiyin/vow/core/Document.kt) · [DocumentTest.kt](Android/app/src/test/java/app/shiyin/vow/DocumentTest.kt) |
| 收到回执后如何核对 | [ProofClient.kt](Android/app/src/main/java/app/shiyin/vow/core/ProofClient.kt) · [ProofTest.kt](Android/app/src/test/java/app/shiyin/vow/ProofTest.kt) |
| HTML 导入、旧版兼容和文件交付 | [Letter.kt](Android/app/src/main/java/app/shiyin/vow/core/Letter.kt) · [互验测试](Android/tests/interop.mjs) |
| 断网重试、返回修改、导入和分享 | [JourneyTest.kt](Android/app/src/androidTest/java/app/shiyin/vow/JourneyTest.kt) |

## 数据去了哪里

- 签名在本机完成。签署后向时间戳服务提交 32 字节数字指纹。收到回执后还需取得完整证明，核对连续六个区块才会生成凭证。设备签署时间、收到回执的时间、区块的近似时间和核对完成时间分别记录。
- 离线核验检查签名、原件和所附证明的一致性。联网复核查询公开区块记录。签名能证明对密钥的持有，姓名由本人填写，是否履约还需另行确认。
- 主动创建进度链接或二维码时才向分享服务提交签名原件和证明材料。拿到链接的人可以查看内容和进度，不能从该页下载 HTML 或查看详细证明。停用链接无法收回已发出的副本。

## 参与测试

欢迎先从「系统字号放大后，能不能从核对页返回修改」这样的具体场景开始。请用合成样本，附上系统版本、应用构建号、字号、操作步骤、预期和实际结果。请勿公开个人誓言、原始凭证、密钥、分享链接、签名资料或设备日志。

## 复核这份源码

这份源码对应静水载舟的 Android 原生版。自有 Android 代码与共用阅读器按 [GPL 第 2 版](LICENSE.txt)或后续版本发布。含 Apache-2.0 组件的组合程序适用 GPL 第 3 版，详见[许可范围](Android/COPYING.md)。这里的 iOS 目录只收录构建所需的共用素材、模板和许可。示例凭证目录只含项目回归用的合成样本。请先在刚解压的目录校验清单，再执行构建。

在配置好 Android 构建环境、Node.js 22.13 或更新的兼容版本、npm 与 zsh 的 macOS 上执行以下命令。

```sh
shasum -a 256 -c --quiet SHA256SUMS
(cd Web && npm ci --ignore-scripts --no-audit --no-fund && npm run build)
cmp Web/kit/letter-kit.txt iOS/Shiyin/Resources/LetterKit.html
cmp Web/kit/trace-kit.txt iOS/Shiyin/Resources/TraceKit.html
./Android/自检.command --project
```

Web 目录只包含阅读器的构建输入、测试和互验需要的接口。为便于审查，`Web/dist/server/index.js` 直接调用同一份 `Web/src/site.js` 路由，省略部署站点的静态资源。测试使用内存数据库。这里没有完整 iOS 工程、网站发布配置、签名私钥或正式 APK。

[第三方依赖与声明](THIRD_PARTY_NOTICES.md)　·　[商店文案和截图](fastlane/metadata/android/)　·　[反馈时请使用合成样本](.github/ISSUE_TEMPLATE/android.md)


## 从源码复核正式 APK

在新的源码目录执行。构建 5 使用 JDK 17、Gradle 8.11.1、Android SDK 36、Build Tools 35.0.0。在 PATH 中提供 apksigner 和 apksigcopier。以下命令只需要公开的 APK 和源码。

```sh
(cd Android && ./gradlew assembleRelease)
apksigcopier compare --unsigned Shiyin-2.2-5-release.apk Android/app/build/outputs/apk/release/app-release-unsigned.apk
```

正式包使用 apksigner 的 --alignment-preserved true，启用 v2 和 v3。使用 [发行核对](Android/发行核对.command) 独立核对证书。上述检查已在 macOS 本机独立构建中通过。其他平台的构建结果还需独立验证。
