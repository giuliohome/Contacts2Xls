plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "com.giulio.contacts2xls"
    // Lo chiede Compose 1.13. Il comportamento sul telefono dipende da targetSdk.
    compileSdk {
        version = release(37) {
            minorApiLevel = 1
        }
    }

    defaultConfig {
        // È il nome dell'app sul Play Store dalla prima versione: cambiarlo ne farebbe un'altra.
        applicationId = "com.giulio.contentprovider"
        minSdk = 26
        // Con 37 leggere tutta la rubrica va dichiarato e motivato nella Play Console: vedi il README.
        //noinspection OldTargetApi
        targetSdk = 36
        versionCode = 22
        versionName = "2.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
        }
    }

    compileOptions {
        // Kotlin segue targetCompatibility.
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    androidResources {
        // La lingua dell'app si può scegliere nelle impostazioni di Android.
        generateLocaleConfig = true
    }

    buildFeatures {
        compose = true
    }
}

dependencies {
    implementation(platform(libs.compose.bom))
    implementation(libs.activity.compose)
    implementation(libs.compose.foundation)
    implementation(libs.compose.material3)
    implementation(libs.compose.ui)
    implementation(libs.core.ktx)
    implementation(libs.core.splashscreen)
    implementation(libs.coroutines.android)
    implementation(libs.jxl) {
        // jxl scrive i suoi avvisi da sé: log4j porterebbe solo codice che va in rete.
        exclude(group = "log4j", module = "log4j")
    }
    implementation(libs.lifecycle.runtime.compose)
    implementation(libs.lifecycle.viewmodel)
    implementation(libs.serialization.json)

    testImplementation(libs.coroutines.test)
    testImplementation(libs.junit)

    androidTestImplementation(libs.androidx.test.rules)
    androidTestImplementation(libs.androidx.test.runner)
}
