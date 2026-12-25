plugins {
    id("convention.android.feature")
}

// Common feature dependencies come from the convention plugin (build-logic).
dependencies {
    implementation(project(":core:data"))
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
}
