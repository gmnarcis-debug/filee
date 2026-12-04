plugins {
  id("filee.kotlin.jvm")
  alias(libs.plugins.kotlin.serialization)
}

dependencies {
  implementation(project(":core-common"))
  api(project(":core-formats"))
  implementation(libs.kotlinx.coroutines.core)
  implementation(libs.kotlinx.serialization.json)
}
