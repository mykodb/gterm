plugins {
    `java-library`
    `maven-publish`
    idea
    id("org.jetbrains.kotlin.jvm") version "2.4.0"
    id("net.neoforged.moddev") version "2.0.148"
}

// 单独 checkout 出去构建时也要能跑：优先读 gradle.properties，缺省用默认值。
// 作为 graft 的子项目时，这些值全部继承自根项目的 gradle.properties。
fun prop(name: String, fallback: String): String =
    providers.gradleProperty(name).orElse(fallback).get()

val modVersion = prop("gtermVersion", "0.1.0")
val modGroupId = prop("modGroupId", "cn.mykodb.graft")
val neoforgeVersion = prop("neoforgeVersion", "26.1.2.122")
val neoforgeVersionRange = prop("neoforgeVersionRange", "[26.1.2,26.2)")
val minecraftVersion = prop("minecraftVersion", "26.1.2")
val minecraftVersionRange = prop("minecraftVersionRange", "[26.1.2,26.2)")
val kffVersion = prop("kffVersion", "6.4.0")
val kffVersionRange = prop("kffVersionRange", "[6.4.0,)")
val jvmVersion = prop("jvmVersion", "25")

version = modVersion
group = modGroupId

base {
    archivesName = "gterm"
}

java.toolchain.languageVersion = JavaLanguageVersion.of(jvmVersion.toInt())

tasks.withType<JavaExec>().configureEach {
    javaLauncher = javaToolchains.launcherFor {
        languageVersion = JavaLanguageVersion.of(jvmVersion.toInt())
    }
}

repositories {
    mavenLocal()
    mavenCentral()
    maven {
        name = "Kotlin for Forge"
        url = uri("https://thedarkcolour.github.io/KotlinForForge/")
    }
}

neoForge {
    version = neoforgeVersion

    // 独立验证时能直接跑客户端/服务端；被 graft 嵌入时这些 run 用不到。
    unitTest {
        enable()
        testedMod.set(provider { mods.getByName("gterm") })
    }

    runs {
        create("client") {
            client()
        }
        create("server") {
            server()
            programArgument("--nogui")
        }
    }

    mods {
        create("gterm") {
            sourceSet(sourceSets.main.get())
        }
    }
}

dependencies {
    implementation("thedarkcolour:kotlinforforge-neoforge:$kffVersion")

    testImplementation("org.junit.jupiter:junit-jupiter:5.11.4")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

tasks.test {
    useJUnitPlatform()
}

// ---------------------------------------------------------------- 终端回归
// 故意只编 terminal + stdlib：证明终端内核不依赖 Minecraft。
val vtScript = layout.projectDirectory.file("tools/vt/run.sh").asFile.absolutePath
val vtExtraArgs = (findProperty("vtArgs") as String?)?.let { listOf(it) } ?: emptyList()

tasks.register<Exec>("vt") {
    group = "verification"
    description = "终端内核回归（规范断言 + 会话样本），只依赖 Kotlin 标准库"
    commandLine(listOf("bash", vtScript) + vtExtraArgs)
}

// ---------------------------------------------------------------- 模组元数据
val generateModMetadata = tasks.register<ProcessResources>("generateModMetadata") {
    group = "build"
    description = "展开 neoforge.mods.toml 模板中的占位符到构建资源目录"
    val replaceProperties = mapOf(
        "minecraftVersion" to minecraftVersion,
        "minecraftVersionRange" to minecraftVersionRange,
        "neoforgeVersion" to neoforgeVersion,
        "neoforgeVersionRange" to neoforgeVersionRange,
        "kffVersionRange" to kffVersionRange,
        "modId" to "gterm",
        "modName" to "GTerm",
        "modLicense" to "MIT",
        "modDescription" to "A standalone, embeddable ANSI terminal for Minecraft mods.",
        "modAuthors" to "mykodb",
        "modVersion" to modVersion,
    )
    inputs.properties(replaceProperties)
    expand(replaceProperties)
    from("src/main/templates")
    into("build/generated/sources/modMetadata")
}

sourceSets.main {
    resources.srcDir(generateModMetadata)
}

neoForge.ideSyncTask(generateModMetadata)

// 单独发布到 gterm 自己的本地 maven，方便别的模组用坐标依赖（而不是源码内嵌）。
publishing {
    publications {
        create<MavenPublication>("mavenJava") {
            from(components["java"])
        }
    }
    repositories {
        maven {
            url = uri("file://$projectDir/repo")
        }
    }
}

tasks.withType<JavaCompile>().configureEach {
    options.encoding = "UTF-8"
}