plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
}

android {
    namespace = "com.bahar.navigation"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.bahar.navigation"
        minSdk = 26
        targetSdk = 35
        versionCode = (project.findProperty("VERSION_CODE") as String?)?.toIntOrNull() ?: 14
        versionName = (project.findProperty("VERSION_NAME") as String?) ?: "1.4.0"

        val activationSecret = System.getenv("ACTIVATION_SECRET")
            ?: (project.findProperty("ACTIVATION_SECRET") as String?)
            ?: ""
        buildConfigField("String", "ACTIVATION_SECRET", "\"$activationSecret\"")

        val supportWhatsapp = System.getenv("SUPPORT_WHATSAPP_PHONE")
            ?: (project.findProperty("SUPPORT_WHATSAPP_PHONE") as String?)
            ?: "966500000000"
        buildConfigField("String", "SUPPORT_WHATSAPP_PHONE", "\"$supportWhatsapp\"")

        buildConfigField(
            "String",
            "MARINE_ZONES_URL",
            "\"https://firestore.googleapis.com/v1/projects/hidef-precept-xnzsc/databases/ai-studio-1358da95-8661-4fce-abaf-0aad63d1aae1/documents/marine_zones\""
        )
    }

    signingConfigs {
        create("release") {
            val keystorePath = System.getenv("KEYSTORE_FILE")
            if (!keystorePath.isNullOrBlank() && file(keystorePath).exists()) {
                storeFile = file(keystorePath)
                storePassword = System.getenv("KEYSTORE_PASSWORD")
                keyAlias = System.getenv("KEY_ALIAS")
                keyPassword = System.getenv("KEY_PASSWORD")
                enableV1Signing = true
                enableV2Signing = true
            }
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
            val releaseSigning = signingConfigs.findByName("release")
            if (releaseSigning?.storeFile != null) {
                signingConfig = releaseSigning
            }
        }
        debug {
            applicationIdSuffix = ".debug"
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

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.ui)
    implementation(libs.androidx.ui.graphics)
    implementation(libs.androidx.ui.tooling.preview)
    implementation(libs.androidx.material3)
    implementation(libs.androidx.material.icons.extended)

    // Offline Room Database
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)

    // MapLibre Offline Maps + Location + Nearby Boat-to-Boat Sharing
    implementation(libs.maplibre.android)
    implementation(libs.okhttp)
    implementation(libs.play.services.location)
    implementation(libs.play.services.nearby)
    implementation(libs.kotlinx.coroutines.android)

    // Encrypted Local Subscription Persistence
    implementation(libs.androidx.security.crypto)
}
