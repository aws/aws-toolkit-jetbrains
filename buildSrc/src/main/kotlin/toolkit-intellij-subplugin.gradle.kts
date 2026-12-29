// Copyright 2019 Amazon.com, Inc. or its affiliates. All Rights Reserved.
// SPDX-License-Identifier: Apache-2.0

import org.jetbrains.intellij.platform.gradle.IntelliJPlatformType
import org.jetbrains.intellij.platform.gradle.TestFrameworkType
import org.jetbrains.intellij.platform.gradle.tasks.PrepareSandboxTask
import software.aws.toolkits.gradle.findFolders
import software.aws.toolkits.gradle.intellij.IdeFlavor
import software.aws.toolkits.gradle.intellij.IdeVersions
import software.aws.toolkits.gradle.intellij.sdkBranchNumber
import software.aws.toolkits.gradle.intellij.toolkitIntelliJ

val ideProfile = IdeVersions.ideProfile(project)

plugins {
    id("toolkit-intellij-plugin")
    id("toolkit-kotlin-conventions")
    id("toolkit-testing")
}

// TODO: https://github.com/gradle/gradle/issues/15383
val versionCatalog = extensions.getByType<VersionCatalogsExtension>().named("libs")

// Add our source sets per IDE profile version (i.e. src-211)
sourceSets {
    main {
        java.srcDirs(findFolders(project, "src", ideProfile))
        resources.srcDirs(findFolders(project, "resources", ideProfile))
    }
    test {
        java.srcDirs(findFolders(project, "tst", ideProfile))
        resources.srcDirs(findFolders(project, "tst-resources", ideProfile))
    }
}

configurations {
    runtimeClasspath {
        // IDE provides Kotlin
        exclude(group = "org.jetbrains.kotlin")
        exclude(group = "org.jetbrains.kotlinx")
    }

    configureEach {
        // IDE provides netty
        exclude("io.netty")

        if (name.startsWith("detekt")) {
            return@configureEach
        }

        // Exclude dependencies that ship with iDE
        exclude(group = "org.slf4j")
        if (!name.startsWith("kotlinCompiler") && !name.startsWith("generateModels") && !name.startsWith("rdGen")) {
            // we want kotlinx-coroutines-debug and kotlinx-coroutines-test
            exclude(group = "org.jetbrains.kotlinx", "kotlinx-coroutines-core-jvm")
            exclude(group = "org.jetbrains.kotlinx", "kotlinx-coroutines-core")
        }

        resolutionStrategy.eachDependency {
            if (requested.group == "org.jetbrains.kotlinx" && requested.name.startsWith("kotlinx-coroutines")) {
                useVersion(versionCatalog.findVersion("kotlinCoroutines").get().toString())
                because("resolve kotlinx-coroutines version conflicts in favor of local version catalog")
            }

            if (requested.group == "org.jetbrains.kotlin" && requested.name.startsWith("kotlin")) {
                useVersion(versionCatalog.findVersion("kotlin").get().toString())
                because("resolve kotlin version conflicts in favor of local version catalog")
            }

            // https://nvd.nist.gov/vuln/detail/cve-2022-25647
            if (requested.group == "com.google.code.gson" && requested.name == "gson") {
                useVersion("2.11.0")
                because("CVE-2022-25647 requires Gson >= 2.8.9")
            }

            // 263's test-framework-junit5 auto-registers extensions that call JUnit 6 API
            // (ExtensionContext.Store.computeIfAbsent); with 5.x first on the classpath they fail with NoSuchMethodError
            if (requested.group.startsWith("org.junit") && sdkBranchNumber(ideProfile.community.sdkVersion).let { it != null && it >= 263 }) {
                useVersion(versionCatalog.findVersion("junit6").get().toString())
                because("IntelliJ 2026.3+ test framework requires JUnit 6")
            }
        }
    }
}

// IntelliJ Platform Gradle Plugin 2.18+ loads every bundled plugin in the test IDE. On 262 some of them (e.g. Remote
// Development) need jackson-annotations 2.21 (JsonFormat.Shape.POJO), but tests share one flat classpath where our
// jackson-annotations 2.17.2 comes first. Use the platform's version on test runtime classpaths only; the plugin
// distribution keeps 2.17.2 in its own classloader.
// shortcut: pinned to 262's bundled version; 263 tests pass without it, revisit when jackson is bumped or a profile is added
if (sdkBranchNumber(ideProfile.community.sdkVersion) == 262) {
    configurations.matching { it.name.endsWith("estRuntimeClasspath") }.configureEach {
        resolutionStrategy.eachDependency {
            if (requested.group == "com.fasterxml.jackson.core" && requested.name == "jackson-annotations") {
                useVersion("2.21")
                because("IntelliJ 2026.2 bundled plugins need jackson-annotations 2.21 on the shared test classpath")
            }
        }
    }
}

