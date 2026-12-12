plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "br.com.reisdacacheta"
    compileSdk = 35

    defaultConfig {
        applicationId = "br.com.reisdacacheta"
        minSdk = 24
        targetSdk = 35
        versionCode = 1
        versionName = "0.1.0"
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    // Set with -PSUPABASE_URL=https://project.supabase.co -PSUPABASE_ANON_KEY=...
    // Never place the service_role key in the Android application.
    defaultConfig {
        buildConfigField("String", "SUPABASE_URL", ${JSON.stringify('"${project.findProperty("SUPABASE_URL") ?: ""}"')})
        buildConfigField("String", "SUPABASE_ANON_KEY", ${JSON.stringify('"${project.findProperty("SUPABASE_ANON_KEY") ?: ""}"')})
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2024.12.01"))
    implementation("androidx.activity:activity-compose:1.10.0")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    debugImplementation("androidx.compose.ui:ui-tooling")
    testImplementation("junit:junit:4.13.2")
}
