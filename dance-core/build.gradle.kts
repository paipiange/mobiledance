plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.serialization)
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

dependencies {
    implementation(libs.kotlinx.serialization.json)
    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
}

// Gradle test worker 在 Windows 非 ASCII 项目路径下无法加载测试类
// (ClassNotFoundException)，改用 JUnitCore 直跑（java -cp 方式已验证可行）。
tasks.named<Test>("test") {
    enabled = false
    finalizedBy("testJvm")
}

val testJvm by tasks.registering(JavaExec::class) {
    group = "verification"
    description = "通过 JUnitCore 直跑单元测试（规避非 ASCII 路径 test worker 缺陷）"
    dependsOn(tasks.named("testClasses"))
    classpath = sourceSets["test"].runtimeClasspath
    mainClass.set("org.junit.runner.JUnitCore")
    doFirst {
        val classesDir = layout.buildDirectory.dir("classes/kotlin/test").get().asFile
        val names = classesDir.walkTopDown()
            .filter { it.isFile && it.extension == "class" && !it.name.contains('$') }
            .map { it.relativeTo(classesDir).path.replace(File.separatorChar, '.').removeSuffix(".class") }
            .sorted()
            .toList()
        require(names.isNotEmpty()) { "未找到任何测试类: $classesDir" }
        setArgs(names)
        println("testJvm: 运行 ${names.size} 个测试类")
    }
}

tasks.named("check") {
    dependsOn(testJvm)
}

