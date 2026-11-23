import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
    id("com.google.devtools.ksp")
}

val keystorePropertiesFile = rootProject.file("keystore.properties")
val keystoreProperties = Properties().apply {
    if (keystorePropertiesFile.exists()) {
        keystorePropertiesFile.inputStream().use { load(it) }
    }
}

android {
    namespace = "com.aichat.app"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.leobo.honey"
        minSdk = 26
        targetSdk = 36
        versionCode = 1
        versionName = "1.0.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        // Keep native symbol tables in a separate zip so Play can symbolicate
        // crashes and ANRs from the bundled .so files (SQLCipher, graphics-path).
        ndk {
            debugSymbolLevel = "SYMBOL_TABLE"
        }

        buildConfigField("String", "AUTH0_DOMAIN", "\"${providers.gradleProperty("AUTH0_DOMAIN").orNull ?: ""}\"")
        buildConfigField("String", "AUTH0_CLIENT_ID", "\"${providers.gradleProperty("AUTH0_CLIENT_ID").orNull ?: ""}\"")
        buildConfigField("String", "AUTH0_REDIRECT_URI", "\"${providers.gradleProperty("AUTH0_REDIRECT_URI").orNull ?: "com.leobo.honey://oauth"}\"")
        buildConfigField("String", "STRIPE_BACKEND_URL", "\"${providers.gradleProperty("STRIPE_BACKEND_URL").orNull ?: ""}\"")
        buildConfigField("String", "SHOP_MCP_URL", "\"${providers.gradleProperty("SHOP_MCP_URL").orNull ?: ""}\"")
        buildConfigField("String", "SHOP_STOREFRONT_URL", "\"${providers.gradleProperty("SHOP_STOREFRONT_URL").orNull ?: ""}\"")
    }

    signingConfigs {
        // Release signing is supplied out of band through keystore.properties
        // (gitignored). Without it, assembleRelease produces an unsigned APK.
        if (keystorePropertiesFile.exists()) {
            create("release") {
                storeFile = rootProject.file(keystoreProperties.getProperty("storeFile"))
                storePassword = keystoreProperties.getProperty("storePassword")
                keyAlias = keystoreProperties.getProperty("keyAlias")
                keyPassword = keystoreProperties.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
        }
        release {
            signingConfig = signingConfigs.findByName("release")
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    testOptions {
        unitTests.isReturnDefaultValues = true
    }

    lint {
        // Adaptive launcher icons are conventionally kept in mipmap-anydpi-v26.
        disable += "ObsoleteSdkInt"
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
            excludes += "/META-INF/INDEX.LIST"
            excludes += "/META-INF/DEPENDENCIES"
            excludes += "/META-INF/DISCLAIMER"
        }
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
        freeCompilerArgs.addAll(
            "-opt-in=kotlin.RequiresOptIn",
            "-opt-in=androidx.compose.material3.ExperimentalMaterial3Api",
            "-opt-in=androidx.compose.foundation.ExperimentalFoundationApi",
        )
    }
}

// SQLCipher ships the older BC provider; web3j needs the jdk18on provider.
configurations.all {
    exclude(group = "org.bouncycastle", module = "bcprov-jdk15to18")
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
    arg("room.incremental", "true")
}

// PDFBox's Android port pins Bouncy Castle 1.72, which is affected by
// CVE-2024-29857 and CVE-2024-30172 (DoS). Force the fixed 1.78.1 line until
// pdfbox-android ships a newer build.
configurations.all {
    resolutionStrategy {
        force("org.bouncycastle:bcprov-jdk15to18:1.78.1")
        force("org.bouncycastle:bcprov-jdk18on:1.78.1")
        force("org.bouncycastle:bcpkix-jdk15to18:1.78.1")
        force("org.bouncycastle:bcutil-jdk15to18:1.78.1")
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.navigation.compose)

    val composeBom = platform(libs.androidx.compose.bom)
    implementation(composeBom)
    androidTestImplementation(composeBom)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.extended)
    debugImplementation(libs.androidx.compose.ui.tooling)

    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)
    implementation(libs.sqlcipher.android)

    implementation(libs.androidx.security.crypto)
    implementation(libs.androidx.browser)
    implementation(libs.androidx.biometric)

    implementation(libs.okhttp)
    implementation(libs.okhttp.logging)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.lottie.compose)
    implementation(libs.stripe.android)
    implementation(libs.coil.compose)
    implementation(libs.coil.gif)
    implementation(libs.coil.svg)
    implementation(libs.pdfbox.android)
    implementation(libs.web3j.crypto)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.mockwebserver)
}
