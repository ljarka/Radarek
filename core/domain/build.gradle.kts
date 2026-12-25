plugins {
    id("convention.android.library")
}

dependencies {
    api(project(":core:model"))
    testImplementation(libs.junit)
}
