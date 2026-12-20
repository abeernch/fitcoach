plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.google.devtools.ksp")
    id("org.jetbrains.kotlin.plugin.serialization")
}

// CI passes the run number, so every APK has a higher version and installs over the last one.
val buildNumber = (System.getenv("GITHUB_RUN_NUMBER") ?: "1").toInt()

android {
    namespace = "com.abeernch.fitcoach"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.abeernch.fitcoach"
        minSdk = 26
        targetSdk = 35
        versionCode = buildNumber
        versionName = "0.1.$buildNumber"
        buildConfigField("boolean", "TEST_HOOKS", "false")
    }

    // One fixed key for every build. Android refuses an update signed with a different key,
    // and uninstalling to get round that would delete everything logged in the app.
    signingConfigs {
        create("shared") {
            storeFile = file("fitcoach.keystore")
            storePassword = "fitcoach"
            keyAlias = "fitcoach"
            keyPassword = "fitcoach"
        }
    }

    buildTypes {
        getByName("debug") {
            signingConfig = signingConfigs.getByName("shared")
        }
        // Emulator walkthrough build: the same app plus test launch options (seeded demo history).
        create("uitest") {
            initWith(getByName("debug"))
            signingConfig = signingConfigs.getByName("shared")
            buildConfigField("boolean", "TEST_HOOKS", "true")
            matchingFallbacks += listOf("debug")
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
}

// Room writes each database version's layout here, so later versions can migrate without data loss.
ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.animation:animation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")

    implementation("androidx.room:room-runtime:2.6.1")
    implementation("androidx.room:room-ktx:2.6.1")
    ksp("androidx.room:room-compiler:2.6.1")

    // Backup files (JSON inside the encrypted file).
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.3")
    // Google's barcode scanner screen: uses the camera through Play services, so this app needs no camera permission.
    implementation("com.google.android.gms:play-services-code-scanner:16.1.0")
    // Watch data from Zepp, through Health Connect.
    implementation("androidx.health.connect:connect-client:1.1.0")
    // Hourly background import.
    implementation("androidx.work:work-runtime-ktx:2.9.1")

    testImplementation("junit:junit:4.13.2")
    // Real org.json for unit tests (Android's copy is only a stub off the phone).
    testImplementation("org.json:json:20240303")
}
