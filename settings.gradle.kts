pluginManagement {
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

rootProject.name = "MyChat"

include(":apps:android")
include(":core:protocol")
include(":core:crypto")
include(":core:storage")
include(":core:p2p")
include(":services:identity")
