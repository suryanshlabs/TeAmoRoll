pluginManagement {
    includeBuild("build-logic")
    repositories {
        google()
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

rootProject.name = "TeAmoRoll"

include(":app")

include(":core:common")
include(":core:diagnostics")
include(":core:model")
include(":core:designsystem")
include(":core:navigation")
include(":core:network")
include(":core:database")
include(":core:datastore")
include(":core:media")
include(":core:downloads")
include(":core:storage")

include(":domain:catalog")
include(":domain:library")
include(":domain:playback")
include(":domain:downloads")
include(":domain:extension")
include(":domain:storage")

include(":data:catalog")
include(":data:library")
include(":data:playback")
include(":data:downloads")
include(":data:storage")
include(":data:extension")

include(":feature:home")
include(":feature:discover")
include(":feature:more")
include(":feature:web")
include(":feature:search")
include(":feature:details")
include(":feature:player")
include(":feature:downloads")
include(":feature:library")
include(":feature:settings")

include(":extensions:core")
