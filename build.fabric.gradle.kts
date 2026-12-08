import com.google.protobuf.gradle.id
import net.fabricmc.loom.api.LoomGradleExtensionAPI
import net.fabricmc.loom.task.RemapJarTask

plugins {
    java
    id("net.fabricmc.fabric-loom") apply false
    id("net.fabricmc.fabric-loom-remap") apply false
    id("com.google.protobuf")
    id("com.gradleup.shadow")
}

// Minecraft 26.1+ ships unobfuscated, so it uses the Loom variant without
// remapping. Loom is applied here rather than in plugins {} to pick one, so
// its configurations and tasks are referenced by name below.
val obfuscated = stonecutter.eval(stonecutter.current.version, "<26.1")
apply(plugin = if (obfuscated) "net.fabricmc.fabric-loom-remap" else "net.fabricmc.fabric-loom")
val loom = the<LoomGradleExtensionAPI>()
val modImplementation = if (obfuscated) "modImplementation" else "implementation"

version = "${property("mod.version")}+${stonecutter.current.version}-fabric"
base.archivesName = property("mod.id") as String

val requiredJava = when {
    stonecutter.eval(stonecutter.current.version, ">=26.1") -> JavaVersion.VERSION_25
    stonecutter.eval(stonecutter.current.version, ">=1.20.6") -> JavaVersion.VERSION_21
    stonecutter.eval(stonecutter.current.version, ">=1.18") -> JavaVersion.VERSION_17
    stonecutter.eval(stonecutter.current.version, ">=1.17") -> JavaVersion.VERSION_16
    else -> JavaVersion.VERSION_1_8
}

// Libraries bundled into the mod jar and relocated so they can't conflict
// with copies from other mods. Minecraft already provides guava and gson.
val shade: Configuration = configurations.create("shade") {
    exclude(group = "com.google.guava")
    exclude(group = "com.google.code.gson")
    exclude(group = "com.google.code.findbugs")
    exclude(group = "com.google.errorprone")
    exclude(group = "com.google.j2objc")
    exclude(group = "com.google.android")
    exclude(group = "org.checkerframework")
    exclude(group = "org.codehaus.mojo")
}

repositories {
    mavenCentral()
}

protobuf {
    protoc {
        artifact = "com.google.protobuf:protoc:${property("deps.protoc")}"
    }
    plugins {
        id("grpc") {
            artifact = "io.grpc:protoc-gen-grpc-java:${property("deps.grpc")}"
        }
    }
    generateProtoTasks {
        all().forEach { task ->
            task.plugins {
                id("grpc") { }
            }
        }
    }
}

dependencies {
    modImplementation("net.fabricmc.fabric-api:fabric-api:${property("deps.fabric_api")}")

    fun shadeDep(dep: String) {
        implementation(dep)
        shade(dep)
    }

    shadeDep("com.google.protobuf:protobuf-java:${property("deps.protoc")}")
    shadeDep("io.grpc:grpc-protobuf:${property("deps.grpc")}")
    shadeDep("io.grpc:grpc-stub:${property("deps.grpc")}")
    shadeDep("io.grpc:grpc-okhttp:${property("deps.grpc")}")
    implementation("javax.annotation:javax.annotation-api:1.3.2")

    //protobuf(files("src/main/proto/"))

    "minecraft"("com.mojang:minecraft:${stonecutter.current.version}")
    if (obfuscated) {
        "mappings"(loom.officialMojangMappings())
    }
    modImplementation("net.fabricmc:fabric-loader:${property("deps.fabric_loader")}")
}

loom.apply {
    fabricModJsonPath = rootProject.file("src/main/resources/fabric.mod.json")

    decompilerOptions.named("vineflower") {
        options.put("mark-corresponding-synthetics", "1") // Adds names to lambdas - useful for mixins
    }

    runConfigs.all {
        generateRunConfig = true
        jvmArguments.add("-Dmixin.debug.export=true") // Exports transformed classes for debugging
        runDirectory = rootProject.file("run") // Shares the run directory between versions
    }
}

java {
    withSourcesJar()
    targetCompatibility = requiredJava
    sourceCompatibility = requiredJava
}

tasks {
    processResources {
        inputs.property("id", project.property("mod.id"))
        inputs.property("name", project.property("mod.name"))
        inputs.property("version", project.property("mod.version"))
        inputs.property("minecraft", project.property("mod.mc_dep_fabric"))

        val props = mapOf(
            "id" to project.property("mod.id"),
            "name" to project.property("mod.name"),
            "version" to project.property("mod.version"),
            "minecraft" to project.property("mod.mc_dep_fabric"),
        )

        filesMatching("fabric.mod.json") { expand(props) }

        val mixinJava = "JAVA_${requiredJava.majorVersion}"
        filesMatching("*.mixins.json") { expand("java" to mixinJava) }
    }

    jar {
        archiveClassifier = "dev"
    }

    shadowJar {
        configurations.set(listOf(shade))
        // Without remapping, the shadow jar is the final mod jar.
        archiveClassifier = if (obfuscated) "dev-shadow" else ""

        relocate("io.grpc", "chat.seabird.vendor.io.grpc")
        relocate("io.perfmark", "chat.seabird.vendor.io.perfmark")
        relocate("okio", "chat.seabird.vendor.okio")
        relocate("com.google.protobuf", "chat.seabird.vendor.com.google.protobuf")
        // proto-google-common-protos
        for (pkg in listOf("api", "cloud", "geo", "logging", "longrunning", "rpc", "type")) {
            relocate("com.google.$pkg", "chat.seabird.vendor.com.google.$pkg")
        }

        mergeServiceFiles()
    }

    if (obfuscated) {
        named<RemapJarTask>("remapJar") {
            inputFile = shadowJar.flatMap { it.archiveFile }
        }
    }

    // Builds the version into a shared folder in `build/libs/${mod version}/`
    register<Copy>("buildAndCollect") {
        group = "build"
        val modJar = named<AbstractArchiveTask>(if (obfuscated) "remapJar" else "shadowJar")
        val modSourcesJar = named<AbstractArchiveTask>(if (obfuscated) "remapSourcesJar" else "sourcesJar")
        from(modJar.flatMap { it.archiveFile }, modSourcesJar.flatMap { it.archiveFile })
        into(rootProject.layout.buildDirectory.file("libs/${project.property("mod.version")}"))
        dependsOn("build")
    }
}
