plugins {
    id("com.android.library")
    id("org.jetbrains.kotlin.android")
}

// Les bibliothèques natives (`libvoixlocale.so`) ne sont pas versionnées : `natif/construire.sh`
// les fabrique, dans src/main/jniLibs (arm64) et src/debug/jniLibs (x86_64, émulateur seulement).
android {
    namespace = "fr.rc4st.voix"
    compileSdk = 35

    defaultConfig {
        minSdk = 31
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        consumerProguardFiles("consumer-rules.pro")
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    testOptions {
        unitTests {
            all {
                // La bibliothèque fabriquée pour la machine locale, et les fichiers d'essai.
                it.systemProperty("java.library.path", file("natif/target/release").path)
                it.testLogging { showStandardStreams = true }
                for (nom in listOf("VOIX_MODELE", "VOIX_SORTIE")) {
                    it.inputs.property(nom, providers.environmentVariable(nom).orElse(""))
                }
            }
        }
    }
    lint { abortOnError = true }
}

dependencies {
    testImplementation("junit:junit:4.13.2")
    androidTestImplementation("junit:junit:4.13.2")
    androidTestImplementation("androidx.test:runner:1.6.2")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
}
