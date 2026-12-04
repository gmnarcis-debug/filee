plugins {
  id("filee.android.library")
}

android {
  namespace = "com.filee.pro.engine.data"
}

dependencies {
  implementation(project(":core-common"))
  implementation(project(":core-formats"))
  implementation(project(":core-engine-api"))
  implementation(project(":core-storage"))
  implementation(libs.kotlinx.serialization.json)
  implementation(libs.snakeyaml)
  implementation(libs.kotlinx.coroutines.android)
}
