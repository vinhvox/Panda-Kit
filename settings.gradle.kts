pluginManagement {
    includeBuild("build-logic")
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

rootProject.name = "PandaKit"

include(
    ":kit-core",
    ":kit-reminder",
    ":kit-reminder-compose",
    ":kit-reminder-testing",
    ":kit-rate",
    ":kit-rate-compose",
    ":kit-rate-testing",
    ":kit-update",
    ":kit-update-compose",
    ":kit-update-testing",
    ":kit-permission",
    ":kit-permission-compose",
    ":kit-permission-testing",
    ":kit-feedback",
    ":kit-feedback-compose",
    ":kit-feedback-testing",
    ":panda-kit-bom",
    ":sample",
)
