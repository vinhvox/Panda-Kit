plugins {
    alias(libs.plugins.pandakit.library)
}

android {
    namespace = "com.panda.kit.feedback.testing"

    testOptions {
        unitTests.isReturnDefaultValues = true
    }
}

dependencies {
    api(project(":kit-feedback"))
    api(project(":kit-rate-testing"))

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
}
