plugins {
    id("org.jetbrains.kotlin.jvm")
}

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}
kotlin {
    compilerOptions.jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
}

// Les vérifications du routeur, à part de ses sources.
val verifications by sourceSets.creating {
    kotlin.srcDir("verifications")
    compileClasspath += sourceSets.main.get().output
    runtimeClasspath += output + compileClasspath
}
configurations[verifications.implementationConfigurationName].extendsFrom(configurations.implementation.get())
kotlin.target.compilations.named("verifications") {
    associateWith(kotlin.target.compilations.getByName("main"))
}

val verifier by tasks.registering(JavaExec::class) {
    classpath = verifications.runtimeClasspath
    mainClass.set("fr.rc4st.assistant.modeles.VerificationsKt")
}
tasks.named("check") { dependsOn(verifier) }

dependencies {
    testImplementation("junit:junit:4.13.2")
}
