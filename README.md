# 出门提醒 v2.0 — Jetpack Compose + Kyant Backdrop 原库重构

**包名** `com.nih.outingreminder` | **versionCode 12 / versionName 2.0.3** | **targetSdk 34 / compileSdk 36 / minSdk 23**

> v2.0.3 诊断版：彻底剥离 Kyant 玻璃（只留半透明卡片），定位小米 11 首帧闪退。启动记录证明死在 setContent 首帧，库源码证实 drawBackdrop 默认还挂 Highlight 的 AGSL 着色器，关 lens 也没用。

> v2.0 是彻底重构：旧原生 XML/Java 工程（`~/workspace/android-outing-reminder/`，v1.7）
> 原样保留作对照与回滚备份；新工程用 Gradle + Kotlin + Jetpack Compose 重写，
> 液态玻璃直接用 Kyant Backdrop 原库（不是自己重写 shader 冒充）。

## 玻璃：Kyant Backdrop 1.0.6（原库）

- 库：`io.github.kyant0:backdrop:1.0.6`（Kyant 官方的 androidx Compose 稳定版，Apache 2.0），
  源码 https://github.com/Kyant0/AndroidLiquidGlass ，分支 kmp。
  2.0.2 是更新的跨平台重写，本工程用 1.0.6：同一套 drawBackdrop/blur/lens/vibrancy
  机制与 API，构建更稳定。
- 用法照抄官方示例（`app/.../catalog/components/`）：
  - 背景层挂 `Modifier.layerBackdrop(backdrop)`（`rememberLayerBackdrop()` 创建），
    玻璃层用 `Modifier.drawBackdrop(backdrop, shape, effects, …)` 采样它。
  - `LiquidButton`：`vibrancy() + blur(2dp) + lens(12dp, 24dp)`，Capsule 形。
  - `LiquidBottomTabs`：`vibrancy() + blur(8dp) + lens(24dp, 24dp)`，Capsule 形；
    选中 pill 用 `rememberCombinedBackdrop + lens(10dp, 14dp, chromaticAberration = true)
    + Highlight.Default + Shadow + InnerShadow`。
  - `LiquidToggle`：track 层 + knob 层，knob 用 combined backdrop + lens。
  - 卡片/弹窗：`vibrancy() + blur(8dp) + lens(16dp, 32dp)`，`RoundedRectangle(28dp)`
    （照抄 `ScrollContainerContent` 的卡片参数）。
- 视觉延续 v1.7 酷安风格：四色光斑底（薄荷绿/淡紫/天空蓝/柔和薄荷，放在 Backdrop
  内容层里让玻璃真正采样/折射）、薄荷绿 `#2ED3A3` → 天空蓝 `#38BDF8` 渐变、
  28dp 大圆角、分类淡彩、深色文字 `#24352D`。
- minSdk 是 23（Android 6.0）：Compose 1.10.3 的 foundation 要求至少 23，21 装不上。
  targetSdk 仍为 34（Android 14）。

## 功能（与 v1.7 一字不差）

清单增删改查/勾选、SharedPreferences JSON 持久化（键与 JSON 结构与 v1.x 完全一致，
覆盖安装后清单不丢）、场景模板（合并+确认+去重）、常用物品快捷添加、分类分组
（未带在前）、重命名（长按/笔）、删除 5 秒撤销、进度环、每日提醒（默认 07:30，
精确闹钟降级）、断开 WiFi 强提醒（10 分钟防抖、空清单/全齐不提醒、震动+响铃+
闪光最长 30 秒、锁屏全屏弹窗可勾选、测试按钮、电池优化入口）、App 内远程更新
（Releases 优先、version.json 兜底、下载带进度、调系统安装器）、底部导航只有
清单/提醒两页、圆形加号嵌在 72dp 底导航正中间。

## 构建

```bash
export JAVA_HOME=/home/hatch/workspace/jdk17
GRADLE_OPTS="-Djava.net.preferIPv4Stack=true" JAVA_OPTS="-Djava.net.preferIPv4Stack=true" \
  ~/workspace/gradle-dist/gradle-8.7/bin/gradle :app:assembleRelease --offline --no-daemon \
  -Dorg.gradle.jvmargs="-Xmx768m -XX:MaxMetaspaceSize=384m -Djava.net.preferIPv4Stack=true"
```

- 工具链：Gradle 8.7 / AGP 8.6.1 / Kotlin 2.3.10 / androidx Compose 1.10.3，
  JDK 17；Android SDK 在 `~/Android/Sdk`（local.properties，不进仓库）。
  依赖用 curl 预先镜像到 `~/workspace/maven-local` 后离线构建（沙箱的 Gradle
  自带下载器走不通出口代理，见 build*.log）。
- 签名：用旧 keystore（`~/workspace/android-outing-reminder/build/release.keystore`，
  同一签名，可覆盖安装 v1.7，数据保留）。签名配置见 `app/build.gradle.kts` 的
  signingConfigs（release keystore 路径与密码与旧工程 build.sh 一致）。
- 注意：本机沙箱会把 Java 的 IPv6 映射 loopback 路由到网关，导致 Gradle 守护进程
  通信失败（`Could not receive a message from the daemon`）。工程已在
  `gradle.properties`（`org.gradle.jvmargs` / `kotlin.daemon.jvm.options` /
  `systemProp.java.net.preferIPv4Stack`）里强制 `-Djava.net.preferIPv4Stack=true`，
  构建命令里也要带，不要删。

## 已知缺口

- 未在真机实测，只做了编译、签名和结构验证；折射在真机上的观感与滚动性能未经实测。
- Release v2.0 需浏览器发布后，App 内更新才能收到 v2.0；v2.0 本身仍需手动装一次。
