pluginManagement { repositories { gradlePluginPortal(); mavenCentral() } }
dependencyResolutionManagement { repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS); repositories { mavenCentral() } }
rootProject.name = "RAM-IA-Desktop"
include(":desktop-ui", ":windows", ":macos", ":linux")
project(":desktop-ui").projectDir = file("../../shared/desktop-ui")
project(":windows").projectDir = file("../windows")
project(":macos").projectDir = file("../macos")
project(":linux").projectDir = file("../linux")
