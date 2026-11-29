import java.util.Base64

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
}

android {
    namespace = "app.opencodex"
    compileSdk = 35

    defaultConfig {
        applicationId = "app.opencodex"
        minSdk = 26
        // targetSdk 28 é intencional: permite exec() de binários dentro de
        // diretórios graváveis do app (rootfs/proot), mesma abordagem do Termux.
        // O app é distribuído por APK fora da Play Store. Ver docs/ARCHITECTURE.md.
        targetSdk = 28
        versionCode = 1
        versionName = "0.1.0"

        ndk {
            abiFilters += "arm64-v8a"
        }
    }

    signingConfigs {
        create("release") {
            val ksBase64 = System.getenv("KEYSTORE_BASE64")?.trim()
            if (!ksBase64.isNullOrBlank()) {
                val ksFile = File(layout.buildDirectory.get().asFile, "release.keystore")
                ksFile.parentFile?.mkdirs()
                ksFile.writeBytes(Base64.getDecoder().decode(ksBase64))
                storeFile = ksFile
                storePassword = System.getenv("KEYSTORE_PASSWORD")
                keyAlias = System.getenv("KEY_ALIAS")
                keyPassword = System.getenv("KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
            signingConfig = if (System.getenv("KEYSTORE_BASE64").isNullOrBlank()) {
                signingConfigs.getByName("debug")
            } else {
                signingConfigs.getByName("release")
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
        freeCompilerArgs += listOf("-opt-in=kotlin.RequiresOptIn")
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    packaging {
        jniLibs {
            // Extrai os .so do APK para nativeLibraryDir (necessário para executar o proot).
            useLegacyPackaging = true
        }
    }
    lint {
        abortOnError = false
        disable += listOf("ExpiredTargetSdkVersion", "OldTargetApi", "GradleDependency")
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.10.01")
    implementation(composeBom)

    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")

    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")

    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.3")

    // Downloads com Range/retomada + progresso.
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    // Extração do rootfs preservando permissões, symlinks e hardlinks.
    implementation("org.apache.commons:commons-compress:1.27.1")
    implementation("org.tukaani:xz:1.9")
    // Credenciais do usuário (chave de API, token git) cifradas no dispositivo.
    implementation("androidx.security:security-crypto:1.1.0-alpha06")
    // Custom Tab para o fluxo de login OAuth do ChatGPT.
    implementation("androidx.browser:browser:1.8.0")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.9.0")
}
