plugins {
    alias(libs.plugins.pandakit.library)
}

android {
    namespace = "com.panda.kit.update.testing"

    testOptions {
        unitTests.isReturnDefaultValues = true
    }
}

dependencies {
    api(project(":kit-update"))

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
}
