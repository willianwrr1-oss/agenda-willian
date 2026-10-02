import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

// Assinatura de release: só é usada quando as variáveis de ambiente existirem
// (o workflow release-apk.yml as preenche a partir dos Secrets do GitHub).
val ksPath: String? = System.getenv("KEYSTORE_PATH")

// Data/hora desta compilação (horário de Brasília), exibida em Configurações.
val buildStamp: String = ZonedDateTime.now(ZoneId.of("America/Sao_Paulo"))
    .format(DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm"))

android {
    namespace = "com.willian.agenda"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.willian.agenda"
        minSdk = 26
        targetSdk = 34
        versionCode = (System.getenv("GITHUB_RUN_NUMBER") ?: "1").toInt()
        versionName = "1.0.${System.getenv("GITHUB_RUN_NUMBER") ?: "0"}"
        buildConfigField("String", "BUILD_DATE", "\"$buildStamp\"")
    }

    signingConfigs {
        // Chave de debug fixa: todas as compilações usam a mesma assinatura,
        // então o APK novo consegue atualizar o app já instalado.
        getByName("debug") {
            storeFile = file("debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
        if (ksPath != null) {
            create("release") {
                storeFile = file(ksPath)
                storePassword = System.getenv("KEYSTORE_PASSWORD")
                keyAlias = System.getenv("KEY_ALIAS")
                keyPassword = System.getenv("KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            if (ksPath != null) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
    }

    buildFeatures {
        viewBinding = true
        buildConfig = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("com.google.android.material:material:1.12.0")
    implementation("androidx.recyclerview:recyclerview:1.3.2")
}
