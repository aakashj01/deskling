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
        // Google's mirror of Maven Central, used first for test-only artifacts so a
        // rate-limited Central does not break the screenshot tests.
        maven("https://maven-central.storage-download.googleapis.com/maven2/") {
            content {
                includeGroup("org.robolectric")
                includeGroupByRegex("io\\.github\\.takahirom.*")
            }
        }
        mavenCentral()
    }
}
rootProject.name = "Deskling"
include(":app", ":core")
