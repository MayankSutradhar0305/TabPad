import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

val keystorePropsFile = rootProject.file("keystore/keystore.properties")
val keystoreProps = Properties().apply {
    if (keystorePropsFile.exists()) {
        keystorePropsFile.inputStream().use { load(it) }
    }
}

android {
    namespace = "com.tabpad.midi"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.tabpad.midi"
        minSdk = 29
        targetSdk = 34
        versionCode = 5
        versionName = "1.0.0"

        ndk {
            abiFilters += listOf("arm64-v8a", "armeabi-v7a", "x86_64")
        }
    }

    signingConfigs {
        create("release") {
            val sf = System.getenv("KEYSTORE_FILE") ?: keystoreProps.getProperty("storeFile") ?: "keystore/tabpad-release.jks"
            val sp = System.getenv("KEYSTORE_PASSWORD") ?: keystoreProps.getProperty("storePassword")
            val ka = System.getenv("KEY_ALIAS") ?: keystoreProps.getProperty("keyAlias") ?: "tabpad_release"
            val kp = System.getenv("KEY_PASSWORD") ?: keystoreProps.getProperty("keyPassword") ?: sp
            val ksFile = file(sf)
            if (ksFile.exists() && sp != null && kp != null) {
                storeFile = ksFile
                storePassword = sp
                keyAlias = ka
                keyPassword = kp
                enableV1Signing = true
                enableV2Signing = true
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            isDebuggable = false
            isJniDebuggable = false
            signingConfig = signingConfigs.getByName("release")
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
        debug {
            isDebuggable = true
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

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }

    testOptions {
        unitTests.isReturnDefaultValues = true
    }
}

dependencies {
    implementation(project(":core"))
    implementation(project(":midi"))

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.kotlinx.coroutines.android)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.ui.tooling.preview)
    debugImplementation(libs.androidx.compose.ui.tooling)

    testImplementation(libs.junit)
}

gradle.taskGraph.whenReady {
    val wantsRelease = allTasks.any {
        it.project == project && (
            it.name == "assembleRelease" ||
            it.name == "bundleRelease" ||
            it.name == "installRelease" ||
            it.name.startsWith("packageRelease") ||
            it.name.startsWith("signRelease") ||
            it.name == "validateSigningRelease"
        )
    }
    if (wantsRelease) {
        val rel = android.signingConfigs.getByName("release")
        if (rel.storeFile == null || !rel.storeFile!!.exists()) {
            throw GradleException(
                "Release signing keystore not configured. Set KEYSTORE_FILE/KEYSTORE_PASSWORD/KEY_ALIAS/KEY_PASSWORD or keystore/keystore.properties."
            )
        }
    }
}
