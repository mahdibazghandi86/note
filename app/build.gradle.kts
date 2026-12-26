import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "ir.vandad.note"
    compileSdk = 37

    defaultConfig {
        applicationId = "ir.vandad.note"
        minSdk = 26
        targetSdk = 36
        versionCode = 10
        versionName = "1.0.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        ndk {
            // The offline speech engine ships native libraries for these ABIs.
            abiFilters += listOf("arm64-v8a", "x86_64")
        }
    }

    buildTypes {
        release {
            // Signed with the debug key so the APK can be installed on a phone.
            // A separate release key is needed before publishing on Google Play.
            signingConfig = signingConfigs.getByName("debug")
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
    }

    packaging {
        resources.excludes += "/META-INF/{AL2.0,LGPL2.1}"
        // whisper-android and the markdown math parser both ship the NDK C++ runtime.
        jniLibs {
            pickFirsts += "**/libc++_shared.so"
        }
    }

    androidResources {
        // Keep the bundled speech model uncompressed for fast, direct asset access.
        noCompress += listOf("onnx")
    }

    testOptions {
        unitTests {
            isIncludeAndroidResources = true
            all { test ->
                test.systemProperty("screenshot.dir", rootProject.file("screenshots").absolutePath)
                test.systemProperty("robolectric.pixelCopyRenderMode", "hardware")
            }
        }
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

// Unit tests run on the computer, so use the JVM bundled SQLite there instead of the Android AAR.
configurations.matching {
    it.name.endsWith("UnitTestRuntimeClasspath") || it.name.endsWith("UnitTestCompileClasspath")
}.configureEach {
    exclude(group = "androidx.sqlite", module = "sqlite-bundled-android")
    exclude(group = "androidx.sqlite", module = "sqlite-android")
    // Unit tests use the pure Kotlin/JVM PdfKmp backend on the computer; the APK uses the Android backend.
    exclude(group = "io.github.conamobiledev", module = "pdfkmp-android")
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2026.02.01"))
    implementation("androidx.core:core-ktx:1.16.0")
    implementation("androidx.activity:activity-compose:1.12.4")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.9.4")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.9.4")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.9.4")
    implementation("androidx.lifecycle:lifecycle-viewmodel-ktx:2.9.4")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")

    implementation("androidx.navigation:navigation-compose:2.10.2")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")

    // Native markdown renderer and the RaTeX math engine (offline, no WebView).
    implementation("com.swmansion.enriched.markdown:compose:0.3.0")
    implementation("com.swmansion.enriched.markdown:math:0.3.0")
    // RaTeX is already a runtime dependency of enriched-markdown math; expose it for PDF formulas.
    implementation("io.github.erweixin:ratex-android:0.1.14")

    // SQLite with FTS5, bundled in the APK so search works on every supported Android version.
    implementation("androidx.sqlite:sqlite-bundled:2.6.2")

    // Local in-app camera (CameraX) and EXIF rotation for gallery photos. No network use.
    implementation("androidx.camera:camera-core:1.6.2")
    implementation("androidx.camera:camera-camera2:1.6.2")
    implementation("androidx.camera:camera-lifecycle:1.6.2")
    implementation("androidx.camera:camera-view:1.6.2")
    implementation("androidx.exifinterface:exifinterface:1.4.2")

    // Local voice playback from the course assets folder. No network use.
    implementation("androidx.media3:media3-exoplayer:1.9.0")

    // Offline PDF generation (vector PDF with custom Vazirmatn font). No network use.
    implementation("io.github.conamobiledev:pdfkmp-android:1.3.2")
    implementation("androidx.startup:startup-runtime:1.2.0")

    // Offline streaming speech recognition (sherpa-onnx, Apache-2.0). No network use.
    implementation("com.github.k2-fsa.sherpa-onnx:sherpa-onnx:v2.0.4")

    // Offline high-quality file transcription (whisper.cpp prebuilt AAR, MIT).
    // The model is not bundled; the user picks a GGML model with SAF. No network use.
    implementation("dev.ffmpegkit-maintained:whisper-android:1.0.0")

    // ONNX Runtime Java bridge for offline PP-OCRv5 text recognition (MIT).
    // Local slim AAR: it carries only the JNI bridge and reuses libonnxruntime.so
    // from sherpa-onnx, so both native libraries are exactly the same 1.28.2 build.
    implementation(files("libs/onnxruntime4j-1.28.2.aar"))

    debugImplementation("androidx.compose.ui:ui-tooling")
    debugImplementation("androidx.compose.ui:ui-test-manifest")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.9.0")
    testImplementation("org.robolectric:robolectric:4.18.1")
    testImplementation("androidx.compose.ui:ui-test-junit4")
    // The JVM build of the bundled SQLite lets unit tests use FTS5 on the computer.
    testImplementation("androidx.sqlite:sqlite-bundled-jvm:2.6.2")
    testImplementation("androidx.sqlite:sqlite-jvm:2.6.2")
    // Test-only JVM PdfKmp backend (pure Kotlin writer, real PDF bytes on the computer)
    // and PDFBox to render generated PDF pages for inspection.
    testImplementation("io.github.conamobiledev:pdfkmp-jvm:1.3.2")
    testImplementation("org.apache.pdfbox:pdfbox:3.0.8")
    // Test-only OOXML reader to confirm Word can open the generated DOCX packages.
    testImplementation("org.apache.poi:poi-ooxml:5.4.1")
}
