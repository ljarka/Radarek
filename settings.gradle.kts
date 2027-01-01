pluginManagement {
    includeBuild("build-logic")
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

rootProject.name = "radarek"
include(":app")
include(":core:model")
include(":core:ui")
include(":core:domain")
include(":core:database")
include(":core:sources")
include(":core:data")
include(":core:testing")
include(":feature:search")
include(":feature:saved")
include(":feature:details")
include(":feature:alerts")
include(":feature:settings")
include(":feature:ideas")
include(":feature:stays")
