pluginManagement {
    repositories {
        gradlePluginPortal()
        // The plugin portal fails to serve a plugin now and then in CI, the plugins are on Maven Central too
        mavenCentral()
    }
}

// Plugin and dependency downloads fail now and then in CI. Gradle retries them, but only 3 attempts by default.
System.setProperty("org.gradle.internal.repository.max.tentatives", "5")

rootProject.name = "lavadsp"
enableFeaturePreview("TYPESAFE_PROJECT_ACCESSORS")

include(":native-loader")

dependencyResolutionManagement {
    repositoriesMode = RepositoriesMode.FAIL_ON_PROJECT_REPOS
    repositories {
        mavenCentral()
        // Releases from before the move to dev.lavalink.lavadsp, whose natives builds without natives built by CI bundle
        maven("https://maven.lavalink.dev/releases") {
            name = "lavalinkReleases"
            content {
                includeModule("dev.arbjerg", "lavadsp")
                includeModule("dev.arbjerg", "native-loader")
            }
        }
    }
}
