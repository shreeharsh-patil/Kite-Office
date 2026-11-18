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

rootProject.name = "KiteOffice"

include(
    ":app",
    ":core:common",
    ":core:design",
    ":core:data",
    ":core:storage",
    ":core:document",
    ":engine:office",
    ":engine:pdf",
    ":feature:home",
    ":feature:word",
    ":feature:sheet",
    ":feature:slides",
    ":feature:pdf",
)
