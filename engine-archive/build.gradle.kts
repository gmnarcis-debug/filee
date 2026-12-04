plugins {
  id("filee.android.library")
}

android {
  namespace = "com.filee.pro.engine.archive"
}

dependencies {
  implementation(project(":core-common"))
  implementation(project(":core-formats"))
  implementation(project(":core-engine-api"))
  implementation(project(":core-storage"))
  implementation(libs.commons.compress)
  implementation(libs.tukaani.xz)
  implementation(libs.kotlinx.coroutines.android)
}
