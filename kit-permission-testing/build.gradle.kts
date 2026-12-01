plugins {
    alias(libs.plugins.pandakit.library)
}

android {
    namespace = "com.panda.kit.permission.testing"

    testOptions {
        unitTests.isReturnDefaultValues = true
    }
}

dependencies {
    api(project(":kit-permission"))

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
}
