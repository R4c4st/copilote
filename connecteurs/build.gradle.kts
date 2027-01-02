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

// Les tests lisent les fiches livrées par l'application.
tasks.test { inputs.dir("../appli/src/main/assets/connecteurs") }

dependencies {
    implementation(project(":modeles"))
    testImplementation("junit:junit:4.13.2")
}
