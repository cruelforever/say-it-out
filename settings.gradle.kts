pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "SayItKeyboard"
include(":app")

// 拍商店截圖用的示範畫面（聊天、記事本），只在加上 -PstoreDemo 時編譯，不會進正式 App
if (providers.gradleProperty("storeDemo").isPresent && file("tools/storedemo").exists()) {
    include(":storedemo")
    project(":storedemo").projectDir = file("tools/storedemo")
}
