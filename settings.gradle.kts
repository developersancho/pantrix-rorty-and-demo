pluginManagement {
    repositories {
        google {
            content {
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
                includeGroupByRegex("androidx.*")
            }
        }
        mavenCentral()
        gradlePluginPortal()
        // Local Pantrix build (`./gradlew publishFusedMavenLocal …` in pantrix-sdk-android): checked
        // first, so a `-local` version resolves from ~/.m2 and a released one falls through to the address below.
        mavenLocal {
            content { includeGroupByRegex("com\\.pantrix.*") }
        }
        // Pantrix SDK + its Gradle plugin. The group filter keeps every
        // other dependency off it.
        maven {
            url = uri("https://maven.pantrixapp.com")
            content { includeGroupByRegex("com\\.pantrix.*") }
        }
    }
}
plugins {
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
        // Local Pantrix build (`./gradlew publishFusedMavenLocal …` in pantrix-sdk-android): checked
        // first, so a `-local` version resolves from ~/.m2 and a released one falls through to the address below.
        mavenLocal {
            content { includeGroupByRegex("com\\.pantrix.*") }
        }
        // Pantrix SDK + its Gradle plugin. The group filter keeps every
        // other dependency off it.
        maven {
            url = uri("https://maven.pantrixapp.com")
            content { includeGroupByRegex("com\\.pantrix.*") }
        }
    }
}

rootProject.name = "pantrix-rorty-and-demo"
include(":app")
