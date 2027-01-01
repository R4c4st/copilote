// Les tests JVM du module sans le SDK Android (dont aapt2 n'existe pas pour Linux arm64) :
// pour mesurer la voix sur un processeur arm64 dans Actions.
pluginManagement {
    repositories {
        gradlePluginPortal()
        mavenCentral()
    }
}
dependencyResolutionManagement {
    repositories { mavenCentral() }
}
rootProject.name = "banc"
