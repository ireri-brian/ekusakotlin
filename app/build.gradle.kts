plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
}

val releaseStoreFilePath = providers.gradleProperty("releaseStoreFile").orNull
    ?: providers.environmentVariable("EKUS_RELEASE_STORE_FILE").orNull
val releaseStorePasswordValue = providers.gradleProperty("releaseStorePassword").orNull
    ?: providers.environmentVariable("EKUS_RELEASE_STORE_PASSWORD").orNull
val releaseKeyAliasValue = providers.gradleProperty("releaseKeyAlias").orNull
    ?: providers.environmentVariable("EKUS_RELEASE_KEY_ALIAS").orNull
val releaseKeyPasswordValue = providers.gradleProperty("releaseKeyPassword").orNull
    ?: providers.environmentVariable("EKUS_RELEASE_KEY_PASSWORD").orNull
val releaseSigningConfigured = listOf(
    releaseStoreFilePath, releaseStorePasswordValue, releaseKeyAliasValue, releaseKeyPasswordValue,
).all { !it.isNullOrBlank() }

if (file("google-services.json").exists()) {
    apply(plugin = "com.google.gms.google-services")
}

android {
    namespace = "org.ekusa.ekusapp"
    compileSdk {
        version = release(37) {
            minorApiLevel = 0
        }
    }

    defaultConfig {
        applicationId = "org.ekusa.ekusapp"
        minSdk = 26
        targetSdk = 37
        versionCode = providers.gradleProperty("appVersionCode").orNull?.toInt() ?: 1
        versionName = providers.gradleProperty("appVersionName").orNull ?: "0.1.0"
        buildConfigField("String", "BUILD_REVISION", "\""+(providers.gradleProperty("buildRevision").orNull ?: "local")+"\"")
        buildConfigField("String", "UPDATE_REPOSITORY", "\""+(providers.gradleProperty("updateRepository").orNull ?: "ireri-brian/ekusakotlin")+"\"")
        buildConfigField("String", "SUPABASE_URL", "\"${providers.gradleProperty("supabaseUrl").orNull ?: ""}\"")
        buildConfigField("String", "SUPABASE_ANON_KEY", "\"${providers.gradleProperty("supabaseAnonKey").orNull ?: ""}\"")
    }

    signingConfigs {
        create("release") {
            if (releaseSigningConfigured) {
                storeFile = file(requireNotNull(releaseStoreFilePath))
                storePassword = requireNotNull(releaseStorePasswordValue)
                keyAlias = requireNotNull(releaseKeyAliasValue)
                keyPassword = requireNotNull(releaseKeyPasswordValue)
            }
        }
    }

    buildTypes {
        getByName("release") {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
            if (releaseSigningConfigured) signingConfig = signingConfigs.getByName("release")
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    packaging { resources.excludes += "/META-INF/{AL2.0,LGPL2.1}" }
}

tasks.configureEach {
    if (name == "assembleRelease" || name == "bundleRelease" || name == "packageRelease") {
        doFirst {
            check(releaseSigningConfigured) {
                "Release signing is not configured. Supply EKUS_RELEASE_STORE_FILE, EKUS_RELEASE_STORE_PASSWORD, EKUS_RELEASE_KEY_ALIAS, and EKUS_RELEASE_KEY_PASSWORD outside the source tree."
            }
        }
    }
}

dependencies {
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    implementation(libs.androidx.datastore)
    implementation(libs.androidx.work)
    implementation(libs.hilt.android)
    implementation(libs.hilt.navigation.compose)
    implementation(libs.coil.compose)
    implementation(libs.coil.network)
    implementation(platform(libs.supabase.bom))
    implementation(platform(libs.firebase.bom))
    implementation(libs.supabase.auth)
    implementation(libs.supabase.postgrest)
    implementation(libs.supabase.realtime)
    implementation(libs.firebase.messaging)
    implementation(libs.ktor.okhttp)
    implementation(libs.serialization.json)
    ksp(libs.hilt.compiler)
    ksp(libs.androidx.room.compiler)
    debugImplementation(libs.androidx.compose.ui.tooling)
}
