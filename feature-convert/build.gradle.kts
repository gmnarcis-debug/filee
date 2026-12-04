plugins {
  id("filee.android.feature")
}

android {
  namespace = "com.filee.pro.feature.convert"
}

dependencies {
  implementation(project(":core-formats"))
  implementation(project(":core-engine-api"))
  implementation(project(":core-storage"))
  implementation(project(":core-conversion"))
}
