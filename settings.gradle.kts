pluginManagement {
  includeBuild("build-logic")
  repositories {
    google {
      content {
        includeGroupByRegex("com\\.android.*")
        includeGroupByRegex("com\\.google.*")
        includeGroupByRegex("androidx.*")
      }
    }
    mavenCentral()
    gradlePluginPortal()
  }
}

plugins { id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0" }

dependencyResolutionManagement {
  repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
  repositories {
    google()
    mavenCentral()
  }
}

rootProject.name = "Filee"

include(
  ":app",
  ":core-common",
  ":core-formats",
  ":core-engine-api",
  ":core-domain",
  ":core-storage",
  ":core-database",
  ":core-ui",
  ":core-conversion",
  ":core-data",
  ":engine-image",
  ":engine-pdf",
  ":engine-media",
  ":engine-documents",
  ":engine-archive",
  ":engine-data",
  ":engine-ebook",
  ":engine-cad3d",
  ":feature-home",
  ":feature-file-picker",
  ":feature-convert",
  ":feature-queue",
  ":feature-presets",
  ":feature-history",
  ":feature-engines",
  ":feature-settings"
)
