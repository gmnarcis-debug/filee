import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.tasks.KotlinCompile

plugins {
  `kotlin-dsl`
}

group = "com.filee.pro.buildlogic"

java {
  sourceCompatibility = JavaVersion.VERSION_17
  targetCompatibility = JavaVersion.VERSION_17
}

tasks.withType<KotlinCompile>().configureEach {
  compilerOptions {
    jvmTarget.set(JvmTarget.JVM_17)
  }
}

dependencies {
  compileOnly(libs.android.gradlePlugin)
  compileOnly(libs.kotlin.gradlePlugin)
  compileOnly(libs.compose.gradlePlugin)
  compileOnly(libs.ksp.gradlePlugin)
}

gradlePlugin {
  plugins {
    register("kotlinJvm") {
      id = "filee.kotlin.jvm"
      implementationClass = "com.filee.pro.buildlogic.KotlinJvmConventionPlugin"
    }
    register("androidLibrary") {
      id = "filee.android.library"
      implementationClass = "com.filee.pro.buildlogic.AndroidLibraryConventionPlugin"
    }
    register("androidCompose") {
      id = "filee.android.compose"
      implementationClass = "com.filee.pro.buildlogic.AndroidComposeConventionPlugin"
    }
    register("androidFeature") {
      id = "filee.android.feature"
      implementationClass = "com.filee.pro.buildlogic.AndroidFeatureConventionPlugin"
    }
  }
}
