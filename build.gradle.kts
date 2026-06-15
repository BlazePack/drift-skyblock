import java.util.Properties

plugins {
    kotlin("jvm") version "2.3.21"
    id("net.fabricmc.fabric-loom-remap") version "1.16-SNAPSHOT"
    id("maven-publish")
}

val modProps = Properties().apply {
    file("mod.properties").inputStream().use { load(it) }
}

val modId: String = modProps.getProperty("id")
val modName: String = modProps.getProperty("name")
val modDescription: String = modProps.getProperty("description")
val modVersion: String = modProps.getProperty("version")
val modGroup: String = modProps.getProperty("group")

version = modVersion
group = modGroup

base {
    archivesName.set(modId)
}

repositories {
    mavenCentral()
    maven {
        name = "covers1624"
        url = uri("https://nexus.covers1624.net/repository/maven-hosted/")
    }
}

loom {
    mods {
        create(modId) {
            sourceSet(sourceSets["main"])
        }
    }

    runs {
        getByName("client") {
            configName = "Minecraft Client (Drift + Microsoft login)"
            // DevLogin: https://github.com/covers1624/DevLogin — first run prints a Microsoft link in the terminal
            mainClass.set("net.covers1624.devlogin.DevLogin")
            programArg("--launch_target")
            programArg("net.fabricmc.loader.impl.launch.knot.KnotClient")
        }
    }
}

dependencies {
    minecraft("com.mojang:minecraft:${property("minecraft_version")}")
    mappings(loom.officialMojangMappings())
    modImplementation("net.fabricmc:fabric-loader:${property("loader_version")}")
    modImplementation("net.fabricmc:fabric-language-kotlin:${property("fabric_kotlin_version")}")
    modImplementation("net.fabricmc.fabric-api:fabric-api:${property("fabric_api_version")}")
    include(implementation("org.xerial:sqlite-jdbc:3.46.1.3")!!)
    // Microsoft login for ./gradlew runClient (dev only — not bundled in release JAR)
    modLocalRuntime("net.covers1624:DevLogin:0.1.0.5")

    testImplementation(kotlin("test"))
    testImplementation("org.junit.jupiter:junit-jupiter:5.10.2")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

tasks.test {
    useJUnitPlatform()
    testLogging {
        events("passed", "failed", "skipped")
        showStandardStreams = false
    }
}

kotlin {
    jvmToolchain(21)
}

tasks.processResources {
    inputs.properties(
        mapOf(
            "version" to modVersion,
            "mod_id" to modId,
            "mod_name" to modName,
            "mod_description" to modDescription,
        ),
    )

    filesMatching("fabric.mod.json") {
        expand(
            mapOf(
                "version" to modVersion,
                "mod_id" to modId,
                "mod_name" to modName,
                "mod_description" to modDescription,
            ),
        )
    }

    from("mod.properties") {
        into(".")
    }
}

tasks.withType<JavaCompile>().configureEach {
    options.release.set(21)
}

java {
    withSourcesJar()
    sourceCompatibility = JavaVersion.VERSION_21
    targetCompatibility = JavaVersion.VERSION_21
}

tasks.jar {
    from("LICENSE") {
        rename { "${it}_${modId}" }
    }
}

// Short aliases: ./gradlew r  (run client)  ·  ./gradlew b  (build)
tasks.register("r") {
    group = "drift"
    description = "Run Minecraft client (alias for runClient)"
    dependsOn("runClient")
}

tasks.register("b") {
    group = "drift"
    description = "Build mod JAR (alias for build)"
    dependsOn("build")
}
