# 📱 出门提醒 v1.7 — 速览

**包名** `com.nih.outingreminder` | **targetSdk/compileSdk 34** | **minSdk 21** | **versionCode 8**

---

## ✨ v1.7 只改了一件事：酷安风格液态玻璃

- 🌈 背景从单色薄荷光晕改成四团彩色光斑：右上薄荷绿、左上淡紫、左下天空蓝、右下柔和薄荷，主背景改成带蓝调的浅底 `#EFF5FB`
- 🪟 玻璃更通透、更亮：玻璃卡白底约 55%（原来 75%），白色高光描边更亮，底层彩色光斑从玻璃里透出来；弹窗为可读性仍用约 85% 白
- 🎨 强调色从单一薄荷绿扩展为薄荷绿 `#2ED3A3` → 天空蓝 `#38BDF8` 渐变：进度环、FAB、主按钮、分类 chip 选中态都用这组渐变
- 🔵 圆角放大到 24-28dp，标题字重加粗一档；清单图标圆和常用 chip 按分类给淡彩底（薄荷 / 天蓝 / 淡紫 / 浅蓝 / 浅绿）
- ⚠️ **v1.7 还没建 Release**（MCP 没有创建 Release/上传附件的工具），所以 App 内更新收不到 v1.7，**还得手动装一次**
- 📄 `version.json` 已更新：versionCode 8 / versionName 1.7，apkUrl 指向 `releases/download/v1.7/outing-reminder-v1.7.apk`

---

## ✨ v1.6 只改了一件事：FAB 挪到底导航正中间

- 🧭 底部导航改成 **72dp 高的 RelativeLayout**，左右各放一个按钮，中间留出 72dp 空位
- ➕ 56dp 玻璃圆 FAB（白色 + 28sp）用 `layout_centerInParent` 夹在「清单 / 提醒」之间
- 🎯 FAB elevation 10dp 高于导航 8dp，不会被导航盖住；两侧各留 8dp 间隙
- 🧹 因为不再和撤销条同高，v1.5 的 `restoreFab()` 逻辑**已删**，删除时 FAB 保持可见，撤销功能不变
- 🔁 切到提醒页仍隐藏 FAB；点 FAB 仍会弹性缩放 + 打开添加 Bottom Sheet

## 🚀 Release 状态（实话）

- ✅ v1.5 已发布（2026-12-11），远程更新链路已打通
- ⚠️ **v1.6 还没建 Release**（MCP 没有创建 Release/上传附件的工具），所以 App 内更新收不到 v1.6，**还得手动装一次**
- 📄 `version.json` 已更新：versionCode 7 / versionName 1.6，apkUrl 指向 `releases/download/v1.6/outing-reminder-v1.6.apk`

## 📦 功能全景（未变）

| 模块 | 说明 |
|---|---|
| 📝 清单 | 添加/删除/勾选，SharedPreferences JSON 存储，向后兼容 `cat` 字段 |
| 🧩 模板 | 上班/上学/出差/旅行/运动/约会，合并去重前先确认 |
| ✅ 出门检查 | 进度环 + 已带 x/共 y，全勾显示「✓ 可以出门了」 |
| ↩️ 撤销 | 单条删除后 5 秒内可撤销，恢复到原位置 |
| ⏰ 每日提醒 | 默认 07:30，精确闹钟拿不到就降级 setRepeating |
| 📶 WiFi 断开强提醒 | 震动 + 闹钟声 + 闪光 + 全屏弹窗，防误触 10 分钟一次 |
| 🔄 远程更新 | 查 GitHub Releases → 降级 version.json，下载后调系统安装器 |

## 🎨 UI 风格

薄荷绿 `#78C9A5` + Liquid Glass，M3 视觉语言
- API 31+ 真模糊（RenderEffect / `setBackgroundBlurRadius(20)`），API 30- 半透明降级
- 玻璃只用在顶栏 / 进度卡 / 底导航 / FAB / 弹窗，清单主体保持高可读
- ⚠️ 深色模式未完整适配，靠 `forceDarkAllowed=false` 兜底

## 🛠️ 技术栈

- 纯 `android.*` + `org.json`，**无 androidx / Compose / 三方库**
- 单 Activity（Java）+ XML + 两个自定义 View（`RingProgressView`、`FrostedGlowView`）
- 不用 Gradle，`bash build.sh`（javac + d8 + aapt2）手工打包 → `~/workspace/your_files/出门物品提醒.apk`

## 📲 安装

1. APK 传手机 → 允许未知来源 → 安装（同 keystore，可覆盖 v1.5）
2. 提醒页开提醒 + 通知权限
3. WiFi 强提醒：提醒页 → 出门主动提醒 → 开开关 → 先点【测试一下强提醒】试效果

## ⚠️ 已知缺口

- 🔧 v1.6 **未在真机实测**，界面/模糊/闹钟/WiFi 后台触发都需真机验证
- 📵 Android 14 全屏通知是特殊权限，需系统设置里手动允许，否则可能只出普通通知
- 🔋 各厂商省电策略仍可能杀后台服务，断开 WiFi 没提醒先看是否显示「守护运行中」
- 🏷️ 仓库建仓曾被 GitHub 403 拒绝，需浏览器手动创建
