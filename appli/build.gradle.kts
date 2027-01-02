plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "fr.rc4st.assistant"
    compileSdk = 35

    defaultConfig {
        applicationId = "fr.rc4st.assistant"
        minSdk = 31
        targetSdk = 35
        versionCode = 13
        versionName = "0.10.1"
    }
    buildTypes {
        // Non signée ici : la signature se fait ailleurs.
        release {
            isMinifyEnabled = false
            // -Pminifier : essai des règles R8 du module de voix. La version livrée n'est pas minifiée.
            if (providers.gradleProperty("minifier").isPresent) {
                isMinifyEnabled = true
                proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
            }
        }
    }
    buildFeatures { compose = true }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    testOptions {
        unitTests {
            isIncludeAndroidResources = true
            all { it.systemProperty("roborazzi.test.record", "true") }
        }
    }
    lint { abortOnError = true }
}

dependencies {
    implementation(project(":prise"))
    implementation(project(":cerveau"))
    implementation(project(":executeurs"))
    implementation(project(":observation"))
    implementation(project(":modeles"))
    implementation(project(":connecteurs"))
    implementation(project(":organisation"))
    implementation(project(":voix-locale"))

    val compose = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(compose)
    implementation("androidx.compose.material3:material3")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-ktx:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")

    testImplementation(compose)
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.14.1")
    testImplementation("androidx.compose.ui:ui-test-junit4")
    testImplementation("io.github.takahirom.roborazzi:roborazzi:1.39.0")
    testImplementation("io.github.takahirom.roborazzi:roborazzi-compose:1.39.0")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}

// La fabrication signée lance les tests de l'application : les vérifications des autres modules passent avec.
tasks.matching { it.name == "testDebugUnitTest" }.configureEach { dependsOn(":executeurs:verifier", ":observation:verifier", ":modeles:verifier", ":modeles:test", ":prise:test", ":connecteurs:test", ":organisation:test", ":voix-locale:testDebugUnitTest") }
