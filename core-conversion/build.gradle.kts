plugins {
  id("filee.android.library")
}

android {
  namespace = "com.filee.pro.core.conversion"
}

dependencies {
  api(project(":core-common"))
  api(project(":core-formats"))
  api(project(":core-engine-api"))
  implementation(project(":core-storage"))
  implementation(project(":core-domain"))
  implementation(libs.androidx.work.runtime.ktx)
  testImplementation(libs.junit)
}
