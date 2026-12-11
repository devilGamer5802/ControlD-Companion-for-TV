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

rootProject.name = "ControlD-Companion-for-TV"
include(":app")

// Developer-only helper: a minimal WebView browser for testing DNS filtering on the TV emulator.
include(":dns-test-browser")
project(":dns-test-browser").projectDir = file("tools/dns-test-browser")