// From 262 the bundled JSON plugin ships its own networknt json-schema-validator (3.x). WireMock pulls in 1.5.0, which
// comes first on the flat test classpath and breaks the JSON plugin's schema validation (IncompatibleClassChangeError
// on IntelliJSchemaLoader). No test uses WireMock's JSON schema matcher, so drop the old copy from test runtime only.
if (sdkBranchNumber(ideProfile.community.sdkVersion).let { it != null && it >= 262 }) {
    configurations.matching { it.name.endsWith("estRuntimeClasspath") }.configureEach {
        exclude(group = "com.networknt", module = "json-schema-validator")
    }
}

tasks.processResources {
    // needed because both rider and ultimate include plugin-datagrip.xml which we are fine with
    duplicatesStrategy = DuplicatesStrategy.WARN
}

// Plugin 2.8+ strictly resolves bundled plugin/module artifacts. Bundled plugins/modules from the `community`
// profile leak transitively into the ultimate/rider/gateway modules and can't resolve against their SDKs.
// Match amazon-q-jetbrains approach: exclude at configuration time (not afterEvaluate), and blanket-exclude
// all bundledModule artifacts for those modules.
configurations {
    if (project.name.contains("jetbrains-ultimate") || project.name.contains("jetbrains-rider") || project.name.contains("jetbrains-gateway")) {
        listOf("testCompileClasspath", "testRuntimeClasspath", "testFixturesApi").forEach { configName ->
            findByName(configName)?.apply {
                exclude(group = "bundledPlugin", module = "com.intellij.java")
                exclude(group = "bundledPlugin", module = "org.jetbrains.idea.maven")
                exclude(group = "bundledPlugin", module = "com.intellij.gradle")
                exclude(group = "bundledPlugin", module = "com.intellij.properties")
                // jcef became a bundled plugin the community/ultimate profiles depend on (2026.2); it leaks
                // transitively via jetbrains-community testFixtures and can't resolve as IU against the RD/GW SDK
                exclude(group = "bundledPlugin", module = "com.intellij.modules.jcef")
                if (sdkBranchNumber(ideProfile.community.sdkVersion).let { it != null && it >= 263 }) {
                    // 2026.3 serves most of the platform itself (debugger, VCS, remote servers, ...) as
                    // `bundledModule` product modules instead of app.jar, so a blanket exclude strips the platform
                    // off the test classpath. Community and ultimate both resolve against the unified IU SDK from
                    // 2025.3 on, so there are no IC-flavored artifacts left to exclude here.
                    if (project.name.contains("jetbrains-rider")) {
                        // jetbrains-community testFixtures still leak these IU-coordinate modules onto the Rider
                        // test classpath, where they can't resolve against the RD SDK.
                        listOf(
                            "intellij.platform.vcs.impl",
                            "intellij.platform.builtInServer.impl",
                            "intellij.platform.ide.updateChecker",
                        ).forEach { exclude(group = "bundledModule", module = it) }
                    }
                } else if (project.name.contains("jetbrains-rider")) {
                    // Rider needs its own RD-flavored bundled modules (declared in its build.gradle.kts for 2026.2)
                    // on the test classpath, so we can't blanket-exclude the group. Instead drop only the modules
                    // that leak transitively from jetbrains-community/-core and resolve with IU coordinates.
                    listOf(
                        "intellij.platform.collaborationTools",
                        "intellij.platform.collaborationTools.auth",
                        "intellij.platform.collaborationTools.auth.base",
                        "intellij.platform.vcs.dvcs.impl",
                        "intellij.libraries.microba",
                    ).forEach { exclude(group = "bundledModule", module = it) }
                } else {
                    exclude(group = "bundledModule")
                }
            }
        }
    }
}

tasks.processTestResources {
    // TODO how can we remove this
    duplicatesStrategy = DuplicatesStrategy.WARN
}

// Run after the project has been evaluated so that the extension (intellijToolkit) has been configured
intellijPlatform {
    instrumentCode = true
    // Keep per-project sandbox isolation. This project builds multiple IDE profiles (community, ultimate, RD, GW)
    // in one Gradle invocation. The shared sandbox (plugin 2.13+ default) resolves bundled plugins
    // against a single IDE, breaking modules that need other bundled plugins (e.g. com.intellij.database not found
    // when root uses the community profile). Per-project sandbox gives each module its own resolution context.
    sandboxContainer.set(layout.buildDirectory.dir("idea-sandbox"))
}

