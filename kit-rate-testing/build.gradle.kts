plugins {
    alias(libs.plugins.pandakit.library)
}

android {
    namespace = "com.panda.kit.rate.testing"

    testOptions {
        unitTests.isReturnDefaultValues = true
    }
}

dependencies {
    api(project(":kit-rate"))

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
}
