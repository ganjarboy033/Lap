plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

fun resolveIntConfig(name: String, defaultValue: Int): Int {
    val raw = (project.findProperty(name) as? String) ?: System.getenv(name)
    return raw?.trim()?.toIntOrNull() ?: defaultValue
}

fun resolveStringConfig(name: String, defaultValue: String): String {
    val raw = (project.findProperty(name) as? String) ?: System.getenv(name) ?: defaultValue
    return raw.trim().replace("\\", "\\\\").replace("\"", "\\\"")
}

android {
    namespace = "com.kruzenlab.nexoracloud"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.kruzenlab.nexoracloud"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "1.0.0"

        // Optional build-time TDLib defaults (overridden at runtime by user custom settings)
        val tgApiId = resolveIntConfig("TELEGRAM_API_ID", 0)
        val tgApiHash = resolveStringConfig("TELEGRAM_API_HASH", "")
        buildConfigField("int", "TELEGRAM_API_ID", tgApiId.toString())
        buildConfigField("String", "TELEGRAM_API_HASH", "\"$tgApiHash\"")

        ndk {
            val detectedAbis = listOf(
                file("src/main/jniLibs"),
                rootProject.file("third_party/tdlib/example/android/tdlib/libs")
            ).flatMap { base ->
                base.listFiles()?.filter { dir ->
                    dir.isDirectory && (dir.listFiles()?.any { it.isFile && it.name.endsWith(".so") } == true)
                }?.map { it.name } ?: emptyList()
            }.distinct()
            abiFilters += if (detectedAbis.isNotEmpty()) {
                detectedAbis
            } else {
                listOf("arm64-v8a", "armeabi-v7a", "x86_64")
            }
        }
    }

    signingConfigs {
        create("debugConfig") {
            storeFile = file("${rootDir}/debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
        debug {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("debugConfig")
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
        buildConfig = true
    }

    val tdlibGeneratedJavaDir = rootProject.file("third_party/tdlib/example/android/tdlib/java")
    val tdlibGeneratedLibsDir = rootProject.file("third_party/tdlib/example/android/tdlib/libs")
    val hasGeneratedTdlibJava = tdlibGeneratedJavaDir.resolve("org/drinkless/tdlib/TdApi.java").isFile

    sourceSets {
        getByName("main") {
            if (hasGeneratedTdlibJava) {
                java.srcDir(tdlibGeneratedJavaDir)
            }
            if (tdlibGeneratedLibsDir.isDirectory) {
                jniLibs.srcDirs("src/main/jniLibs", tdlibGeneratedLibsDir)
            } else {
                jniLibs.srcDirs("src/main/jniLibs")
            }
        }
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

dependencies {
    // Telegram TDLib: prefer generated third_party/tdlib bindings, then app/libs AAR/JAR, else compileOnly contract
    val hasGeneratedTdlibJava = rootProject.file("third_party/tdlib/example/android/tdlib/java/org/drinkless/tdlib/TdApi.java").isFile
    val tdlibArchives = fileTree(mapOf("dir" to "libs", "include" to listOf("*.aar", "*.jar")))
    if (!hasGeneratedTdlibJava) {
        if (tdlibArchives.files.isNotEmpty()) {
            implementation(tdlibArchives)
        } else {
            compileOnly(project(":tdlib-contract"))
        }
    }

    // Core, Lifecycle & ActivityResultRegistry (sinkronisasi versi stabil AndroidX)
    // Catatan: androidx.biometric:1.1.0 secara transitif menarik fragment:1.2.5 lama yang memiliki
    // validasi 16-bit checkForValidRequestCode(). Menyinkronkan fragment-ktx, appcompat,
    // activity-compose, dan core-ktx memastikan ActivityResultRegistry tidak pernah bentrok
    // dengan FragmentActivity di seluruh dependensi proyek.
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.activity.ktx)
    implementation(libs.androidx.appcompat)
    implementation(libs.androidx.fragment.ktx)
    implementation(libs.kotlinx.coroutines.android)

    // Jetpack Compose & Material 3
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.extended)
    implementation(libs.androidx.navigation.compose)

    // WorkManager, Local SQLite, SAF, Media Metadata & QR
    implementation(libs.androidx.work.runtime.ktx)
    implementation(libs.androidx.sqlite.ktx)
    implementation(libs.androidx.sqlite.framework)
    implementation(libs.androidx.documentfile)
    implementation(libs.androidx.exifinterface)
    implementation(libs.zxing.core)
    implementation(libs.androidx.biometric)

    debugImplementation(libs.androidx.compose.ui.tooling)
}
