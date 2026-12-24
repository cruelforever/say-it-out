import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "pro.luyc.sayitkb"
    compileSdk = 36

    defaultConfig {
        applicationId = "pro.luyc.sayitkb"
        minSdk = 29
        targetSdk = 36
        // 每次 GitHub Actions 編譯自動遞增，手機才能直接覆蓋更新
        versionCode = ((System.getenv("BUILD_NUMBER") ?: System.getenv("GITHUB_RUN_NUMBER")) ?: "1").toInt()
        versionName = "0.1." + ((System.getenv("BUILD_NUMBER") ?: System.getenv("GITHUB_RUN_NUMBER")) ?: "0")
    }

    buildFeatures { buildConfig = true }

    // 兩個版本：full＝自己下載 APK 安裝；play＝上架 Google Play（沒有外部贊助連結、不顯示側載解鎖說明）
    flavorDimensions += "store"
    productFlavors {
        create("full") {
            dimension = "store"
            buildConfigField("boolean", "IS_PLAY", "false")
            buildConfigField("String", "SPONSOR_URL", "\"${providers.gradleProperty("sponsorUrl").getOrElse("")}\"")
            buildConfigField("String", "SOURCE_URL", "\"${providers.gradleProperty("sourceUrl").getOrElse("")}\"")
        }
        create("play") {
            dimension = "store"
            buildConfigField("boolean", "IS_PLAY", "true")
            buildConfigField("String", "SPONSOR_URL", "\"\"")
            buildConfigField("String", "SOURCE_URL", "\"\"")
        }
    }

    // 固定簽章：每版用同一把鑰匙，更新時不用解除安裝（設定與 API key 才不會不見）。
    // 鑰匙和密碼放在 app/sayitkb.keystore 與 signing.properties，兩個都不能公開。
    // 沒有這兩個檔案時（例如別人下載原始碼自己編譯），改用 Android 的測試簽章。
    val signingFile = rootProject.file("signing.properties")
    val hasKey = signingFile.exists() && file("sayitkb.keystore").exists()
    signingConfigs {
        if (hasKey) create("fixed") {
            val p = Properties().apply { signingFile.inputStream().use { load(it) } }
            storeFile = file("sayitkb.keystore")
            storePassword = p.getProperty("password")
            keyAlias = p.getProperty("alias")
            keyPassword = p.getProperty("password")
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName(if (hasKey) "fixed" else "debug")
        }
        debug {
            signingConfig = signingConfigs.getByName(if (hasKey) "fixed" else "debug")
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
        abortOnError = false
        checkReleaseBuilds = false
    }
}
