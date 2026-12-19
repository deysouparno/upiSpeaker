pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}
plugins {
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "UpiSpeaker"
include(":core:ui")
include(":core:database")
include(":core:tx-interceptor")
include(":core:ai-categorizer")
include(":feature:qr")
include(":app-speaker")
include(":app-expense")
