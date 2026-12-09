plugins {
    id("java")
    id("application")
    id("org.springframework.boot") version "3.5.8"
    id("org.openjfx.javafxplugin") version "0.1.0"
}

group = "org.example"
version = "1.0-SNAPSHOT"

repositories {
    mavenCentral()
}

java {
    toolchain {
        languageVersion.set(JavaLanguageVersion.of(21))
    }
}

tasks.withType<JavaCompile>().configureEach {
    options.encoding = "UTF-8"
    options.compilerArgs.add("-parameters")
}

sourceSets {
    main {
        java.srcDirs("src/main/java")
        resources.srcDirs("src/main/resources")
    }
    test {
        java.srcDirs("src/test/java")
    }
}

javafx {
    version = "21.0.2"
    modules = listOf("javafx.controls", "javafx.fxml")
}

application {
    mainClass.set("org.example.Launcher")
    applicationDefaultJvmArgs = listOf("-Dfile.encoding=UTF-8")
}

dependencies {
    implementation(platform("org.springframework.boot:spring-boot-dependencies:3.5.8"))
    implementation("org.springframework.boot:spring-boot-starter-web")
    implementation("org.springframework.boot:spring-boot-starter-validation")
    implementation("com.fasterxml.jackson.core:jackson-databind")

    testImplementation(platform("org.springframework.boot:spring-boot-dependencies:3.5.8"))
    testImplementation("org.springframework.boot:spring-boot-starter-test")
    testImplementation("org.junit.jupiter:junit-jupiter")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

tasks.test {
    useJUnitPlatform()
    defaultCharacterEncoding = "UTF-8"
}
tasks.processResources {
    duplicatesStrategy = DuplicatesStrategy.INCLUDE
}
tasks.named<JavaExec>("run") {
    jvmArgs("-Dfile.encoding=UTF-8")
    doFirst {
        systemProperty("stdout.encoding", "UTF-8")
        systemProperty("stderr.encoding", "UTF-8")
    }

}

tasks.register<JavaExec>("formatBenchmark") {
    group = "verification"
    description = "Сравнение JSON и бинарного формата (размер, время)"
    classpath = sourceSets["main"].runtimeClasspath
    mainClass.set("org.example.serialization.FormatBenchmark")
    jvmArgs("-Dfile.encoding=UTF-8", "-Dstdout.encoding=UTF-8", "-Dstderr.encoding=UTF-8")
}

// Точка входа для bootRun и загрузочного JAR.
springBoot {
    mainClass.set("org.example.ServerApp")
}

// Демонстрации из ЛР2 запускаются отдельно от GUI и сервера.
tasks.register<JavaExec>("concurrencyDemo") {
    group = "verification"
    classpath = sourceSets["main"].runtimeClasspath
    mainClass.set("org.example.structure.ConcurrencyDemo")
    jvmArgs("-Dfile.encoding=UTF-8")
}


tasks.named<JavaExec>("bootRun") {
    mainClass.set("org.example.ServerApp")
    jvmArgs("-Dfile.encoding=UTF-8", "-Dstdout.encoding=UTF-8", "-Dstderr.encoding=UTF-8")
}
tasks.register<JavaExec>("treeBenchmark") {
    group = "verification"
    classpath = sourceSets["main"].runtimeClasspath
    mainClass.set("org.example.structure.Benchmark")
    jvmArgs("-Dfile.encoding=UTF-8")
}

// run — отдельный JavaFX-клиент; bootRun — отдельный Spring Boot сервер.
// Для клиента можно передать --args="--url=http://127.0.0.1:8080".
