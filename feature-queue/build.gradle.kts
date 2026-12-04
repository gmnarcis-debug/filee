plugins {
  id("filee.android.feature")
}

android {
  namespace = "com.filee.pro.feature.queue"
}

dependencies {
  implementation(project(":core-formats"))
  implementation(project(":core-storage"))
  implementation(project(":core-conversion"))
}
