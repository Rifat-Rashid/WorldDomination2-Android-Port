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

rootProject.name = "WorldDomination"
include(":app")

val explicitPlayModel = providers.gradleProperty("wd2QwenPlayModel").isPresent
val useLocalPlayModel = providers.gradleProperty("wd2UseLocalPlayModel").getOrElse("false") == "true" &&
    listOf("wd2QwenPackagedModel", "wd2QwenPackagedSha256", "wd2QwenDebugModelSha256", "wd2QwenDebugModelSize")
        .none { providers.gradleProperty(it).isPresent }
val localPlayModel = file("local-models/opponent.gguf")
if (explicitPlayModel || (useLocalPlayModel && localPlayModel.isFile)) {
    include(":qwen_model_pack")
}
