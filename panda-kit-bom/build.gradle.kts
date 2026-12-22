plugins {
    `java-platform`
    alias(libs.plugins.pandakit.publishing)
}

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
            }
        }
    }
}
