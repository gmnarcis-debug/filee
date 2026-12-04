plugins {
  id("filee.android.library")
}

android {
  namespace = "com.filee.pro.engine.image"
}

dependencies {
  implementation(project(":core-common"))
  implementation(project(":core-formats"))
  implementation(project(":core-engine-api"))
  implementation(project(":core-storage"))
  implementation(libs.androidx.exifinterface)
  implementation(libs.androidsvg)
  implementation(libs.kotlinx.coroutines.android)
}
