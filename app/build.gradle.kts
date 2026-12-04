plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.daverin.camscanme"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.daverin.camscanme"
        minSdk = 24
        targetSdk = 34
        versionCode = (System.getenv("GITHUB_RUN_NUMBER")?.toIntOrNull() ?: 1)
        versionName = "1.0.${System.getenv("GITHUB_RUN_NUMBER") ?: "0"}"
        vectorDrawables { useSupportLibrary = true }
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        create("app") {
            // Kunci tanda tangan tetap supaya APK baru bisa dipasang menimpa versi lama.
            storeFile = file("camscanme.jks")
            storePassword = "camscanme123"
            keyAlias = "camscanme"
            keyPassword = "camscanme123"
        }
    }

    buildTypes {
        release {
            // Hanya HP Android (ARM); x86 hanya untuk emulator dan memperbesar APK
            ndk { abiFilters += listOf("arm64-v8a", "armeabi-v7a") }
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("app")
        }
        debug {
            signingConfig = signingConfigs.getByName("app")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    buildFeatures {
        compose = true
    }
    lint {
        checkReleaseBuilds = false
        abortOnError = false
    }
    packaging {
        resources.excludes += "/META-INF/{AL2.0,LGPL2.1}"
        // pustaka native dikompres di dalam APK (ukuran unduhan jauh lebih kecil)
        jniLibs.useLegacyPackaging = true
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.09.00")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.compose.ui:ui-tooling-preview")
    debugImplementation("androidx.compose.ui:ui-tooling")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
    androidTestImplementation(composeBom)
    androidTestImplementation("androidx.compose.ui:ui-test-junit4")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    androidTestImplementation("androidx.test:runner:1.6.2")
    androidTestImplementation("androidx.test:rules:1.6.1")

    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.activity:activity-compose:1.9.2")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.6")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")

    // Pemindai dokumen: deteksi tepi otomatis, koreksi perspektif, potong
    implementation("com.google.android.gms:play-services-mlkit-document-scanner:16.0.0-beta1")
    // OCR (ekstrak teks), model terbundel - bekerja offline
    implementation("com.google.mlkit:text-recognition:16.0.1")

    // Scan Kode QR (antarmuka pemindai dari Google Play Services)
    implementation("com.google.android.gms:play-services-code-scanner:16.1.0")
    // Penerjemahan foto (model diunduh sekali)
    implementation("com.google.mlkit:translate:17.0.3")
    implementation("com.google.mlkit:language-id:17.0.6")
    // Pas Foto: ganti latar
    implementation("com.google.mlkit:segmentation-selfie:16.0.0-beta6")

    // Kamera di dalam aplikasi (mode Ekstrak Teks, Stempel waktu, Pas Foto, QR, dll.)
    val camerax = "1.3.4"
    implementation("androidx.camera:camera-core:$camerax")
    implementation("androidx.camera:camera-camera2:$camerax")
    implementation("androidx.camera:camera-lifecycle:$camerax")
    implementation("androidx.camera:camera-view:$camerax")
    // QR / barcode langsung dari kamera
    implementation("com.google.android.gms:play-services-mlkit-barcode-scanning:18.3.1")

    implementation("io.coil-kt:coil-compose:2.7.0")
}
