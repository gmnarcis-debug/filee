plugins {
  id("filee.android.library")
}

android {
  namespace = "com.filee.pro.core.storage"
}

dependencies {
  implementation(project(":core-common"))
  implementation(project(":core-formats"))
  implementation(project(":core-engine-api"))
  implementation(libs.androidx.core.ktx)
  implementation(libs.androidx.documentfile)
  implementation(libs.kotlinx.coroutines.android)
}
