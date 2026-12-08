pluginManagement {
    repositories {
        mavenCentral()
        gradlePluginPortal()
        maven("https://maven.fabricmc.net/") { name = "FabricMC" }
        maven("https://maven.neoforged.net/releases/") { name = "NeoForged" }
    }
}

plugins {
    // Stonecutter
    id("dev.kikugie.stonecutter") version "0.10.1"

    // Mod loaders. Minecraft 26.1+ is unobfuscated and uses fabric-loom;
    // older versions need fabric-loom-remap.
    id("net.fabricmc.fabric-loom") version "1.19.7" apply false
    id("net.fabricmc.fabric-loom-remap") version "1.19.7" apply false
    id("net.neoforged.moddev") version "2.0.150" apply false

    // Additional plugins
    id("com.google.protobuf") version "0.9.5" apply false
    id("com.gradleup.shadow") version "9.6.1" apply false
}

stonecutter {
    create(rootProject) {
        mapBuilds { branch, data ->
            val loader = data.project.substringAfterLast('-')
            "build.$loader.gradle.kts"
        }

        version("1.20.1-fabric", "1.20.1")
        version("1.21.1-fabric", "1.21.1")
        version("1.21.1-neoforge", "1.21.1")
        version("26.4-fabric", "26.4")

        vcsVersion = "1.21.1-neoforge"
    }
}

// The seabird side of the mod, shared by every version
include("common")

rootProject.name = "Seabird Minecraft Backend"
