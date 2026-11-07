pluginManagement { repositories { google(); mavenCentral(); gradlePluginPortal() } }
dependencyResolutionManagement { repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS); repositories { google(); mavenCentral() } }
rootProject.name = "RAM-IA"
include(":app", ":shared:ram-core:domain", ":shared:ram-core:agent", ":shared:api", ":apps:android:executor")

project(":app").projectDir = file("apps/android")
project(":shared:ram-core:domain").projectDir = file("shared/ram-core/domain")
project(":shared:ram-core:agent").projectDir = file("shared/ram-core/agent")
project(":shared:api").projectDir = file("shared/api")
project(":apps:android:executor").projectDir = file("apps/android/platform/executor")
