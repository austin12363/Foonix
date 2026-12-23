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
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "Foonix"

include(
    ":app",
    ":core:model",
    ":core:scripting",
    ":core:database",
    ":core:storage",
    ":core:engine",
    ":core:plugins",
    ":feature:layout",
    ":feature:library",
    ":feature:playlist",
    ":feature:player",
    ":feature:visualiser",
    ":feature:converter",
    ":feature:tools",
    ":feature:settings",
)
