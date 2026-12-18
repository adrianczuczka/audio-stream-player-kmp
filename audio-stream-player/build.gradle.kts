import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.androidKotlinMultiplatformLibrary)
    alias(libs.plugins.mavenPublish)
}

group = "com.adrianczuczka"
version = "0.2.0"

kotlin {
    explicitApi()

    compilerOptions {
        allWarningsAsErrors.set(true)
        freeCompilerArgs.add("-Xexpect-actual-classes")
    }

    android {
        namespace = "com.adrianczuczka.audiostreamplayer"
        compileSdk = libs.versions.android.compileSdk.get().toInt()
        minSdk = libs.versions.android.minSdk.get().toInt()

        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_17)
        }

        withHostTest {}
    }

    iosX64()
    iosArm64()
    iosSimulatorArm64()
    macosX64()
    macosArm64()

    js {
        browser {
            testTask {
                // Headless Chrome is not guaranteed in CI; commonTest + jsTest
                // run on Node via jsNodeTest.
                enabled = false
            }
        }
        nodejs()
    }

    sourceSets {
        commonMain.dependencies {
            api(libs.kotlinx.coroutines.core)
        }
        commonTest.dependencies {
            implementation(libs.kotlin.test)
        }
    }
}

mavenPublishing {
    publishToMavenCentral(automaticRelease = true)
    signAllPublications()

    coordinates("com.adrianczuczka", "audio-stream-player", version.toString())

    pom {
        name.set("audio-stream-player")
        description.set(
            "Low-latency raw PCM streaming audio player for Kotlin Multiplatform " +
                "(Android, iOS, macOS, Web). Feed audio chunks as they arrive from a TTS " +
                "or realtime voice API."
        )
        url.set("https://github.com/adrianczuczka/audio-stream-player-kmp")
        licenses {
            license {
                name.set("MIT License")
                url.set("https://opensource.org/licenses/MIT")
            }
        }
        developers {
            developer {
                id.set("adrianczuczka")
                name.set("Adrian Czuczka")
            }
        }
        scm {
            url.set("https://github.com/adrianczuczka/audio-stream-player-kmp")
        }
    }
}
