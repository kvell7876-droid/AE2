plugins {
    java
    id("net.neoforged.moddev") version "2.0.141"
}

val modId = property("modId") as String
val modVersion = property("modVersion") as String
val minecraftVersion = "1.21.1"

version = "$minecraftVersion-$modVersion"
group = "com.assetsextractor"
base.archivesName = "assetsextractor"

java.toolchain.languageVersion.set(JavaLanguageVersion.of(21))

repositories {
    mavenCentral()
    maven("https://maven.neoforged.net/releases/") { name = "NeoForge" }
}

neoForge {
    version = "21.1.234"

    runs {
        register("client") {
            client()
        }
    }

    mods {
        register(modId) {
            sourceSet(sourceSets.main.get())
        }
    }
}

// No dependencies on the mods whose models are exported: they are read by reflection, so nothing has to be installed to build

tasks.processResources {
    val props = mapOf("version" to modVersion, "mod_id" to modId)
    inputs.properties(props)
    filesMatching("META-INF/neoforge.mods.toml") { expand(props) }
}

tasks.withType<JavaCompile>().configureEach {
    options.encoding = "UTF-8"
    options.release.set(21)
}
