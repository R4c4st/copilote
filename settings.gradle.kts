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
rootProject.name = "assistant"
include(":prise", ":cerveau", ":observation", ":executeurs", ":modeles", ":connecteurs", ":organisation", ":voix-locale", ":appli")
