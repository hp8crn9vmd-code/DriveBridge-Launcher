pluginManagement {
    plugins {
        id("com.android.application") version "9.4.1"
        id("com.android.library") version "9.4.1"
    }
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "DriveBridge-Launcher"
include(":app", ":profile-sdk")

providers.gradleProperty("guestVmLabSource").orNull?.let { source ->
    include(":guest-vm")
    project(":guest-vm").projectDir = file(source)
}
