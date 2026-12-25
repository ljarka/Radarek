plugins {
    id("convention.android.library")
    alias(libs.plugins.kotlin.compose)
}

android {
    buildFeatures {
        compose = true
    }
}

dependencies {
    testImplementation(libs.junit)
    api(project(":core:model"))
    implementation(project(":core:domain"))

    api(platform(libs.androidx.compose.bom))
    api(libs.androidx.ui)
    api(libs.androidx.material3)
    implementation(libs.androidx.ui.graphics)
    implementation(libs.androidx.ui.tooling.preview)
    api(libs.material.icons.core)
    implementation(libs.androidx.core.ktx)
    implementation(libs.browser)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.maplibre.android)
    debugImplementation(libs.androidx.ui.tooling)
}
