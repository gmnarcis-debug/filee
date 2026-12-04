plugins {
  id("filee.android.library")
  alias(libs.plugins.kotlin.serialization)
}

android {
  namespace = "com.filee.pro.core.data"
}

dependencies {
  implementation(project(":core-common"))
  implementation(project(":core-formats"))
  implementation(project(":core-engine-api"))
  implementation(project(":core-domain"))
  implementation(project(":core-database"))
  implementation(project(":core-storage"))
  implementation(project(":core-conversion"))
  implementation(libs.androidx.datastore.preferences)
  implementation(libs.kotlinx.coroutines.android)
  implementation(libs.kotlinx.serialization.json)
  testImplementation(libs.androidx.room.runtime)
  testImplementation(libs.androidx.room.ktx)
}
