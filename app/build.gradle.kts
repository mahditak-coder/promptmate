plugins {
    id("com.android.application")
}

android {
    namespace = "ir.promptmate.app"
    compileSdk = 34

    defaultConfig {
        applicationId = "ir.promptmate.app"
        minSdk = 26
        targetSdk = 34
        versionCode = 6
        versionName = "1.2.0"
    }

    // Signing: CI or a local build can supply its own private key through environment
    // variables (SIGNING_STORE_PASSWORD, SIGNING_KEY_ALIAS, SIGNING_KEY_PASSWORD,
    // SIGNING_KEYSTORE_PATH). Without them the personal self-install key in keys/ is used.
    signingConfigs {
        create("release") {
            val path = System.getenv("SIGNING_KEYSTORE_PATH")
            val storePass = System.getenv("SIGNING_STORE_PASSWORD")
            val alias = System.getenv("SIGNING_KEY_ALIAS")
            val keyPass = System.getenv("SIGNING_KEY_PASSWORD")
            storeFile = rootProject.file(if (!path.isNullOrEmpty()) path else "keys/promptmate.jks")
            storePassword = if (!storePass.isNullOrEmpty()) storePass else "promptmate"
            keyAlias = if (!alias.isNullOrEmpty()) alias else "promptmate"
            keyPassword = if (!keyPass.isNullOrEmpty()) keyPass else "promptmate"
        }
    }

    buildTypes {
        debug {
            isMinifyEnabled = false
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.getByName("release")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    testOptions {
        unitTests.isReturnDefaultValues = true
    }
}

dependencies {
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20231013")
}
