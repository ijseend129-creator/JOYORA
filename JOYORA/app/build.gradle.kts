plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "nl.joyora.launcher"
    compileSdk = 35

    defaultConfig {
        applicationId = "nl.joyora.launcher"
        minSdk = 26
        targetSdk = 34
        versionCode = (System.getenv("GITHUB_RUN_NUMBER") ?: "1").toInt()
        versionName = "1.0"
    }

    // Vaste sleutel voor eigen gebruik: zo kun je een nieuwe APK over de oude installeren
    // zonder je bibliotheek te verliezen. Gebruik voor de Play Store een eigen, geheime sleutel.
    signingConfigs {
        create("joyora") {
            storeFile = rootProject.file("signing/joyora.jks")
            storePassword = "joyora123"
            keyAlias = "joyora"
            keyPassword = "joyora123"
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("joyora")
        }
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
    }
}

dependencies {
    testImplementation("junit:junit:4.13.2")
}
