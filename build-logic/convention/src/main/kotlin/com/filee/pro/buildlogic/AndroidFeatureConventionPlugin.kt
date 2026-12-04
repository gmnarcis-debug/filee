package com.filee.pro.buildlogic

import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.kotlin.dsl.dependencies

class AndroidFeatureConventionPlugin : Plugin<Project> {
  override fun apply(target: Project) {
    with(target) {
      pluginManager.apply("filee.android.compose")

      dependencies {
        add("implementation", project(":core-common"))
        add("implementation", project(":core-domain"))
        add("implementation", project(":core-ui"))
      }
    }
  }
}
