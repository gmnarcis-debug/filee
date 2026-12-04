plugins {
  id("filee.android.feature")
}

android {
  namespace = "com.filee.pro.feature.engines"
}

dependencies {
  implementation(project(":core-formats"))
  implementation(project(":core-engine-api"))
}
