rootProject.name = "Axer"

pluginManagement {
    includeBuild("axer-gradle-plugin")
    repositories {
        google {
            content { 
              	includeGroupByRegex("com\\.android.*")
              	includeGroupByRegex("com\\.google.*")
              	includeGroupByRegex("androidx.*")
              	includeGroupByRegex("android.*")
            }
        }
        gradlePluginPortal()
        mavenCentral()
        mavenLocal()
    }
}

dependencyResolutionManagement {
    repositories {
        google {
            content { 
              	includeGroupByRegex("com\\.android.*")
              	includeGroupByRegex("com\\.google.*")
              	includeGroupByRegex("androidx.*")
              	includeGroupByRegex("android.*")
              	includeGroup("org.chromium.net")
            }
        }
        mavenCentral()
        maven("https://api.mapbox.com/downloads/v2/releases/maven") {
            content { includeGroupByRegex("com\\.mapbox.*") }
        }
        mavenLocal()
    }
}
include(":axer")
include(":axer-no-op")
include(":axer-datastore")
include(":axer-datastore-no-op")
include(":axer-sqldelight")
include(":axer-sqldelight-no-op")
include(":axer-mapbox")
include(":axer-mapbox-no-op")
include(":axer-ios")
include(":sample:sample-core")
include(":sample:sample-lib")
include(":sample:sample-plugin")
include(":axer-remote-debugger")
include(":axer-web")
