pluginManagement { repositories { google(); mavenCentral(); gradlePluginPortal() } }
dependencyResolutionManagement { repositories { google(); mavenCentral() } }
rootProject.name = "guard-watch"
include(":app")
include(":fakebrowser")
include(":faketg")
include(":fakereddit")
