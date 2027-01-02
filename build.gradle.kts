import org.zaproxy.gradle.addon.AddOnStatus

plugins {
    id("java-library")
    alias(libs.plugins.spotless)
    alias(libs.plugins.zaproxy.addon)
    alias(libs.plugins.zaproxy.common)
}

description = "Generate document-ready screenshots for penetration testing reports with automatic redaction, annotations, and light/dark theme export."

zapAddOn {
    addOnName.set("Crimson View")
    addOnStatus.set(AddOnStatus.BETA)

    manifest {
        zapVersion.set("2.17.0")
        author.set("Renico Koen / CrimsonWall")
        url.set("https://github.com/crimsonwall/crimsonview")
        extensions {
            register("com.crimsonwall.crimsonview.ExtensionCrimsonView")
        }
    }
}

repositories {
    mavenCentral()
}

group = "org.zaproxy.addon"

configure<JavaPluginExtension> {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

tasks.withType<JavaCompile>().configureEach {
    options.compilerArgs = options.compilerArgs + "-Xlint:processing"
    options.compilerArgs = options.compilerArgs - "-Werror"
}

dependencies {
    compileOnly("org.zaproxy:zap:2.17.0")
    compileOnly("biz.aQute.bnd:biz.aQute.bnd.annotation:7.2.3")
    compileOnly("com.google.code.findbugs:findbugs-annotations:3.0.1")

    testImplementation("org.zaproxy:zap:2.17.0")
    testImplementation("org.junit.jupiter:junit-jupiter:5.10.2")
    testImplementation("org.mockito:mockito-core:5.14.2")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher:1.10.2")
}

tasks.test {
    useJUnitPlatform()
    // Use a throwaway home. The tests must not change the real ZAP home of the user.
    val zapTestHome = layout.buildDirectory.dir("test-zap-home").get().asFile
    systemProperty("user.home", zapTestHome.absolutePath)
    doFirst { zapTestHome.mkdirs() }
    // AWT reads this property once. Set it before the first test starts.
    systemProperty("java.awt.headless", "true")
}

spotless {
    java {
        clearSteps()
        licenseHeader(
            """
            /*
             * CrimsonView - Document-Ready HTTP Screenshots for ZAP.
             *
             * Renico Koen / Crimson Wall / 2026
             *
             * Licensed under the Apache License, Version 2.0 (the "License");
             * you may not use this file except in compliance with the License.
             * You may obtain a copy of the License at
             *
             *     http://www.apache.org/licenses/LICENSE-2.0
             *
             * Unless required by applicable law or agreed to in writing, software
             * distributed under the License is distributed on an "AS IS" BASIS,
             * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
             * See the License for the specific language governing permissions and
             * limitations under the License.
             */
            """.trimIndent(),
        )
    }
}

// The zaproxy plugin also checks the format of each properties file. Gradle caches and build
// output of each level are not source, for example buildSrc/.gradle in a fresh copy.
spotless {
    format("properties") {
        targetExclude(
            "**/Messages_*_*.properties",
            "**/gradle.properties",
            "**/gradle-wrapper.properties",
            "**/.gradle/**",
            "**/build/**",
        )
    }
}
