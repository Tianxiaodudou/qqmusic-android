// 根构建脚本：只声明插件版本，具体配置在 app/build.gradle.kts。
buildscript {
    repositories {
        google()
        mavenCentral()
    }
    dependencies {
        // AGP 9 的内置 Kotlin 默认 2.2.10，读不了 Kotlin 2.4 编译的库元数据；
        // 这里把 KGP 顶到 2.4.21，让内置 Kotlin 用同一个编译器。
        classpath("org.jetbrains.kotlin:kotlin-gradle-plugin:2.4.21")
    }
}
plugins {
    id("com.android.application") version "9.5.3" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "2.4.21" apply false
}
