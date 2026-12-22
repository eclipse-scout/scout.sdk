/*
 * Copyright (c) 2010, 2026 BSI Business Systems Integration AG
 *
 * This program and the accompanying materials are made
 * available under the terms of the Eclipse Public License 2.0
 * which is available at https://www.eclipse.org/legal/epl-2.0/
 *
 * SPDX-License-Identifier: EPL-2.0
 */

import org.jetbrains.intellij.platform.gradle.IntelliJPlatformType
import org.jetbrains.intellij.platform.gradle.TestFrameworkType
import org.jetbrains.intellij.platform.gradle.extensions.intellijPlatform
import org.jetbrains.intellij.platform.gradle.models.ProductRelease
import org.jetbrains.intellij.platform.gradle.tasks.RunIdeTask
import org.jetbrains.intellij.platform.gradle.tasks.VerifyPluginTask
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.dsl.KotlinVersion
import java.time.Clock
import java.time.LocalDateTime.now
import java.time.format.DateTimeFormatter
import java.util.*

val scoutSdkVersion = "15.0.0-SNAPSHOT"
val scoutSdkPluginVersion = "15.0.0.".plus(timestamp())
val scoutRtVersion = projectPropertyOr("org.eclipse.scout.rt_version", "26.2-SNAPSHOT")
val targetJavaVersion = 25

plugins {
    id("java")
    id("maven-publish")

    // See https://github.com/JetBrains/intellij-platform-gradle-plugin
    id("org.jetbrains.intellij.platform") version "2.20.1"

    kotlin("jvm") version "2.4.21"
    id("io.github.rmanibus.maven-settings") version "0.8" // for maven settings
}

group = "org.eclipse.scout.sdk.s2i"
version = scoutSdkVersion

repositories {
    mavenLocal()
    mavenCentral()
    intellijPlatform {
        defaultRepositories()
    }
}

dependencies {
    api("org.eclipse.scout.sdk:org.eclipse.scout.sdk.core.s:$scoutSdkVersion")
    api("org.eclipse.scout.sdk:org.eclipse.scout.sdk.core.java.ecj:$scoutSdkVersion")
    implementation("org.apache.poi:poi-ooxml:6.0.1")
    testImplementation("org.mockito:mockito-core:5.25.0")
    testImplementation(platform("org.junit:junit-bom:6.1.3"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
    testRuntimeOnly("org.junit.vintage:junit-vintage-engine") // runs the JUnit 3/4 based IntelliJ test cases on the JUnit Platform
    testImplementation("junit:junit:4.13.2") // required by the IntelliJ test framework
    testRuntimeOnly("org.eclipse.scout.rt:org.eclipse.scout.rt.client:$scoutRtVersion") {
        // OpenTelemetry conflicts with the version shipped with IJ. Exclude the Scout version to ensure the version is compatible with IJ.
        exclude(group = "io.opentelemetry.semconv", module = "opentelemetry-semconv")
        exclude(group = "io.opentelemetry")
    }
    testImplementation("org.eclipse.scout.sdk:org.eclipse.scout.sdk.core.java.test:$scoutSdkVersion")
    testImplementation("org.eclipse.scout.sdk:org.eclipse.scout.sdk.core.typescript.test:$scoutSdkVersion")

    intellijPlatform {
        intellijIdea("2026.3.2")
//        intellijIdea("271-EAP-SNAPSHOT") { this.useInstaller = false } // EAP
        bundledPlugins(listOf("com.intellij.java", "org.jetbrains.idea.maven", "com.intellij.copyright", "com.intellij.properties", "JavaScript", "JavaScriptDebugger", "com.intellij.structuralSearch"))
        pluginVerifier()
        testFramework(TestFrameworkType.Platform)
        testFramework(TestFrameworkType.Plugin.Java)
    }
}

allprojects {
    java {
        sourceCompatibility = JavaVersion.toVersion(targetJavaVersion)
        targetCompatibility = JavaVersion.toVersion(targetJavaVersion)
    }
}

intellijPlatform {
    pluginConfiguration {
        version = scoutSdkPluginVersion
        ideaVersion {
            sinceBuild = "263"
            untilBuild = provider { null }
        }
    }
    pluginVerification {
        failureLevel = VerifyPluginTask.FailureLevel.ALL
        verificationReportsFormats = VerifyPluginTask.VerificationReportsFormats.ALL
        subsystemsToCheck = VerifyPluginTask.Subsystems.WITHOUT_ANDROID
        ides {
            select {
                types = listOf(IntelliJPlatformType.IntellijIdea)
                channels = listOf(ProductRelease.Channel.RELEASE)
                sinceBuild = "263"
            }
        }
    }
}

kotlin {
    compilerOptions {
        jvmTarget = JvmTarget.fromTarget(targetJavaVersion.toString())
        apiVersion = KotlinVersion.KOTLIN_2_4 // Kotlin stdlib bundled with the IntelliJ version of sinceBuild
        moduleName = project.name // same Kotlin module name as the IDE build
    }
}

tasks {
    withType<JavaCompile>().configureEach {
        sourceCompatibility = targetJavaVersion.toString()
        targetCompatibility = targetJavaVersion.toString()
        options.release.set(targetJavaVersion)
    }

    withType<VerifyPluginTask> {
        // increase memory for plugin verifier fork as the default value is no longer enough
        maxHeapSize = "3g"
    }

    withType<RunIdeTask> {
        maxHeapSize = "5g"
    }

    withType<Test> {
        useJUnitPlatform()
        // see com.intellij.openapi.vfs.newvfs.impl.VfsRootAccess
        // this Property allows AbstractTestCaseWithRunningClasspathModule to access all libraries of the running user classpath
        systemProperty("NO_FS_ROOTS_ACCESS_CHECK", project.findProperty("NO_FS_ROOTS_ACCESS_CHECK") ?: "true")
        systemProperty("file.encoding", "utf-8")
        ignoreFailures = true
    }

    jar {
        from("about.html")
    }
}

publishing {
    publications {
        // add plugin zip to publications so that it is included in the deployed artifacts
        create<MavenPublication>("mavenJava") {
            artifact("${layout.buildDirectory.asFile.get()}/distributions/$group-$version.zip")
            from(components["java"])
        }
    }
}

fun timestamp(): String {
    val now = now(Clock.systemUTC())
    // returned number must be a valid integer (not too big)
    return now.format(DateTimeFormatter.ofPattern("yyDDDHHmm", Locale.US))
}

fun projectPropertyOr(propertyKey: String, defaultValue: String): String {
    val sysProp = System.getProperty(propertyKey)
    if (sysProp is String && sysProp.isNotBlank()) {
        return sysProp.trim()
    }
    val projectProp = project.findProperty(propertyKey)
    if (projectProp is String && projectProp.isNotBlank()) {
        return projectProp.trim()
    }
    return defaultValue
}
