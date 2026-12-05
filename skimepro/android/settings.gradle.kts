pluginManagement { repositories { google(); mavenCentral(); gradlePluginPortal() } }
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories { google(); mavenCentral() }
}
rootProject.name = "SkimePro"
include(":app")

include(":core-design")
include(":core-domain")
include(":core-data")
include(":feature-stage")
include(":feature-library")
include(":feature-preview")
include(":feature-present")
include(":feature-outputs")
include(":feature-settings")
include(":render-3d")
include(":render-effects")
