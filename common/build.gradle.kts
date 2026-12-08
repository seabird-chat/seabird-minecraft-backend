// Builds the Minecraft-independent seabird library that every version bundles.
import com.google.protobuf.gradle.id

plugins {
    `java-library`
    id("com.google.protobuf")
}

repositories {
    mavenCentral()
}

// The oldest target (1.20.1) runs on Java 17.
tasks.withType<JavaCompile>().configureEach {
    options.release = 17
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
    implementation("com.google.protobuf:protobuf-java:${property("deps.protoc")}")
    implementation("io.grpc:grpc-protobuf:${property("deps.grpc")}")
    implementation("io.grpc:grpc-stub:${property("deps.grpc")}")
    implementation("io.grpc:grpc-okhttp:${property("deps.grpc")}")

    // Annotations used by the generated gRPC code
    compileOnly("javax.annotation:javax.annotation-api:1.3.2")

    // Provided by Minecraft on every target (these are the 1.20.1 versions)
    compileOnly("com.google.code.gson:gson:2.10")
    compileOnly("org.apache.logging.log4j:log4j-api:2.19.0")
}
