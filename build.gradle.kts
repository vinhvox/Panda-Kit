import org.gradle.api.publish.maven.tasks.PublishToMavenRepository

plugins {
    alias(libs.plugins.pandakit.library) apply false
    alias(libs.plugins.pandakit.publishing) apply false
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

val publishToGitHubPackages = tasks.register("publishToGitHubPackages") {
    group = "publishing"
    description = "Publishes all Panda Kit artifacts and BOM directly to GitHub Packages."
    dependsOn(allPublishedModules.map { ":$it:publishAllPublicationsToGitHubPackagesRepository" })
}

tasks.register("publishRelease") {
    group = "publishing"
    description = "Tests then publishes all Panda Kit artifacts and BOM to GitHub Packages."
    dependsOn(testPublishedModules, publishToGitHubPackages)
}

allPublishedModules.forEach { moduleName ->
    project(":$moduleName").tasks.withType<PublishToMavenRepository>().configureEach {
        mustRunAfter(testPublishedModules)
    }
}
