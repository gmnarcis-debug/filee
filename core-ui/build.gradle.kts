plugins {
  id("filee.android.compose")
}

android {
  namespace = "com.filee.pro.core.ui"
}

dependencies {
  api(project(":core-common"))
  api(project(":core-formats"))
  implementation(libs.androidx.core.ktx)
}
