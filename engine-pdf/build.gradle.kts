plugins {
  id("filee.android.library")
}

android {
  namespace = "com.filee.pro.engine.pdf"
}

dependencies {
  implementation(project(":core-common"))
  implementation(project(":core-formats"))
  implementation(project(":core-engine-api"))
  implementation(project(":core-storage"))
  implementation(libs.pdfbox.android)
  implementation(libs.kotlinx.coroutines.android)
}
