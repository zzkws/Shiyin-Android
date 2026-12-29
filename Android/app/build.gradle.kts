plugins {
    id("com.android.application")
    kotlin("android")
    kotlin("plugin.compose")
    kotlin("plugin.serialization")
}

// Use the same checked-in, offline templates and artwork as iOS. Keep the
// asset list explicit so no private documents or signing materials can enter.
val shared = rootProject.file("../iOS/Shiyin")
val sharedArt by tasks.registering(Sync::class) {
    from(shared.resolve("Resources")) { include("desk.jpg", "wax.png") }
    from(shared.resolve("Assets.xcassets/BrandIcon.imageset/BrandIcon.png")) {
        rename { "brand.png" }
    }
    into(layout.buildDirectory.dir("generated/art/drawable-nodpi"))
}
val sharedReaders by tasks.registering(Sync::class) {
    from(shared.resolve("Resources")) { include("LetterKit.html", "TraceKit.html", "sample.json") }
    into(layout.buildDirectory.dir("generated/offline"))
}

android {
    namespace = "app.shiyin.vow"
    compileSdk = 36
    defaultConfig {
        applicationId = "app.shiyin.vow.dev6b265acc"
        minSdk = 26
        targetSdk = 36
        versionCode = 5
        versionName = "2.2"
        testInstrumentationRunner = "app.shiyin.vow.OfflineRunner"
    }
    buildTypes {
        debug { applicationIdSuffix = ".debug" }
        release {
            // Keep release bytes independent of the checkout and its Git metadata.
            vcsInfo.include = false
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
        create("trial") {
            initWith(getByName("release"))
            signingConfig = signingConfigs.getByName("debug")
            matchingFallbacks += "release"
        }
    }
    sourceSets["main"].apply {
        res.srcDir(layout.buildDirectory.dir("generated/art"))
        assets.srcDir(sharedReaders)
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures { compose = true; buildConfig = true }
    packaging { resources.excludes += setOf("META-INF/versions/9/OSGI-INF/MANIFEST.MF") }
    testOptions.unitTests.all {
        it.systemProperty("rootDirectory", rootProject.projectDir.parentFile.absolutePath)
    }
}

tasks.named("preBuild").configure { dependsOn(sharedArt, sharedReaders) }

kotlin { jvmToolchain(17) }

dependencies {
    val compose = platform("androidx.compose:compose-bom:2025.05.01")
    implementation(compose)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.9.0")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.8.1")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")
    implementation("org.bouncycastle:bcprov-jdk15to18:1.87")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("com.google.zxing:core:3.5.4")
    testImplementation("junit:junit:4.13.2")
    androidTestImplementation(compose)
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    androidTestImplementation("androidx.test:runner:1.6.2")
    androidTestImplementation("androidx.compose.ui:ui-test-junit4")
}
