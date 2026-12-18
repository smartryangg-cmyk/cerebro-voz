plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

fun javaString(valor: String): String =
    "\"" + valor.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n") + "\""

val codigoVersao: Int = System.getenv("VERSION_CODE")?.trim()?.toIntOrNull() ?: 1
val urlCerebro: String = System.getenv("CEREBRO_URL")?.trim()?.takeIf { it.isNotEmpty() }
    ?: "" // vazio: o app pede o endereço do seu servidor na primeira abertura
val temKeystore: Boolean = !System.getenv("KEYSTORE_PATH").isNullOrBlank()

android {
    namespace = "app.cerebro"
    compileSdk = 35

    defaultConfig {
        applicationId = "app.cerebro"
        minSdk = 26
        targetSdk = 35
        versionCode = codigoVersao
        versionName = "1.0.$codigoVersao"

        buildConfigField("String", "CEREBRO_URL", javaString(urlCerebro))
    }

    signingConfigs {
        if (temKeystore) {
            create("release") {
                storeFile = file(System.getenv("KEYSTORE_PATH")!!)
                storePassword = System.getenv("KEYSTORE_PASSWORD")
                keyAlias = System.getenv("KEY_ALIAS")
                keyPassword = System.getenv("KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        getByName("release") {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            // Sem chave própria, assina com a chave de debug para o APK instalar.
            signingConfig = if (temKeystore) signingConfigs.getByName("release") else signingConfigs.getByName("debug")
        }
    }

    buildFeatures {
        buildConfig = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    lint {
        checkReleaseBuilds = false
        abortOnError = false
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("com.google.android.material:material:1.12.0")
    implementation("androidx.work:work-runtime-ktx:2.9.1")
    implementation("androidx.recyclerview:recyclerview:1.3.2")
}
