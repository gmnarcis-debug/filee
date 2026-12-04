plugins {
  id("filee.android.feature")
}

android {
  namespace = "com.filee.pro.feature.filepicker"
}

dependencies {
  implementation(project(":core-formats"))
  implementation(project(":core-storage"))
}
