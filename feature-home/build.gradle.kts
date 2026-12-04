plugins {
  id("filee.android.feature")
}

android {
  namespace = "com.filee.pro.feature.home"
}

dependencies {
  implementation(project(":core-formats"))
}
