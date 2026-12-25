plugins {
    id("convention.android.library")
    alias(libs.plugins.ksp)
}

ksp {
    // Checked in: every schema change needs a version bump and a migration.
    arg("room.schemaLocation", "$projectDir/schemas")
}

dependencies {
    api(libs.room.runtime)
    api(libs.room.ktx)
    ksp(libs.room.compiler)
}
