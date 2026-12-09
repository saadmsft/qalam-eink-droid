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

rootProject.name = "qalam-eink-droid"

include(
    ":core-eink",
    ":app-qalam",
    ":app-astrolb",
    ":app-bayan",
    ":app-waraq",
    ":app-kitab",
    ":app-mihrab"
)
