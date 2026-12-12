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
        minSdk = 24
        targetSdk = 35
        versionCode = maxOf((project.findProperty("VERSION_CODE") as String?)?.toIntOrNull() ?: 19, 19)
        versionName = (project.findProperty("VERSION_NAME") as String?)?.takeIf { it != "1.3.0" && it != "1.4.0" && it != "1.5.0" } ?: "1.7.3"

        ndk {
            abiFilters += listOf("armeabi-v7a", "arm64-v8a")
        }

        val activationSecret = System.getenv("ACTIVATION_SECRET")?.takeIf { it.isNotBlank() }
            ?: (project.findProperty("ACTIVATION_SECRET") as String?)?.takeIf { it.isNotBlank() }
            ?: "BAHAR-PRO-OFFLINE-2026-SECRET"
        buildConfigField("String", "ACTIVATION_SECRET", "\"$activationSecret\"")

        val supportWhatsapp = System.getenv("SUPPORT_WHATSAPP_PHONE")?.takeIf { it.isNotBlank() }
            ?: (project.findProperty("SUPPORT_WHATSAPP_PHONE") as String?)?.takeIf { it.isNotBlank() }
            ?: "9677XXXXXXXX"
        buildConfigField("String", "SUPPORT_WHATSAPP_PHONE", "\"$supportWhatsapp\"")

        val geminiApiKey = System.getenv("GEMINI_API_KEY")
            ?: (project.findProperty("GEMINI_API_KEY") as String?)
            ?: ""
        buildConfigField("String", "GEMINI_API_KEY", "\"$geminiApiKey\"")

        buildConfigField(
            "String",
            "MARINE_ZONES_URL",
            "\"https://firestore.googleapis.com/v1/projects/hidef-precept-xnzsc/databases/ai-studio-1358da95-8661-4fce-abaf-0aad63d1aae1/documents/marine_zones\""
        )

        buildConfigField(
            "String",
            "APP_RELEASE_URL",
            "\"https://firestore.googleapis.com/v1/projects/hidef-precept-xnzsc/databases/ai-studio-1358da95-8661-4fce-abaf-0aad63d1aae1/documents/releases/latest\""
        )

        buildConfigField(
            "String",
            "FIRESTORE_COMMIT_URL",
            "\"https://firestore.googleapis.com/v1/projects/hidef-precept-xnzsc/databases/ai-studio-1358da95-8661-4fce-abaf-0aad63d1aae1/documents:commit\""
        )

        buildConfigField(
            "String",
            "FIRESTORE_SUBSCRIBERS_DOC_PREFIX",
            "\"projects/hidef-precept-xnzsc/databases/ai-studio-1358da95-8661-4fce-abaf-0aad63d1aae1/documents/subscribers\""
        )

        buildConfigField(
            "String",
            "FIRESTORE_CATCH_INSIGHTS_DOC_PREFIX",
            "\"projects/hidef-precept-xnzsc/databases/ai-studio-1358da95-8661-4fce-abaf-0aad63d1aae1/documents/catch_insights\""
        )

        buildConfigField(
            "String",
            "FIRESTORE_RUN_QUERY_URL",
            "\"https://firestore.googleapis.com/v1/projects/hidef-precept-xnzsc/databases/ai-studio-1358da95-8661-4fce-abaf-0aad63d1aae1/documents:runQuery\""
        )

        buildConfigField(
            "String",
            "FIRESTORE_SUBSCRIPTION_STATUS_URL",
            "\"https://firestore.googleapis.com/v1/projects/hidef-precept-xnzsc/databases/ai-studio-1358da95-8661-4fce-abaf-0aad63d1aae1/documents/subscription_status\""
        )

        buildConfigField(
            "String",
            "FIRESTORE_TRADER_INVOICES_URL",
            "\"https://firestore.googleapis.com/v1/projects/hidef-precept-xnzsc/databases/ai-studio-1358da95-8661-4fce-abaf-0aad63d1aae1/documents/trader_invoices\""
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
                enableV3Signing = true
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            isShrinkResources = false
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
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.ui)
    implementation(libs.androidx.ui.graphics)
    implementation(libs.androidx.material3)
    implementation(libs.androidx.material.icons.core)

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

    // Encrypted Local Subscription Persistence & Background Revocation Sync
    implementation(libs.androidx.security.crypto)
    implementation(libs.androidx.work.runtime.ktx)
}
