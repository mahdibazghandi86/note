pluginManagement {
    repositories {
        // Direct Maven Central fetch first; the Aliyun mirrors are fallbacks.
        maven { url = uri("https://maven.aliyun.com/repository/public") }
        maven { url = uri("https://maven.aliyun.com/repository/gradle-plugin") }
        maven { url = uri("https://maven.aliyun.com/repository/google") }
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        maven { url = uri("https://maven.aliyun.com/repository/public") }
        maven { url = uri("https://maven.aliyun.com/repository/google") }
        google()
        mavenCentral()
        // sherpa-onnx Android AAR (offline speech recognition, Apache-2.0).
        maven { url = uri("https://jitpack.io") }
    }
}

rootProject.name = "Note"
include(":app")
