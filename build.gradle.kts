plugins {
    alias(libs.plugins.pandakit.library) apply false
}

val publishedLibraryModules = listOf(
    "kit-core",
    "kit-reminder",
    "kit-reminder-compose",
    "kit-reminder-testing",
    "kit-rate",
    "kit-rate-compose",
    "kit-rate-testing",
    "kit-update",
    "kit-update-compose",
    "kit-update-testing",
    "kit-permission",
    "kit-permission-compose",
    "kit-permission-testing",
    "kit-feedback",
    "kit-feedback-compose",
    "kit-feedback-testing",
)
val allPublishedModules = publishedLibraryModules + "panda-kit-bom"

val testPublishedModules = tasks.register("testPublishedModules") {
    group = "verification"
    description = "Runs unit tests across all Panda Kit library modules."
    dependsOn(publishedLibraryModules.map { ":$it:testDebugUnitTest" })
}

tasks.register("publishRelease") {
    group = "publishing"
    description = "Tests then publishes all Panda Kit artifacts and BOM to GitHub Packages."
    dependsOn(testPublishedModules)
    dependsOn(allPublishedModules.map { ":$it:publishAllPublicationsToGitHubPackagesRepository" })
}

allPublishedModules.forEach { moduleName ->
    project(":$moduleName").tasks.matching { it.name == "publishAllPublicationsToGitHubPackagesRepository" }
        .configureEach { mustRunAfter(testPublishedModules) }
}
