plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("com.google.devtools.ksp")
}

android {
    namespace = "com.wakequest.app"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.wakequest.app"
        minSdk = 26
        targetSdk = 34
        versionCode = 1
        versionName = "1.0.0"
        vectorDrawables { useSupportLibrary = true }
    }

    // Release signing is supplied via environment variables (CI secrets) or
    // local gradle.properties (for a developer building a release APK on
    // their own machine). Never commit the keystore file or its passwords.
    //
    // Required values:
    //   RELEASE_KEYSTORE_PATH, RELEASE_KEYSTORE_PASSWORD, RELEASE_KEY_ALIAS, RELEASE_KEY_PASSWORD
    val releaseKeystorePath = System.getenv("RELEASE_KEYSTORE_PATH")
        ?: project.findProperty("RELEASE_KEYSTORE_PATH") as String?
    val releaseStorePassword = System.getenv("RELEASE_KEYSTORE_PASSWORD")
        ?: project.findProperty("RELEASE_KEYSTORE_PASSWORD") as String?
    val releaseKeyAlias = System.getenv("RELEASE_KEY_ALIAS")
        ?: project.findProperty("RELEASE_KEY_ALIAS") as String?
    val releaseKeyPassword = System.getenv("RELEASE_KEY_PASSWORD")
        ?: project.findProperty("RELEASE_KEY_PASSWORD") as String?
    val hasReleaseSigningConfig = !releaseKeystorePath.isNullOrBlank() &&
        !releaseStorePassword.isNullOrBlank() &&
        !releaseKeyAlias.isNullOrBlank() &&
        !releaseKeyPassword.isNullOrBlank()

    if (hasReleaseSigningConfig) {
        signingConfigs {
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
            isMinifyEnabled = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            if (hasReleaseSigningConfig) {
                signingConfig = signingConfigs.getByName("release")
            }
            // Without signing secrets configured (e.g. a fork or local clone
            // with no keystore set up), this build type falls back to being
            // unsigned; assembleRelease will still succeed but the APK
            // won't install until signed.
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }

    buildFeatures { compose = true }
    composeOptions { kotlinCompilerExtensionVersion = "1.5.14" }

    packaging {
        resources.excludes.add("/META-INF/{AL2.0,LGPL2.1}")
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.4")
    implementation("androidx.activity:activity-compose:1.9.1")

    implementation(platform("androidx.compose:compose-bom:2024.06.00"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.navigation:navigation-compose:2.7.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.4")

    // Room (alarms, streak, rewards persistence)
    implementation("androidx.room:room-runtime:2.6.1")
    implementation("androidx.room:room-ktx:2.6.1")
    ksp("androidx.room:room-compiler:2.6.1")

    // DataStore (settings: language, theme, last-wake streak)
    implementation("androidx.datastore:datastore-preferences:1.1.1")

    // WorkManager not required; AlarmManager handles exact scheduling.
    implementation("androidx.core:core-splashscreen:1.0.1")

    // Per-app language switching (AppCompatDelegate.setApplicationLocales)
    implementation("androidx.appcompat:appcompat:1.7.0")

    // Networking for the backend (auth + sync + league + friends — feature #5/#6/#10)
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("org.json:json:20231013")

    // Home-screen widget (feature #4) — Glance builds RemoteViews with a Compose-like DSL.
    implementation("androidx.glance:glance-appwidget:1.1.0")
    implementation("androidx.glance:glance-material3:1.1.0")

    // Security — encrypted storage for the auth token and keystore-backed password hints.
    implementation("androidx.security:security-crypto:1.1.0-alpha06")

    debugImplementation("androidx.compose.ui:ui-tooling")
}
