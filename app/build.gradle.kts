plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
}

android {
    namespace = "io.github.andrexagris.rachaconta"
    compileSdk { version = release(37) { minorApiLevel = 2 } }

    defaultConfig {
        applicationId = "io.github.andrexagris.rachaconta"
        minSdk = 26
        targetSdk = 37
        versionCode = 6
        versionName = "0.5.0"
    }

    // Assinatura de release: o workflow do GitHub Actions passa o keystore e as senhas por variáveis de ambiente.
    val keystore = System.getenv("RACHACONTA_KEYSTORE")
    signingConfigs {
        if (keystore != null) {
            create("release") {
                storeFile = file(keystore)
                storePassword = System.getenv("RACHACONTA_KEYSTORE_SENHA")
                keyAlias = System.getenv("RACHACONTA_ALIAS")
                keyPassword = System.getenv("RACHACONTA_CHAVE_SENHA")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            if (keystore != null) signingConfig = signingConfigs.getByName("release")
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
    testOptions {
        // Testes de tela sem emulador (Robolectric): precisam dos recursos do app.
        unitTests.isIncludeAndroidResources = true
        unitTests.all {
            it.maxHeapSize = "768m"
            // -Pforks=2 roda duas classes de teste por vez (só com memória sobrando).
            it.maxParallelForks = (project.findProperty("forks") as String?)?.toInt() ?: 1
            // ./gradlew testDebugUnitTest --tests '*FotosTest' -Pfotos=/pasta grava uma imagem de cada tela.
            val fotos = (project.findProperty("fotos") as String?).orEmpty()
            it.inputs.property("fotos", fotos)
            it.systemProperty("fotos", fotos)
            it.systemProperty("robolectric.graphicsMode", "NATIVE")
            it.systemProperty("robolectric.pixelCopyRenderMode", "hardware")
            if (fotos.isNotEmpty()) it.systemProperty("roborazzi.test.record", "true")
        }
    }
    dependenciesInfo {
        // Sem o bloco de dependências assinado pelo Google: o APK fica igual ao que o código gera.
        includeInApk = false
        includeInBundle = false
    }
}

kotlin { jvmToolchain(17) }

// O esquema de cada versão do banco fica em app/schemas: é a base dos testes de migração.
ksp { arg("room.schemaLocation", "$projectDir/schemas") }

dependencies {
    implementation(project(":opendesign"))
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)
    implementation(libs.kotlinx.serialization.json)
    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
    testImplementation(libs.roborazzi)
    testImplementation(libs.roborazzi.compose)
    testImplementation(platform(libs.androidx.compose.bom))
    testImplementation(libs.androidx.compose.ui.test.junit4)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
}
