plugins {
    kotlin("jvm") version "2.0.21"
}

sourceSets {
    main { kotlin.setSrcDirs(listOf("../../src/main/kotlin")); kotlin.exclude("**/LecteurFlux.kt") }
    test { kotlin.setSrcDirs(listOf("../../src/test/kotlin")) }
}

dependencies { testImplementation("junit:junit:4.13.2") }

tasks.test {
    systemProperty("java.library.path", System.getenv("VOIX_LIB") ?: file("../../natif/target/release").path)
    testLogging { showStandardStreams = true }
    outputs.upToDateWhen { false }
}
