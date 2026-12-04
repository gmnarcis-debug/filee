plugins {
  id("filee.android.library")
}

android {
  namespace = "com.filee.pro.engine.media"
}

dependencies {
  implementation(project(":core-common"))
  implementation(project(":core-formats"))
  implementation(project(":core-engine-api"))
  implementation(project(":core-storage"))
  implementation(libs.androidx.media3.common)
  implementation(libs.androidx.media3.effect)
  implementation(libs.androidx.media3.extractor)
  implementation(libs.androidx.media3.muxer)
  implementation(libs.androidx.media3.transformer)
  implementation(libs.kotlinx.coroutines.android)
}
