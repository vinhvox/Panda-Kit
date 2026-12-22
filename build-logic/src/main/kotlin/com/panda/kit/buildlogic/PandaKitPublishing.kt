package com.panda.kit.buildlogic

import java.io.StringReader
import java.util.Properties
import org.gradle.api.Action
import org.gradle.api.Project
import org.gradle.api.Task
import org.gradle.api.credentials.PasswordCredentials
import org.gradle.api.provider.Provider
import org.gradle.api.provider.ProviderFactory
import org.gradle.api.publish.PublishingExtension
import org.gradle.api.publish.maven.MavenPublication
import org.gradle.api.publish.maven.tasks.PublishToMavenRepository
import org.gradle.kotlin.dsl.configure
import org.gradle.kotlin.dsl.withType

private class ValidateGitHubCredentialsAction(
    private val username: Provider<String>,
    private val token: Provider<String>,
    private val githubRepository: String,
) : Action<Task> {
    override fun execute(task: Task) {
        val resolvedUser = username.orNull.orEmpty().trim()
        val resolvedToken = token.orNull.orEmpty().trim()
        check(resolvedUser.isNotEmpty() && resolvedToken.isNotEmpty()) {
            val owner = githubRepository.substringBefore('/')
            """
            Missing GitHub Packages credentials for https://maven.pkg.github.com/$githubRepository.
            Provide a GitHub Personal Access Token (classic) with `write:packages` and `read:packages` scopes via ANY of:
              1. local.properties (project root, gitignored):
                   gpr.user=$owner
                   gpr.token=ghp_xxx
              2. ~/.gradle/gradle.properties:
                   gpr.user=$owner
                   gpr.token=ghp_xxx
              3. Environment variables (CI or terminal):
                   export GITHUB_ACTOR=$owner
                   export GITHUB_TOKEN=ghp_xxx   # or GH_TOKEN
            """.trimIndent()
        }
    }
}

private fun ProviderFactory.localPropertiesMap(project: Project): Provider<Map<String, String>> =
    fileContents(project.rootProject.layout.projectDirectory.file("local.properties"))
        .asText
        .map { content ->
            val props = Properties()
            props.load(StringReader(content))
            props.entries.associate { entry ->
                entry.key.toString().trim() to entry.value.toString().trim()
            }
        }
        .orElse(emptyMap())

private fun firstNonBlank(candidates: List<Provider<String>>): Provider<String> =
    candidates.reduce { acc, next ->
        acc.zip(next) { a, b -> a.ifBlank { b } }
    }

internal fun Project.configurePandaKitPublishing() {
    val resolvedGroup = providers.gradleProperty("PANDAKIT_GROUP").get()
    val resolvedVersion = firstNonBlank(
        listOf(
            providers.gradleProperty("versionName").orElse(""),
            providers.environmentVariable("PANDAKIT_VERSION").orElse(""),
            providers.gradleProperty("PANDAKIT_VERSION").orElse("0.1.0"),
        ),
    ).get().trim().removePrefix("v")

    group = resolvedGroup
    version = resolvedVersion

    val githubRepository = firstNonBlank(
        listOf(
            providers.environmentVariable("PANDAKIT_GITHUB_REPOSITORY").orElse(""),
            providers.gradleProperty("PANDAKIT_GITHUB_REPOSITORY"),
        ),
    ).get().trim()
    val defaultOwner = githubRepository.substringBefore('/')
    val localProps = providers.localPropertiesMap(this)

    val resolvedToken = firstNonBlank(
        listOf(
            providers.gradleProperty("gpr.token").orElse(""),
            providers.gradleProperty("gpr.key").orElse(""),
            providers.gradleProperty("github.token").orElse(""),
            localProps.map { it["gpr.token"].orEmpty() },
            localProps.map { it["gpr.key"].orEmpty() },
            localProps.map { it["github.token"].orEmpty() },
            providers.environmentVariable("GPR_TOKEN").orElse(""),
            providers.environmentVariable("GITHUB_TOKEN").orElse(""),
            providers.environmentVariable("GH_TOKEN").orElse(""),
        ),
    )

    val rawUser = firstNonBlank(
        listOf(
            providers.gradleProperty("gpr.user").orElse(""),
            providers.gradleProperty("github.user").orElse(""),
            localProps.map { it["gpr.user"].orEmpty() },
            localProps.map { it["github.user"].orEmpty() },
            providers.environmentVariable("GPR_USER").orElse(""),
            providers.environmentVariable("GITHUB_ACTOR").orElse(""),
            providers.environmentVariable("GITHUB_USER").orElse(""),
        ),
    )

    val resolvedUser = rawUser.zip(resolvedToken) { user, token ->
        when {
            user.isNotBlank() -> user.trim()
            token.isNotBlank() -> defaultOwner
            else -> ""
        }
    }

    extensions.configure<PublishingExtension> {
        publications.withType<MavenPublication>().configureEach {
            pom {
                url.convention("https://github.com/$githubRepository")
                scm {
                    connection.convention("scm:git:git://github.com/$githubRepository.git")
                    developerConnection.convention("scm:git:ssh://git@github.com/$githubRepository.git")
                    url.convention("https://github.com/$githubRepository")
                }
            }
        }

        repositories {
            maven {
                name = "GitHubPackages"
                url = uri("https://maven.pkg.github.com/$githubRepository")
                credentials {
                    username = resolvedUser.get().takeIf { it.isNotBlank() }
                    password = resolvedToken.get().takeIf { it.isNotBlank() }
                }
            }

            val stagingDir = providers.gradleProperty("PANDAKIT_STAGING_DIR").orNull
            if (!stagingDir.isNullOrBlank()) {
                maven {
                    name = "Staging"
                    url = rootProject.layout.projectDirectory.dir(stagingDir).asFile.toURI()
                }
            }

            val internalMavenUrl = providers.gradleProperty("PANDAKIT_MAVEN_URL").orNull
            if (!internalMavenUrl.isNullOrBlank()) {
                maven {
                    name = "internal"
                    url = uri(internalMavenUrl)
                    if (!internalMavenUrl.startsWith("file:")) {
                        credentials(PasswordCredentials::class.java)
                    }
                }
            }
        }
    }

    tasks.withType<PublishToMavenRepository>()
        .matching { it.name.endsWith("ToGitHubPackagesRepository") }
        .configureEach {
            doFirst(ValidateGitHubCredentialsAction(resolvedUser, resolvedToken, githubRepository))
        }
}
