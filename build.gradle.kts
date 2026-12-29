plugins {
    id("java")
    id("java-gradle-plugin")
    id("maven-publish")
    id("signing")
    id("io.github.gradle-nexus.publish-plugin") version "2.0.0"
}

java {
    withSourcesJar()
    withJavadocJar()
}

group = "io.github.elebras1"
version = System.getenv("GITHUB_REF_NAME")?.removePrefix("v") ?: project.findProperty("version") as String? ?: "0.1-SNAPSHOT"

repositories {
    mavenCentral()
}

val lwjglVersion = "3.4.3"

dependencies {
    implementation("com.github.tommyettinger:libgdx-texturepacker:1.14.0.0")
    implementation("com.badlogicgames.gdx:gdx:1.14.2")
    implementation("com.eclipsesource.minimal-json:minimal-json:0.9.5")
    implementation("org.lwjgl:lwjgl:$lwjglVersion")
    implementation("org.lwjgl:lwjgl-ktx:$lwjglVersion")
    for (platform in listOf("linux", "linux-arm64", "macos", "macos-arm64", "windows", "windows-arm64")) {
        runtimeOnly("org.lwjgl:lwjgl:$lwjglVersion:natives-$platform")
        runtimeOnly("org.lwjgl:lwjgl-ktx:$lwjglVersion:natives-$platform")
    }

    testImplementation(platform("org.junit:junit-bom:5.11.4"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

tasks.test {
    useJUnitPlatform()
}

gradlePlugin {
    plugins {
        create("gdx-skin-weaver") {
            id = "io.github.elebras1.gdx-skin-weaver"
            implementationClass = "io.github.elebras1.gdxskinweaver.GdxSkinWeaver"
        }
    }
}

nexusPublishing {
    repositories {
        sonatype {
            nexusUrl.set(uri("https://ossrh-staging-api.central.sonatype.com/service/local/"))
            snapshotRepositoryUrl.set(uri("https://central.sonatype.com/repository/maven-snapshots/"))
            username.set(System.getenv("OSSRH_USERNAME"))
            password.set(System.getenv("OSSRH_PASSWORD"))
        }
    }
}
publishing {
    publications {
        withType<MavenPublication> {
            pom {
                name.set("GdxSkinWeaver")
                description.set("Gradle plugin that packs libGDX texture atlases and generates skin JSON from asset folders")
                url.set("https://github.com/elebras1/gdx-skin-weaver")
                licenses {
                    license {
                        name.set("Apache License")
                        url.set("https://github.com/elebras1/gdx-skin-weaver/blob/main/LICENSE")
                    }
                }
                developers {
                    developer {
                        id.set("elebras1")
                        name.set("elebras1")
                    }
                }
                scm {
                    connection.set("scm:git:git://github.com/elebras1/gdx-skin-weaver.git")
                    developerConnection.set("scm:git:ssh://github.com/elebras1/gdx-skin-weaver.git")
                    url.set("https://github.com/elebras1/gdx-skin-weaver")
                }
            }
        }
    }
}

configure<SigningExtension> {
    val signingKey = System.getenv("SIGNING_KEY")
    val signingPassword = System.getenv("SIGNING_PASSWORD")
    if (signingKey != null && signingPassword != null) {
        useInMemoryPgpKeys(signingKey, signingPassword)
        sign(publishing.publications)
    }
}

tasks.withType<PublishToMavenRepository>().configureEach {
    dependsOn(tasks.withType<Sign>())
}