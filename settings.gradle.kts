// 出门提醒 v2.0 · 彻底重构：Jetpack Compose + Kyant Backdrop 原库
// 实际工具链：Gradle 8.7 / AGP 8.6.1 / Kotlin 2.3.10 / androidx Compose 1.10.3 / Backdrop 1.0.6
pluginManagement {
    repositories {
        // 本机沙箱的 Gradle HTTP 客户端走不通出口代理（见 README.md）：
        // 依赖已用 curl 预先镜像到本地 Maven 仓库，优先用它，缺失时再回落到线上仓库。
        maven { url = uri("file:///home/hatch/workspace/maven-local") }
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        maven { url = uri("file:///home/hatch/workspace/maven-local") }
        google()
        mavenCentral()
    }
}
rootProject.name = "outing-reminder-compose"
include(":app")
