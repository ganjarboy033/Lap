pluginManagement {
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

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "NexoraCloud"
include(":app")

val tdlibGeneratedJava = file("third_party/tdlib/example/android/tdlib/java/org/drinkless/tdlib/TdApi.java")
val tdlibLibsDir = file("app/libs")
val hasExternalTdlibArchive = tdlibLibsDir.exists() && tdlibLibsDir.listFiles()?.any {
    it.isFile && (it.name.endsWith(".aar", ignoreCase = true) || it.name.endsWith(".jar", ignoreCase = true))
} == true

if (!tdlibGeneratedJava.isFile && !hasExternalTdlibArchive) {
    include(":tdlib-contract")
}

