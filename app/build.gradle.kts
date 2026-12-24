import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

val localProperties = Properties().apply {
    val file = rootProject.file("local.properties")
    if (file.isFile) file.inputStream().use { load(it) }
}

fun signingProp(envKey: String, propKey: String): String? =
    System.getenv(envKey)?.takeIf { it.isNotBlank() }
        ?: localProperties.getProperty(propKey)?.takeIf { it.isNotBlank() }

val releaseKeystorePath = signingProp("REXPAL_KEYSTORE_PATH", "rexpal.keystore.path")
val releaseKeyAlias = signingProp("REXPAL_KEY_ALIAS", "rexpal.keystore.alias")
val releaseStorePassword = signingProp("REXPAL_KEYSTORE_PASSWORD", "rexpal.keystore.storePassword")
val releaseKeyPassword = signingProp("REXPAL_KEY_PASSWORD", "rexpal.keystore.keyPassword")
val hasReleaseSigning = releaseKeystorePath != null &&
    file(releaseKeystorePath).isFile &&
    releaseKeyAlias != null &&
    releaseStorePassword != null &&
    releaseKeyPassword != null

android {
    namespace = "com.rexpal"
    compileSdk = 37
    buildToolsVersion = "36.1.0"

    defaultConfig {
        applicationId = "com.rexpal"
        minSdk = 28
        targetSdk = 36
        versionCode = 3
        versionName = "1.2.0"

        ndk {
            abiFilters += "arm64-v8a"
        }

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        if (hasReleaseSigning) {
            create("release") {
                storeFile = file(releaseKeystorePath!!)
                storePassword = releaseStorePassword
                keyAlias = releaseKeyAlias
                keyPassword = releaseKeyPassword
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            if (hasReleaseSigning) {
                signingConfig = signingConfigs.getByName("release")
            }
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    packaging {
        // Keep native libs uncompressed and 16 KB page-aligned for Android 15+ devices.
        jniLibs {
            useLegacyPackaging = false
        }
    }

    testOptions {
        unitTests.isReturnDefaultValues = true
    }
}

val buildGhostty = tasks.register<Exec>("buildGhostty") {
    group = "build"
    description = "Compiles libghostty-vt and the RexPal JNI bridge for arm64-v8a."
    commandLine("uv", "run", "python", rootProject.file("tools/build_ghostty.py").absolutePath)
    inputs.file(rootProject.file("tools/build_ghostty.py"))
    inputs.file(rootProject.file("native/ghostty_jni.c"))
    outputs.file(layout.projectDirectory.file("src/main/jniLibs/arm64-v8a/librexpal_ghostty.so"))
}

tasks.named("preBuild") {
    dependsOn(buildGhostty)
}

dependencies {
    implementation(project(":core"))

    implementation(platform("androidx.compose:compose-bom:2026.09.00"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.animation:animation")
    implementation("androidx.compose.material3:material3:1.5.0")
    implementation("androidx.compose.material:material-icons-extended")

    implementation("dev.chrisbanes.haze:haze:2.2.0")
    implementation("dev.chrisbanes.haze:haze-blur:2.2.0")

    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.core:core-ktx:1.16.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.9.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.9.0")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.9.0")

    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")

    debugImplementation("androidx.compose.ui:ui-tooling")
    testImplementation("junit:junit:4.13.2")
}
