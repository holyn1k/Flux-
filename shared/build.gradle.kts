import com.android.build.api.dsl.KotlinMultiplatformAndroidLibraryTarget
import org.gradle.api.plugins.ExtensionAware
import org.jetbrains.kotlin.gradle.plugin.mpp.apple.XCFramework

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.kotlin.multiplatform.library) apply false
    alias(libs.plugins.kotlin.serialization)
}

val iosOnly = providers.gradleProperty("iosOnly").orNull == "true"

if (!iosOnly) {
    apply(plugin = "com.android.kotlin.multiplatform.library")
}

kotlin {
    if (!iosOnly) {
        (this as ExtensionAware).extensions.configure<KotlinMultiplatformAndroidLibraryTarget>("androidLibrary") {
            namespace = "com.flux.shared"
            compileSdk = 36
            minSdk = 24
            withHostTest {}
        }
    }

    val iosDeviceOnly = providers.gradleProperty("iosDeviceOnly").orNull == "true"
    val xcf = XCFramework("FluxShared")
    val iosTargets = if (iosDeviceOnly) {
        listOf(iosArm64())
    } else {
        listOf(iosArm64(), iosSimulatorArm64())
    }
    iosTargets.forEach { iosTarget ->
        iosTarget.binaries.framework {
            baseName = "FluxShared"
            isStatic = true
            xcf.add(this)
        }
    }

    sourceSets {
        commonMain.dependencies {
            implementation(libs.kotlinx.coroutines.core)
            implementation(libs.kotlinx.serialization.json)
        }
        if (!iosOnly) {
            getByName("androidMain").dependencies {
                implementation(libs.okhttp)
            }
        }
        commonTest.dependencies {
            implementation(kotlin("test"))
            implementation(libs.kotlinx.coroutines.test)
        }
    }
}
