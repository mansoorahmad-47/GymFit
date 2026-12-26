import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

// ---------------------------------------------------------------------------
// Versioning: CI passes VERSION_NAME from the git tag (v1.2.3 -> 1.2.3).
// versionCode is derived from the semantic version so it always increases:
// 1.2.3 -> 1_002_003. Supports minor/patch up to 999.
// ---------------------------------------------------------------------------
val appVersionName: String = (System.getenv("VERSION_NAME")?.takeIf { it.isNotBlank() }
    ?: providers.gradleProperty("gymfit.versionName").get()).removePrefix("v")

fun versionCodeOf(name: String): Int {
    val parts = name.substringBefore('-').substringBefore('+').split('.')
        .map { it.trim().toIntOrNull() ?: 0 } + listOf(0, 0, 0)
    return maxOf(1, parts[0] * 1_000_000 + parts[1] * 1_000 + parts[2])
}

val updateRepo: String = System.getenv("GITHUB_REPOSITORY")?.takeIf { it.isNotBlank() }
    ?: providers.gradleProperty("gymfit.updateRepo").get()

// ---------------------------------------------------------------------------
// Release signing. CI: KEYSTORE_PASSWORD (+ SIGNING_STORE_FILE set by the
// workflow). Local: keystore.properties (never commit it). The key alias
// defaults to "gymfit" and the key password to the keystore password.
// The SAME key must sign every release, otherwise Android refuses to
// install the update over the existing app.
// ---------------------------------------------------------------------------
val keystoreProps = Properties().apply {
    val f = rootProject.file("keystore.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}
// Trimmed: copy-pasted secrets often carry a trailing space or line break.
fun signingValue(env: String, prop: String): String? =
    (System.getenv(env)?.takeIf { it.isNotBlank() } ?: keystoreProps.getProperty(prop))?.trim()

android {
    namespace = "com.gymfit.app"
    // Compose 1.13 needs the Android 17 QPR SDK (API 37.1+) at compile time.
    compileSdk {
        version = release(37) {
            minorApiLevel = 2
        }
    }

    defaultConfig {
        applicationId = providers.gradleProperty("gymfit.applicationId").get()
        minSdk = 26
        targetSdk = 36
        versionCode = versionCodeOf(appVersionName)
        versionName = appVersionName
        buildConfigField("String", "UPDATE_REPO", "\"$updateRepo\"")
    }

    signingConfigs {
        val storePath = signingValue("SIGNING_STORE_FILE", "storeFile")
        if (storePath != null) {
            create("release") {
                storeFile = rootProject.file(storePath)
                val password = signingValue("KEYSTORE_PASSWORD", "storePassword")
                storePassword = password
                keyAlias = signingValue("SIGNING_KEY_ALIAS", "keyAlias") ?: "gymfit"
                keyPassword = signingValue("SIGNING_KEY_PASSWORD", "keyPassword") ?: password
            }
        }
    }

    flavorDimensions += "distribution"
    productFlavors {
        // APKs published on GitHub Releases. Includes the in-app self-updater.
        create("github") {
            dimension = "distribution"
            buildConfigField("boolean", "SELF_UPDATE", "true")
        }
        // Google Play build (AAB). Play forbids self-updating, so the updater
        // and the install-packages permission are left out entirely.
        create("play") {
            dimension = "distribution"
            buildConfigField("boolean", "SELF_UPDATE", "false")
        }
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.findByName("release")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    packaging {
        resources.excludes += "/META-INF/{AL2.0,LGPL2.1}"
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.core.splashscreen)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.process)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.browser)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.extended)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.datastore)
    implementation(libs.androidx.work.runtime.ktx)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.coroutines.play.services)
    implementation(libs.play.services.auth)
    implementation(libs.play.services.fitness)
    implementation(libs.okhttp)
    debugImplementation(libs.androidx.compose.ui.tooling)
    testImplementation(libs.junit)
}
