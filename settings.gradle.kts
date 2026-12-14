@file:Suppress("UnstableApiUsage", "AvoidApplyPluginMethod")

apply(from = "properties.gradle.kts")

pluginManagement {
  repositories {
    google()
    // Google's mirror of Maven Central first: Maven Central answers GitHub's runners with 429 Too Many Requests at
    // busy times, and Gradle doesn't fall through to the next repository on that error
    maven(url = "https://maven-central.storage-download.googleapis.com/maven2/")
    mavenCentral()
    maven(url = "https://jitpack.io")
  }
}

dependencyResolutionManagement {
  repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
  repositories {
    google()
    // Google's mirror of Maven Central first: Maven Central answers GitHub's runners with 429 Too Many Requests at
    // busy times, and Gradle doesn't fall through to the next repository on that error
    maven(url = "https://maven-central.storage-download.googleapis.com/maven2/")
    mavenCentral()
    maven(url = "https://jitpack.io")
    if (extra["huawei"] == true) {
      maven(url = "https://developer.huawei.com/repo/")
    }
  }
}

val generateBaselineProfile = providers.gradleProperty("generateBaselineProfile").map {
  it.toBoolean()
}.orElse(false)

rootProject.name = "tgx"
includeBuild("vkryl/annotation") // vkryl's @MadeByLLM marker
if (generateBaselineProfile.get()) {
  include(":baseline-profile")
}
include(
  ":tdlib",
  ":tgcalls",

  ":vkryl:td",
  ":vkryl:android",
  ":vkryl:leveldb",
  ":vkryl:core",

  ":extension:bridge",
  ":extension:${extra["extension"]}",

  ":app"
)