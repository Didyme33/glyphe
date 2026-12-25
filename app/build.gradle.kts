import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

// Clé de publication, hors du dépôt : ~/.gradle/gradle.properties donne le chemin de son
// fichier de réglages (didyme.signing=…). Sans elle, la release ne se construit pas : mieux
// qu'un APK signé d'une autre clé, qu'Android refuserait d'installer par-dessus.
val releaseSigning = providers.gradleProperty("didyme.signing").orNull
    ?.let { path -> Properties().apply { file(path).inputStream().use { load(it) } } }

android {
    signingConfigs {
        create("release") {
            releaseSigning?.let { p ->
                storeFile = file(p.getProperty("storeFile"))
                storePassword = p.getProperty("storePassword")
                keyAlias = p.getProperty("keyAlias")
                keyPassword = p.getProperty("keyPassword")
            }
        }
    }

    namespace = "com.didyme.glyphe"
    compileSdk = 35
    ndkVersion = "29.0.14206865"

    defaultConfig {
        applicationId = "com.didyme.glyphe"
        minSdk = 28
        targetSdk = 35
        versionCode = 20
        versionName = "0.11.0"

        // Le Pixel est en arm64 ; x86_64 sert à l'émulateur. Les deux autres ABI
        // doubleraient l'APK (la bibliothèque OCR de ML Kit pèse 11 Mo par ABI).
        // `-Ppixel` : arm64 seul, pour l'APK envoyé au téléphone (20 Mo de moins).
        ndk {
            abiFilters += if (project.hasProperty("pixel")) listOf("arm64-v8a") else listOf("arm64-v8a", "x86_64")
        }
    }

    // Deux versions, même applicationId : « reserve » (sans Internet, les modèles de traduction
    // viennent de Réserve) et « autonome » (télécharge elle-même ses modèles depuis Hugging Face).
    flavorDimensions += "modeles"
    productFlavors {
        create("reserve") {
            dimension = "modeles"
            isDefault = true
            buildConfigField("boolean", "AUTONOMOUS", "false")
        }
        create("autonome") {
            dimension = "modeles"
            buildConfigField("boolean", "AUTONOMOUS", "true")
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            // Clé commune à Réserve, Verbatim, Glyphe et Touche : la permission « signature »
            // de Réserve ne s'accorde qu'aux applis signées comme elle.
            signingConfig = signingConfigs.getByName("release")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }


    // Les modèles sont lus en mémoire projetée : ils doivent rester non compressés dans l'APK.
    androidResources {
        noCompress += "tflite"
    }

    // Bibliothèques natives compressées dans l'APK (décompressées à l'installation) :
    // celle de ML Kit passe de 11 Mo à bien moins, et l'APK tient sous 30 Mo pour l'envoi.
    packaging {
        jniLibs.useLegacyPackaging = true
    }

    // Couche de prêt de Réserve (reserve_fs.c) : présente à Bergamot les modèles empruntés.
    externalNativeBuild { cmake { path = file("src/main/cpp/CMakeLists.txt") } }

    buildFeatures {
        compose = true
        buildConfig = true
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}


// LiteRT 2.x tire les bibliothèques Google Play (livraison de modèles par le Play Store,
// AiPackModelProvider) : jamais utilisées ici, et elles ajoutaient des services au manifeste.
// (com.google.android.gms reste : ML Kit en a besoin.)
configurations.configureEach {
    exclude(group = "com.google.android.play")
}
dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.ui)
    implementation(libs.androidx.ui.graphics)
    implementation(libs.androidx.ui.tooling.preview)
    implementation(libs.androidx.material3)
    debugImplementation(libs.androidx.ui.tooling)

    // Modèle latin embarqué dans l'APK : aucun téléchargement, fonctionne hors ligne
    // dès l'installation (la variante « play-services » le téléchargerait au premier usage).
    implementation(libs.mlkit.text.recognition)
    implementation(libs.kotlinx.coroutines.play.services)

    // PaddleOCR : interpréteur LiteRT classique, sur CPU (XNNPack).
    implementation(libs.litert)

    // Gemma 4 E2B (LiteRT-LM) : traduction de la sélection, modèle emprunté à Réserve.
    implementation("com.google.ai.edge.litertlm:litertlm-android:0.20.1")
    // La puce d'IA du Tensor G6 : même version de LiteRT que celle de LiteRT-LM 0.20.1.
    implementation("com.google.ai.edge.litert:litert-npu-runtime-google-tensor:2.4.1")

    testImplementation(libs.junit)
    // org.json d'Android n'est qu'un bouchon sur la JVM : les tests lisent leurs fixtures avec le vrai.
    testImplementation(libs.org.json)

}
