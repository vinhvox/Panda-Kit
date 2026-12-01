plugins {
    `java-platform`
    `maven-publish`
}

group = providers.gradleProperty("PANDAKIT_GROUP").get()
version = providers.gradleProperty("PANDAKIT_VERSION").get()

val githubRepository = providers.gradleProperty("PANDAKIT_GITHUB_REPOSITORY").get()
val githubUser = providers.environmentVariable("GITHUB_ACTOR").orElse(providers.gradleProperty("gpr.user"))
val githubToken = providers.environmentVariable("GITHUB_TOKEN")
    .orElse(providers.gradleProperty("gpr.token"))
    .orElse(providers.gradleProperty("gpr.key"))

dependencies {
    constraints {
        api(project(":kit-core"))
        api(project(":kit-reminder"))
        api(project(":kit-reminder-compose"))
        api(project(":kit-reminder-testing"))
        api(project(":kit-rate"))
        api(project(":kit-rate-compose"))
        api(project(":kit-rate-testing"))
        api(project(":kit-update"))
        api(project(":kit-update-compose"))
        api(project(":kit-update-testing"))
        api(project(":kit-permission"))
        api(project(":kit-permission-compose"))
        api(project(":kit-permission-testing"))
        api(project(":kit-feedback"))
        api(project(":kit-feedback-compose"))
        api(project(":kit-feedback-testing"))
    }
}

publishing {
    publications {
        register<MavenPublication>("bom") {
            artifactId = project.name
            from(components["javaPlatform"])
            pom {
                name.set("PandaKit BOM")
                description.set("Bill of Materials aligning versions for all Panda Kit Android modules.")
                url.set("https://github.com/$githubRepository")
            }
        }
    }
    repositories {
        maven {
            name = "GitHubPackages"
            url = uri("https://maven.pkg.github.com/$githubRepository")
            credentials {
                username = githubUser.orNull
                password = githubToken.orNull
            }
        }
    }
}
