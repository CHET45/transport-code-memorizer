import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.serialization)
}

// Mobilly's embedded client API key is a secret recovered from the official app. It is kept OUT of
// source control: set `mobilly.apiKey` in local.properties (or the MOBILLY_API_KEY env var). Without
// it the app compiles but Mobilly auth will fail — see README for how to obtain the key.
val localProperties = Properties().apply {
    val f = rootProject.file("local.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}
val mobillyApiKey: String =
    localProperties.getProperty("mobilly.apiKey")
        ?: System.getenv("MOBILLY_API_KEY")
        ?: "YOUR_MOBILLY_API_KEY"

android {
    namespace = "com.transit.saver"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.transit.saver"
        minSdk = 26
        targetSdk = 34
        versionCode = 5
        versionName = "0.4.1"
        vectorDrawables { useSupportLibrary = true }

        buildConfigField("String", "MOBILLY_API_KEY", "\"$mobillyApiKey\"")
    }

    buildTypes {
        release {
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
    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        compose = true
        aidl = true
        buildConfig = true
    }
    composeOptions {
        kotlinCompilerExtensionVersion = libs.versions.composeCompiler.get()
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.activity.compose)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.ui)
    implementation(libs.androidx.ui.graphics)
    implementation(libs.androidx.ui.tooling.preview)
    implementation(libs.androidx.material3)
    implementation(libs.androidx.navigation.compose)

    implementation(libs.androidx.datastore.preferences)
    implementation(libs.androidx.security.crypto)

    implementation(libs.okhttp)
    implementation(libs.okhttp.logging)
    implementation(libs.retrofit)
    implementation(libs.retrofit.kotlinx.serialization)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.zxing.core)

    // Garmin Connect IQ Companion SDK — talk to the watch app over BLE via Garmin Connect Mobile.
    implementation("com.garmin.connectiq:ciq-companion-app-sdk:2.2.0@aar")

    // Shizuku — read Mobilly's token from its MMKV via shell privileges (no root).
    implementation(libs.shizuku.api)
    implementation(libs.shizuku.provider)

    testImplementation("junit:junit:4.13.2")

    debugImplementation(libs.androidx.ui.tooling)
}
