import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.dsl.KotlinVersion

plugins {
    id("com.android.library")
    `maven-publish`
}

group = providers.gradleProperty("PANDAKIT_GROUP").get()
version = providers.gradleProperty("PANDAKIT_VERSION").get()

val githubRepository = providers.gradleProperty("PANDAKIT_GITHUB_REPOSITORY").get()
val githubUser = providers.environmentVariable("GITHUB_ACTOR").orElse(providers.gradleProperty("gpr.user"))
val githubToken = providers.environmentVariable("GITHUB_TOKEN")
    .orElse(providers.gradleProperty("gpr.token"))
    .orElse(providers.gradleProperty("gpr.key"))

android {
    compileSdk = 36
    defaultConfig {
        minSdk = 24
        consumerProguardFiles("consumer-rules.pro")
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    testOptions {
        unitTests.isReturnDefaultValues = true
    }
    publishing {
        singleVariant("release")
    }
}

kotlin {
    explicitApi()
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
        apiVersion.set(KotlinVersion.KOTLIN_2_1)
        languageVersion.set(KotlinVersion.KOTLIN_2_1)
    }
}

publishing {
    publications {
        register<MavenPublication>("release") {
            artifactId = project.name
            pom {
                name.set("PandaKit ${project.name}")
                description.set("Modular Android SDK toolkit for Panda apps (module ${project.name}).")
                url.set("https://github.com/$githubRepository")
                scm {
                    connection.set("scm:git:git://github.com/$githubRepository.git")
                    developerConnection.set("scm:git:ssh://git@github.com/$githubRepository.git")
                    url.set("https://github.com/$githubRepository")
                }
            }
            afterEvaluate { from(components["release"]) }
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
        val internalMavenUrl = providers.gradleProperty("PANDAKIT_MAVEN_URL").orNull
        if (internalMavenUrl != null) {
            maven {
                name = "internal"
                url = uri(internalMavenUrl)
                credentials(PasswordCredentials::class)
            }
        }
    }
}

tasks.withType<PublishToMavenRepository>().matching { it.repository.name == "GitHubPackages" }.configureEach {
    doFirst {
        check(githubUser.isPresent && githubToken.isPresent) {
            "GitHub Packages needs credentials: set GITHUB_ACTOR and GITHUB_TOKEN (CI), or gpr.user and gpr.token in ~/.gradle/gradle.properties."
        }
    }
}
