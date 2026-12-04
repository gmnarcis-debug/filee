plugins {
  id("filee.android.library")
  alias(libs.plugins.google.devtools.ksp)
}

android {
  namespace = "com.filee.pro.core.database"
}

dependencies {
  implementation(project(":core-common"))
  api(libs.androidx.room.runtime)
  implementation(libs.androidx.room.ktx)
  implementation(libs.androidx.datastore.preferences)
  "ksp"(libs.androidx.room.compiler)
}
