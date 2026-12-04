plugins {
  id("filee.android.library")
  alias(libs.plugins.kotlin.serialization)
}

android {
  namespace = "com.filee.pro.core.engine.api"
}

dependencies {
  api(project(":core-common"))
  api(project(":core-formats"))
  implementation(libs.kotlinx.coroutines.core)
  api(libs.kotlinx.serialization.json)
}
