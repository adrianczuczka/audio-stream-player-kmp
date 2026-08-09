rootProject.name = "audio-stream-player"

pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositories {
        google()
        mavenCentral()
    }
}

include(":audio-stream-player")
include(":demo-android")
include(":demo-shared")
include(":smoke-test")
include(":smoke-ios")
