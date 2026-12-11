pluginManagement {
    repositories {
        // Google's mirror of Maven Central answers CI runners that Maven Central
        // itself rate-limits with HTTP 429. mavenCentral() stays as a fallback.
        maven("https://maven-central.storage-download.googleapis.com/maven2/")
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        maven("https://maven-central.storage-download.googleapis.com/maven2/")
        google()
        mavenCentral()
    }
}

rootProject.name = "ConfusionEngine"
include(":app")