dependencies {
    intellijPlatform {
        val sdkVersion = toolkitIntelliJ.version().get()

        // annoying resolution issue that we don't want to bother fixing
        if (!project.name.contains("jetbrains-gateway")) {
            // Named helpers (match amazon-q-jetbrains pattern) — interact better with plugin 2.14+
            // auto-inheritance detection than generic create(type, version).
            // IntelliJ IDEA is a single unified distribution since 2025.3 (no separate Community edition).
            when (toolkitIntelliJ.ideFlavor.get()) {
                IdeFlavor.RD -> rider(sdkVersion) { useInstaller.set(false) }
                else -> intellijIdeaUltimate(sdkVersion) { useInstaller.set(false) }
            }
        } else {
            create(IntelliJPlatformType.Gateway, sdkVersion)

            // Gateway 2026.1 product-info.json has layout entries without "classPath".
            // intellij-plugin-structure crashes on these (ProductModuleV2.classPath is non-null).
            // Bug exists on master: https://github.com/JetBrains/intellij-plugin-verifier
            // Force-resolve IDE, patch product-info.json, then let bundledPlugins proceed.
            afterEvaluate {
                configurations.findByName("intellijPlatformDependency")?.resolve()
                software.aws.toolkits.gradle.intellij.ProductInfoPatcher.patchGatewayProductInfo(
                    gradle.gradleUserHomeDir
                )
            }
        }

        bundledPlugins(toolkitIntelliJ.productProfile().map { it.bundledPlugins })
        plugins(toolkitIntelliJ.productProfile().map { it.marketplacePlugins })

        // OAuth modules split in 2025.3+ - must be explicitly bundled
        bundledModule("intellij.platform.collaborationTools")
        bundledModule("intellij.platform.collaborationTools.auth.base")
        bundledModule("intellij.platform.collaborationTools.auth")

        testFramework(TestFrameworkType.Plugin.Java)
        testFramework(TestFrameworkType.Platform)
        testFramework(TestFrameworkType.JUnit5)
    }
}

// https://github.com/JetBrains/intellij-platform-gradle-plugin/issues/1844
tasks.withType<PrepareSandboxTask>().configureEach {
    disabledPlugins.addAll(
        "com.intellij.swagger",
        "org.jetbrains.plugins.kotlin.jupyter",
    )
}

tasks.jar {
    // :plugin-toolkit:jetbrains-community results in: --plugin-toolkit-jetbrains-community-IC-<version>.jar
    archiveBaseName.set(toolkitIntelliJ.ideFlavor.map { "${project.buildTreePath.replace(':', '-')}-$it" })
}

tasks.withType<Test>().configureEach {
    // conflict with Docker logging impl; so bypass service loader
    systemProperty("slf4j.provider", "org.slf4j.jul.JULServiceProvider")

    systemProperty("log.dir", intellijPlatform.sandboxContainer.map { "$it-test/logs" }.get())
    systemProperty("testDataPath", project.rootDir.resolve("testdata").absolutePath)
    val jetbrainsCoreTestResources = project(":plugin-toolkit:jetbrains-core").projectDir.resolve("tst-resources")
    systemProperty("idea.log.config.properties.file", jetbrainsCoreTestResources.resolve("toolkit-test-log.properties"))
    systemProperty("org.gradle.project.ideProfileName", ideProfile.name)

    // IntelliJ Platform Gradle Plugin 2.18+ puts every bundled plugin module on the test classpath. In the 2026.2
    // jetbrains-ultimate test IDE the Java plugin's intellij.java.xml.dom.impl module registers its internal
    // UsedIconsListing action before intellij.java.backend registers the "Internal.Java" group, and the logged error
    // fails most ultimate tests. No ultimate test uses that module, so keep its jar off the test classpath there.
    // shortcut: 262 + ultimate only (261/263 pass with it); drop when 262 leaves the profile list
    if (project.name.contains("jetbrains-ultimate") && sdkBranchNumber(ideProfile.community.sdkVersion) == 262) {
        doFirst {
            val testClasspath = classpath
            // invariantSeparatorsPath: on Windows the path uses backslashes
            classpath = testClasspath.filter { !it.invariantSeparatorsPath.endsWith("plugins/java/lib/modules/intellij.java.xml.dom.impl.jar") }
        }
    }
}

tasks.withType<JavaExec>().configureEach {
    systemProperty("aws.toolkits.enableTelemetry", false)
}
