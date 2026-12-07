plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

val buildNumber = (System.getenv("GITHUB_RUN_NUMBER") ?: "1").toInt()

// App « Tableau Télé » pour Fire TV et Google TV : affiche le tableau reçu de la tablette.
android {
    namespace = "ca.tableauvolley.tv"
    compileSdk = 35

    defaultConfig {
        applicationId = "ca.tableauvolley.tv"
        minSdk = 22
        targetSdk = 35
        versionCode = buildNumber
        versionName = "0.1.$buildNumber"
    }

    signingConfigs {
        create("tableau") {
            storeFile = file("../app/tableau.keystore")
            storePassword = "tableauvolley"
            keyAlias = "tableau"
            keyPassword = "tableauvolley"
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("tableau")
        }
        debug {
            signingConfig = signingConfigs.getByName("tableau")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    lint {
        checkReleaseBuilds = false
        abortOnError = false
    }
    buildFeatures {
        compose = true
    }
}

dependencies {
    implementation(project(":shared"))
    implementation("androidx.activity:activity-compose:1.9.3")
}
