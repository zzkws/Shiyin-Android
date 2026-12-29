# Android 第三方依赖核对

自有 Android 代码与共用阅读器按 GPL-2.0-or-later 提供。含 Apache-2.0 组件的组合发行版选用 GPL 第 3 版。以下声明只适用于对应的第三方组件。

## Android

比对 Gradle 为试用版和正式配置生成的打包依赖清单，共 64 个坐标。许可按本机缓存中对应版本的 Maven POM 记录，含父项目声明。这里统计压缩前的依赖，不包含测试库。发布前还需核对成品内的版权、声明与各分发渠道要求。

[Apache License 2.0](notices/Apache-2.0.txt)　·　[Bouncy Castle 声明](notices/Bouncy-Castle.txt)

| 组件和版本 | 声明 | POM 出处 |
| --- | --- | --- |
| `androidx.activity:activity-compose:1.10.1` | Apache-2.0 | [模块](https://dl.google.com/dl/android/maven2/androidx/activity/activity-compose/1.10.1/activity-compose-1.10.1.pom) |
| `androidx.activity:activity-ktx:1.10.1` | Apache-2.0 | [模块](https://dl.google.com/dl/android/maven2/androidx/activity/activity-ktx/1.10.1/activity-ktx-1.10.1.pom) |
| `androidx.activity:activity:1.10.1` | Apache-2.0 | [模块](https://dl.google.com/dl/android/maven2/androidx/activity/activity/1.10.1/activity-1.10.1.pom) |
| `androidx.annotation:annotation-experimental:1.4.1` | Apache-2.0 | [模块](https://dl.google.com/dl/android/maven2/androidx/annotation/annotation-experimental/1.4.1/annotation-experimental-1.4.1.pom) |
| `androidx.annotation:annotation-jvm:1.9.1` | Apache-2.0 | [模块](https://dl.google.com/dl/android/maven2/androidx/annotation/annotation-jvm/1.9.1/annotation-jvm-1.9.1.pom) |
| `androidx.arch.core:core-common:2.2.0` | Apache-2.0 | [模块](https://dl.google.com/dl/android/maven2/androidx/arch/core/core-common/2.2.0/core-common-2.2.0.pom) |
| `androidx.arch.core:core-runtime:2.2.0` | Apache-2.0 | [模块](https://dl.google.com/dl/android/maven2/androidx/arch/core/core-runtime/2.2.0/core-runtime-2.2.0.pom) |
| `androidx.autofill:autofill:1.0.0` | Apache-2.0 | [模块](https://dl.google.com/dl/android/maven2/androidx/autofill/autofill/1.0.0/autofill-1.0.0.pom) |
| `androidx.collection:collection-jvm:1.5.0` | Apache-2.0 | [模块](https://dl.google.com/dl/android/maven2/androidx/collection/collection-jvm/1.5.0/collection-jvm-1.5.0.pom) |
| `androidx.collection:collection-ktx:1.5.0` | Apache-2.0 | [模块](https://dl.google.com/dl/android/maven2/androidx/collection/collection-ktx/1.5.0/collection-ktx-1.5.0.pom) |
| `androidx.compose.animation:animation-android:1.8.2` | Apache-2.0 | [模块](https://dl.google.com/dl/android/maven2/androidx/compose/animation/animation-android/1.8.2/animation-android-1.8.2.pom) |
| `androidx.compose.animation:animation-core-android:1.8.2` | Apache-2.0 | [模块](https://dl.google.com/dl/android/maven2/androidx/compose/animation/animation-core-android/1.8.2/animation-core-android-1.8.2.pom) |
| `androidx.compose.foundation:foundation-android:1.8.2` | Apache-2.0 | [模块](https://dl.google.com/dl/android/maven2/androidx/compose/foundation/foundation-android/1.8.2/foundation-android-1.8.2.pom) |
| `androidx.compose.foundation:foundation-layout-android:1.8.2` | Apache-2.0 | [模块](https://dl.google.com/dl/android/maven2/androidx/compose/foundation/foundation-layout-android/1.8.2/foundation-layout-android-1.8.2.pom) |
| `androidx.compose.material3:material3-android:1.3.2` | Apache-2.0 | [模块](https://dl.google.com/dl/android/maven2/androidx/compose/material3/material3-android/1.3.2/material3-android-1.3.2.pom) |
| `androidx.compose.material:material-icons-core-android:1.7.8` | Apache-2.0 | [模块](https://dl.google.com/dl/android/maven2/androidx/compose/material/material-icons-core-android/1.7.8/material-icons-core-android-1.7.8.pom) |
| `androidx.compose.material:material-ripple-android:1.8.2` | Apache-2.0 | [模块](https://dl.google.com/dl/android/maven2/androidx/compose/material/material-ripple-android/1.8.2/material-ripple-android-1.8.2.pom) |
| `androidx.compose.runtime:runtime-android:1.8.2` | Apache-2.0 | [模块](https://dl.google.com/dl/android/maven2/androidx/compose/runtime/runtime-android/1.8.2/runtime-android-1.8.2.pom) |
| `androidx.compose.runtime:runtime-saveable-android:1.8.2` | Apache-2.0 | [模块](https://dl.google.com/dl/android/maven2/androidx/compose/runtime/runtime-saveable-android/1.8.2/runtime-saveable-android-1.8.2.pom) |
| `androidx.compose.ui:ui-android:1.8.2` | Apache-2.0 | [模块](https://dl.google.com/dl/android/maven2/androidx/compose/ui/ui-android/1.8.2/ui-android-1.8.2.pom) |
| `androidx.compose.ui:ui-geometry-android:1.8.2` | Apache-2.0 | [模块](https://dl.google.com/dl/android/maven2/androidx/compose/ui/ui-geometry-android/1.8.2/ui-geometry-android-1.8.2.pom) |
| `androidx.compose.ui:ui-graphics-android:1.8.2` | Apache-2.0 | [模块](https://dl.google.com/dl/android/maven2/androidx/compose/ui/ui-graphics-android/1.8.2/ui-graphics-android-1.8.2.pom) |
| `androidx.compose.ui:ui-text-android:1.8.2` | Apache-2.0 | [模块](https://dl.google.com/dl/android/maven2/androidx/compose/ui/ui-text-android/1.8.2/ui-text-android-1.8.2.pom) |
| `androidx.compose.ui:ui-unit-android:1.8.2` | Apache-2.0 | [模块](https://dl.google.com/dl/android/maven2/androidx/compose/ui/ui-unit-android/1.8.2/ui-unit-android-1.8.2.pom) |
| `androidx.compose.ui:ui-util-android:1.8.2` | Apache-2.0 | [模块](https://dl.google.com/dl/android/maven2/androidx/compose/ui/ui-util-android/1.8.2/ui-util-android-1.8.2.pom) |
| `androidx.concurrent:concurrent-futures:1.1.0` | Apache-2.0 | [模块](https://dl.google.com/dl/android/maven2/androidx/concurrent/concurrent-futures/1.1.0/concurrent-futures-1.1.0.pom) |
| `androidx.core:core-ktx:1.13.1` | Apache-2.0 | [模块](https://dl.google.com/dl/android/maven2/androidx/core/core-ktx/1.13.1/core-ktx-1.13.1.pom) |
| `androidx.core:core-viewtree:1.0.0` | Apache-2.0 | [模块](https://dl.google.com/dl/android/maven2/androidx/core/core-viewtree/1.0.0/core-viewtree-1.0.0.pom) |
| `androidx.core:core:1.13.1` | Apache-2.0 | [模块](https://dl.google.com/dl/android/maven2/androidx/core/core/1.13.1/core-1.13.1.pom) |
| `androidx.customview:customview-poolingcontainer:1.0.0` | Apache-2.0 | [模块](https://dl.google.com/dl/android/maven2/androidx/customview/customview-poolingcontainer/1.0.0/customview-poolingcontainer-1.0.0.pom) |
| `androidx.emoji2:emoji2:1.4.0` | Apache-2.0 | [模块](https://dl.google.com/dl/android/maven2/androidx/emoji2/emoji2/1.4.0/emoji2-1.4.0.pom) |
| `androidx.graphics:graphics-path:1.0.1` | Apache-2.0 | [模块](https://dl.google.com/dl/android/maven2/androidx/graphics/graphics-path/1.0.1/graphics-path-1.0.1.pom) |
| `androidx.interpolator:interpolator:1.0.0` | Apache-2.0 | [模块](https://dl.google.com/dl/android/maven2/androidx/interpolator/interpolator/1.0.0/interpolator-1.0.0.pom) |
| `androidx.lifecycle:lifecycle-common-java8:2.9.0` | Apache-2.0 | [模块](https://dl.google.com/dl/android/maven2/androidx/lifecycle/lifecycle-common-java8/2.9.0/lifecycle-common-java8-2.9.0.pom) |
| `androidx.lifecycle:lifecycle-common-jvm:2.9.0` | Apache-2.0 | [模块](https://dl.google.com/dl/android/maven2/androidx/lifecycle/lifecycle-common-jvm/2.9.0/lifecycle-common-jvm-2.9.0.pom) |
| `androidx.lifecycle:lifecycle-livedata-core:2.9.0` | Apache-2.0 | [模块](https://dl.google.com/dl/android/maven2/androidx/lifecycle/lifecycle-livedata-core/2.9.0/lifecycle-livedata-core-2.9.0.pom) |
| `androidx.lifecycle:lifecycle-process:2.9.0` | Apache-2.0 | [模块](https://dl.google.com/dl/android/maven2/androidx/lifecycle/lifecycle-process/2.9.0/lifecycle-process-2.9.0.pom) |
| `androidx.lifecycle:lifecycle-runtime-android:2.9.0` | Apache-2.0 | [模块](https://dl.google.com/dl/android/maven2/androidx/lifecycle/lifecycle-runtime-android/2.9.0/lifecycle-runtime-android-2.9.0.pom) |
| `androidx.lifecycle:lifecycle-runtime-compose-android:2.9.0` | Apache-2.0 | [模块](https://dl.google.com/dl/android/maven2/androidx/lifecycle/lifecycle-runtime-compose-android/2.9.0/lifecycle-runtime-compose-android-2.9.0.pom) |
| `androidx.lifecycle:lifecycle-runtime-ktx-android:2.9.0` | Apache-2.0 | [模块](https://dl.google.com/dl/android/maven2/androidx/lifecycle/lifecycle-runtime-ktx-android/2.9.0/lifecycle-runtime-ktx-android-2.9.0.pom) |
| `androidx.lifecycle:lifecycle-viewmodel-android:2.9.0` | Apache-2.0 | [模块](https://dl.google.com/dl/android/maven2/androidx/lifecycle/lifecycle-viewmodel-android/2.9.0/lifecycle-viewmodel-android-2.9.0.pom) |
| `androidx.lifecycle:lifecycle-viewmodel-compose-android:2.9.0` | Apache-2.0 | [模块](https://dl.google.com/dl/android/maven2/androidx/lifecycle/lifecycle-viewmodel-compose-android/2.9.0/lifecycle-viewmodel-compose-android-2.9.0.pom) |
| `androidx.lifecycle:lifecycle-viewmodel-ktx:2.9.0` | Apache-2.0 | [模块](https://dl.google.com/dl/android/maven2/androidx/lifecycle/lifecycle-viewmodel-ktx/2.9.0/lifecycle-viewmodel-ktx-2.9.0.pom) |
| `androidx.lifecycle:lifecycle-viewmodel-savedstate-android:2.9.0` | Apache-2.0 | [模块](https://dl.google.com/dl/android/maven2/androidx/lifecycle/lifecycle-viewmodel-savedstate-android/2.9.0/lifecycle-viewmodel-savedstate-android-2.9.0.pom) |
| `androidx.profileinstaller:profileinstaller:1.4.0` | Apache-2.0 | [模块](https://dl.google.com/dl/android/maven2/androidx/profileinstaller/profileinstaller/1.4.0/profileinstaller-1.4.0.pom) |
| `androidx.savedstate:savedstate-android:1.3.0` | Apache-2.0 | [模块](https://dl.google.com/dl/android/maven2/androidx/savedstate/savedstate-android/1.3.0/savedstate-android-1.3.0.pom) |
| `androidx.savedstate:savedstate-ktx:1.3.0` | Apache-2.0 | [模块](https://dl.google.com/dl/android/maven2/androidx/savedstate/savedstate-ktx/1.3.0/savedstate-ktx-1.3.0.pom) |
| `androidx.startup:startup-runtime:1.1.1` | Apache-2.0 | [模块](https://dl.google.com/dl/android/maven2/androidx/startup/startup-runtime/1.1.1/startup-runtime-1.1.1.pom) |
| `androidx.tracing:tracing:1.0.0` | Apache-2.0 | [模块](https://dl.google.com/dl/android/maven2/androidx/tracing/tracing/1.0.0/tracing-1.0.0.pom) |
| `androidx.versionedparcelable:versionedparcelable:1.1.1` | Apache-2.0 | [模块](https://dl.google.com/dl/android/maven2/androidx/versionedparcelable/versionedparcelable/1.1.1/versionedparcelable-1.1.1.pom) |
| `com.google.guava:listenablefuture:1.0` | Apache-2.0 | [模块](https://repo.maven.apache.org/maven2/com/google/guava/listenablefuture/1.0/listenablefuture-1.0.pom) · [许可来自父项目](https://repo.maven.apache.org/maven2/com/google/guava/guava-parent/26.0-android/guava-parent-26.0-android.pom) |
| `com.google.zxing:core:3.5.4` | Apache-2.0 | [模块](https://repo.maven.apache.org/maven2/com/google/zxing/core/3.5.4/core-3.5.4.pom) · [许可来自父项目](https://repo.maven.apache.org/maven2/com/google/zxing/zxing-parent/3.5.4/zxing-parent-3.5.4.pom) |
| `com.squareup.okhttp3:okhttp:4.12.0` | Apache-2.0 | [模块](https://repo.maven.apache.org/maven2/com/squareup/okhttp3/okhttp/4.12.0/okhttp-4.12.0.pom) |
| `com.squareup.okio:okio-jvm:3.6.0` | Apache-2.0 | [模块](https://repo.maven.apache.org/maven2/com/squareup/okio/okio-jvm/3.6.0/okio-jvm-3.6.0.pom) |
| `org.bouncycastle:bcprov-jdk15to18:1.87` | Bouncy Castle Licence | [模块](https://repo.maven.apache.org/maven2/org/bouncycastle/bcprov-jdk15to18/1.87/bcprov-jdk15to18-1.87.pom) |
| `org.jetbrains.kotlin:kotlin-stdlib-jdk7:1.9.10` | Apache-2.0 | [模块](https://repo.maven.apache.org/maven2/org/jetbrains/kotlin/kotlin-stdlib-jdk7/1.9.10/kotlin-stdlib-jdk7-1.9.10.pom) |
| `org.jetbrains.kotlin:kotlin-stdlib-jdk8:1.9.10` | Apache-2.0 | [模块](https://repo.maven.apache.org/maven2/org/jetbrains/kotlin/kotlin-stdlib-jdk8/1.9.10/kotlin-stdlib-jdk8-1.9.10.pom) |
| `org.jetbrains.kotlin:kotlin-stdlib:2.1.21` | Apache-2.0 | [模块](https://repo.maven.apache.org/maven2/org/jetbrains/kotlin/kotlin-stdlib/2.1.21/kotlin-stdlib-2.1.21.pom) |
| `org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2` | Apache-2.0 | [模块](https://repo.maven.apache.org/maven2/org/jetbrains/kotlinx/kotlinx-coroutines-android/1.10.2/kotlinx-coroutines-android-1.10.2.pom) |
| `org.jetbrains.kotlinx:kotlinx-coroutines-core-jvm:1.10.2` | Apache-2.0 | [模块](https://repo.maven.apache.org/maven2/org/jetbrains/kotlinx/kotlinx-coroutines-core-jvm/1.10.2/kotlinx-coroutines-core-jvm-1.10.2.pom) |
| `org.jetbrains.kotlinx:kotlinx-serialization-core-jvm:1.8.1` | Apache-2.0 | [模块](https://repo.maven.apache.org/maven2/org/jetbrains/kotlinx/kotlinx-serialization-core-jvm/1.8.1/kotlinx-serialization-core-jvm-1.8.1.pom) |
| `org.jetbrains.kotlinx:kotlinx-serialization-json-jvm:1.8.1` | Apache-2.0 | [模块](https://repo.maven.apache.org/maven2/org/jetbrains/kotlinx/kotlinx-serialization-json-jvm/1.8.1/kotlinx-serialization-json-jvm-1.8.1.pom) |
| `org.jetbrains:annotations:23.0.0` | Apache-2.0 | [模块](https://repo.maven.apache.org/maven2/org/jetbrains/annotations/23.0.0/annotations-23.0.0.pom) |
| `org.jspecify:jspecify:1.0.0` | Apache-2.0 | [模块](https://repo.maven.apache.org/maven2/org/jspecify/jspecify/1.0.0/jspecify-1.0.0.pom) |

## 离线阅读器与构建工具

前两项用于网页阅读器与互验，esbuild 用于本机构建。

- [@noble/ed25519 3.3.0 · MIT](notices/ed25519.txt)
- [@noble/hashes 2.5.1 · MIT](notices/hashes.txt)
- [esbuild 0.28.2 · MIT](notices/esbuild.txt)

[Gradle 8.11.1 LICENSE](notices/Gradle-LICENSE.txt)　·　[Gradle NOTICE](notices/Gradle-NOTICE.txt)
