# 出门物品提醒（Android 14 / API 34）

包名：`com.nih.outingreminder`　应用名：出门物品提醒
targetSdk 34 / compileSdk 34 / minSdk 21，目标平台 Android 14，旧机（API 21+）仍可安装。
当前版本：**v1.6（versionCode 7）**，设计方案见 `~/workspace/your_files/出门提醒-UI设计方案.md`（文末 v1.6 附录）。

## v1.6 改动：圆形加号改到底部导航正中间

只改 FAB 位置，不改功能和样式：

- FAB（`btn_add_fab`，56dp 圆形、玻璃 `fab_bg`、白色 + 号 28sp）
  从“导航上方底部中间”改到“嵌在导航正中间”：底导航改成 72dp 高的
  `RelativeLayout`，左右两个导航按钮各占一侧、中间留 72dp 空位，FAB
  `layout_centerInParent`，垂直与导航居中对齐，夹在“清单”和“提醒”之间；
  FAB elevation 10dp，高于导航的 8dp，不被导航底色盖住；两侧各留 8dp 间隙，
  不挤、不挡。导航按钮仍是“清单 / 提醒”，各 48dp 高、选中态不变。
- 撤销条冲突处理跟着改：撤销条在导航上方（marginBottom 104dp），导航顶边在
  88dp 处，FAB 在导航内（距底 24–80dp），两者不再同一高度，所以 v1.5 那套
  “删除时收起 FAB、消失后再恢复”的 `restoreFab()` 逻辑已删掉——删除时 FAB
  保持可见，删除撤销功能本身不变（5 秒内点“撤销”恢复）。
- 页面切换逻辑不变：清单页显示 FAB，提醒页隐藏 FAB、导航仍显示。
  点 FAB 的行为不变：轻微弹性缩放 + 打开添加物品 Bottom Sheet。
- **Release 说明**：Release v1.5 已于 2026-12-11 发布
  （https://github.com/AIGC66/outing-reminder/releases/tag/v1.5，
  附件 outing-reminder-v1.5.apk），远程更新链路已打通；
  但 MCP 没有创建 Release / 上传附件的工具，所以 Release v1.6 还没建，
  App 内更新要等 Release v1.6 发布后才能收到 v1.6，v1.6 本身仍需手动装一次。
  仓库根目录 `version.json` 已更新为 versionCode 7 / versionName 1.6，
  apkUrl 指向 `releases/download/v1.6/outing-reminder-v1.6.apk`（英文文件名，
  中文名在 GitHub 网页上传会被改成 default.apk）。

## v1.5 改动：圆形加号改到底部中间

只改 FAB 位置，不改功能和样式：

- FAB（`btn_add_fab`，56dp 圆形、玻璃 `fab_bg`、白色 + 号 28sp、elevation 6dp）
  从右下角（`bottom|end`，marginEnd 16dp）改到屏幕底部正中间
  （`bottom|center_horizontal`，去掉 marginEnd），marginBottom 96dp 不变，
  仍悬于 64dp 高的悬浮玻璃底导航之上，不遮住底导航的“清单 / 提醒”两个按钮，
  也不遮住清单内容（内容区底部 padding 112dp）。
- 撤销条冲突处理：FAB 移到中间后与删除撤销条同一高度（撤销条 marginBottom 104dp），
  撤销条出现时会先收起 FAB，优先保证撤销条（文字 + “撤销”按钮）完整可见、可点；
  撤销条 5 秒消失或点“撤销”后，按当前页面恢复 FAB（仅清单页显示）。
  点 FAB 的行为不变：轻微弹性缩放 + 打开添加物品 Bottom Sheet。
- **Release 说明**：仓库与 Release v1.4 已于 2026-12-11 建好并发布
  （https://github.com/AIGC66/outing-reminder/releases/tag/v1.4，
  附件 outing-reminder-v1.4.apk），远程更新链路已打通；
  但 MCP 没有创建 Release / 上传附件的工具，所以 Release v1.5 还没建，
  App 内更新要等 Release v1.5 发布后才能收到 v1.5，v1.5 本身仍需手动装一次。
  仓库根目录 `version.json` 已更新为 versionCode 6 / versionName 1.5，
  apkUrl 指向 `releases/download/v1.5/outing-reminder-v1.5.apk`（英文文件名，
  中文名在 GitHub 网页上传会被改成 default.apk）。

## v1.4 新功能：远程更新（不用再手动传 APK）

中心思想：App 自己去公开仓库查新版，有新版就下载、调起系统安装器安装。

- **更新源**：公开仓库 https://github.com/AIGC66/outing-reminder
  （⚠️ 仓库创建被 GitHub 拒绝：MCP 的 `create_repository` 返回 403
  “Resource not accessible by integration”，App 集成无权以账号名义建仓库；
  仓库需在浏览器里手动创建，见下文“远程更新的缺口”）。
- **检查逻辑**（`UpdateChecker`，纯原生 + org.json，无第三方库）：
  1. 优先查 GitHub Releases 最新版
     `https://api.github.com/repos/AIGC66/outing-reminder/releases/latest`，
     取 tag_name（如 v1.4）、assets 里 .apk 附件的 browser_download_url、body 当更新内容，
     按 versionName 比较新旧。
  2. 没有 Release（首次会 404）时降级查仓库根目录 `version.json`
     `https://raw.githubusercontent.com/AIGC66/outing-reminder/main/version.json`
     `{"versionCode":5,"versionName":"1.4","apkUrl":"...","changelog":"..."}`，
     按 versionCode 比较新旧。
  3. 都查不到 / 无网络：友好提示“检查失败，请检查网络后稍后再试”，不崩溃、不反复弹窗。
- **检查频率**：打开 App 时每天自动检查一次（24 小时间隔，静默失败只改一行小字，
  不弹 Toast）；提醒页底部“关于与更新”区可随时手动点【检查更新】。
- **有新版**：玻璃 Bottom Sheet 显示新版本号 + 更新内容，【立即更新】/【稍后再说】。
- **下载安装**：HttpURLConnection 下载 APK 到 `getExternalFilesDir("updates")`，
  玻璃 Bottom Sheet 显示进度条 + 百分比，可取消；下载完用 ACTION_VIEW +
  自定义 `ApkFileProvider`（authority `com.nih.outingreminder.fileprovider`，
  只服务 updates/ 目录）调起系统安装器，由用户自己点“安装”，首次提示允许“安装未知应用”。
  不做静默安装（普通应用没权限）。
  注意：androidx 的 FileProvider 不可用（项目无 androidx 依赖），所以用框架
  ContentProvider 自写了一个最小实现，authority 与约定一致。
- **权限**：新增 INTERNET（查新版 + 下载）、REQUEST_INSTALL_PACKAGES（调起安装器）。
  除远程更新外，本应用仍不联网、不上传任何数据。
- **远程更新的缺口（实话）**：MCP 没有创建 Release / 上传附件的工具，且建仓库也被
  403 拒绝，所以截至 v1.4，仓库和 Release 都还没有真正建立。App 首次检查会走
  version.json 降级路径并提示检查失败/已是最新。要真正打通，需要：
  1. 在浏览器里打开 https://github.com/new 建公开仓库 outing-reminder；
  2. 把 `~/workspace/android-outing-reminder/` 的文本源码推上去（含根目录 version.json）；
  3. 在仓库里建 Release v1.4 并上传 `出门物品提醒.apk` 作为附件。
  完成这三步后，手机上的 v1.4 打开 App 点“检查更新”就能收到 v1.4 之后的版本；
  v1.4 本身仍需手动装一次（它是第一个带更新功能的版本）。

## v1.3 新功能：断开 WiFi 主动提醒

中心思想：断开 WiFi 大概率是要出门了，立刻用震动 + 响铃 + 闪光 + 全屏弹窗
强提醒用户检查有没有忘带东西。

- **触发**：`WifiWatchService` 前台服务 + `ConnectivityManager.NetworkCallback`
  监听 WiFi 变化（不用已废弃的 CONNECTIVITY_CHANGE 广播）。开关打开时启动服务，
  关闭时停掉；重启后由 BootReceiver 在开关开着时恢复服务。应用退到后台、被划掉后
  服务仍在跑，照常能触发。
- **防误触**：只在“曾经连上 WiFi、然后断开”时触发（开机未连、WiFi 本来就关着不触发）；
  10 分钟内只触发一次（防 WiFi 抖动反复响）；清单为空或全部已带齐时不触发。
- **家里 WiFi 识别**：开启时若能读到当前 SSID 就存为“家里 WiFi”，只在断开这个 SSID
  时触发；读不到 SSID（没给定位权限）时降级为断开任意 WiFi 都触发，提醒页如实显示
  当前模式。读 SSID 需要定位权限，是可选的，不给也能用。
- **强提醒三件套**（`AlertPlayer`，触发后同时做，直到用户点掉为止）：
  震动长 pattern 循环；闹钟声（默认闹钟铃声，走 STREAM_ALARM 闹钟通道，循环播放）；
  手电筒闪烁（亮 500ms / 灭 500ms，最长 30 秒）。无闪光灯或没给相机权限时跳过闪光，
  其余两项照常，不崩溃。
- **强弹窗**（`WifiAlertActivity` 全屏 Activity）：全屏通知 fullScreenIntent +
  直接启动 Activity 双通道；锁屏可亮屏弹出（setShowWhenLocked / setTurnScreenOn，
  FLAG_KEEP_SCREEN_ON）。大字“出门前检查一下！”、副标题“WiFi 已断开，你可能要出门了”、
  “还差 X 样没带”，下面列出未带物品（带勾选框，点一下直接勾选为已带，实时更新还差数，
  写回 SharedPreferences，主界面同步变）；两个大按钮【都带齐了，知道了】（停三件套并关闭）
  和【查看清单】（停三件套并打开主界面清单页）；小字“稍后可在提醒页关闭此功能”。
  在弹窗里把未带项都勾完后，自动变成“✓ 全部带齐，可以出门了”并停掉响铃/震动/闪光。
- **设置入口**：提醒页新增一节“出门主动提醒（断开 WiFi）”——开关、说明文案、当前状态
  （守护运行中/已关闭、当前 WiFi、家里 WiFi、最近一次触发时间、当前模式）、
  权限说明行（通知、相机闪光、定位识别家里 WiFi，可不给）、【测试一下强提醒】按钮
  （不拔 WiFi 也能触发一次完整强提醒，点“知道了”可停掉）、跳系统电池优化设置入口。
- **权限**（Manifest 按需声明）：ACCESS_NETWORK_STATE、ACCESS_WIFI_STATE、VIBRATE、
  FLASHLIGHT、CAMERA（闪光用）、ACCESS_FINE_LOCATION（可选）、POST_NOTIFICATIONS（已有）、
  USE_FULL_SCREEN_INTENT、FOREGROUND_SERVICE + FOREGROUND_SERVICE_SPECIAL_USE、
  RECEIVE_BOOT_COMPLETED（已有）。相机/定位/通知拒绝时降级运行，不崩溃。
  相机、定位、WiFi 硬件均标 `android:required="false"`，缺硬件也不影响安装。
- **后台限制（实话）**：前台服务 + 常驻通知能提高存活率，但各品牌 Android 14 手机的
  省电策略仍可能在后台杀掉服务；提醒页有状态显示和电池优化入口，断开 WiFi 没提醒时
  先看是不是显示“守护运行中”。全屏通知（USE_FULL_SCREEN_INTENT）在 Android 14 上是
  特殊权限，需用户在系统设置里允许，否则只出普通通知、Activity 可能弹不出来；
  锁屏弹窗与后台启动也受厂商限制，实际效果需在真机上试。

## v1.2 新 UI（薄荷绿 + Liquid Glass，Material 3 视觉语言）

### 设计规范
- **配色**：主背景 `#F3F7F5`、主强调薄荷绿 `#78C9A5`、深绿 `#287D5A`；
  玻璃背景白色 55%–75%、玻璃描边白色 60%–80%；主文字 `#24352D`、次级文字
  `#82928A`（仅用于大字/装饰；12–14sp 次要正文用 `#5F7268`，对比度约 4.6:1，
  保证可读）。无大面积高饱和色、无大面积渐变、无花哨插画。
- **间距/圆角**：4dp/8dp 间距体系；卡片圆角 20–24dp、chip 20dp、按钮/输入框 16dp、
  底导航 28dp；触控区一律 ≥48dp，FAB 56dp。
- **字体层级**：问候/页标题 22sp 加粗 → 状态大字 20sp 加粗 → 分区标题 16sp 加粗
  → 清单名 16sp → 次要 13–14sp → 分组小标题 13sp 加粗深绿。
- **图标**：统一简约线性风格——物品用首字圆（薄荷绿底），导航用“≡ / ◷”文字符号，
  不引入图标库。

### 首页结构
- **玻璃顶栏**：按时间问候（早上好/上午好/中午好/下午好/晚上好/夜深了）+ 日期
  （如 12月11日 星期五）+ 一句出门提示（跟着剩余数量变）；右侧提醒时间入口。
- **今日出门状态卡（玻璃卡）**：圆形进度环（`RingProgressView`，进度变化
  ValueAnimator 平滑过渡约 450ms）+ 已带 x / 共 y；全部带齐整卡变深绿玻璃底白字，
  大字“✓ 可以出门了”。
- **场景模板 chips** → **常用物品快捷区** → **分类清单**（随身必备/数码/学习/出行/
  生活分组，组内未带在前、已带在后，已带项删除线 + 变淡）→ **批量操作**
  （全部勾选 / 全部取消 / 清空清单，清空前确认）。
- **空状态**：白卡“清单是空的，先加几样常带的东西吧”+“加载「上班」模板”快捷按钮。
- **底部悬浮玻璃导航**：只设两个真实入口——清单 / 提醒（不为视觉加无意义页面）；
  选中项薄荷绿 pill + 深绿字。玻璃 FAB（薄荷绿高光圆）悬于导航之上，点按有轻微
  弹性缩放。
- **动效（克制）**：顶栏/进度卡入场淡入上浮一次、进度环平滑过渡、按钮轻微缩放；
  无复杂动画，低端设备不卡顿。TalkBack `contentDescription` 已加。

### 提醒页（独立第二页，非弹窗）
- 当前提醒时间大字（40sp）+ 开关 + 时间选择器（改动即保存，默认 07:30）
  + 今日清单小结 + 通知权限与精确闹钟友好说明。

### 弹窗（统一玻璃 Bottom Sheet）
- **添加物品**：输入框 + 分类 chips（单选）+ 常用物品快捷填入 +“同时加入常用物品”
  勾选 + 保存/取消；空输入或重名时行内红字提示；键盘弹出 adjustResize 不遮输入框。
- **重命名**：长按物品行或点 ✎，同一张 Bottom Sheet，预填名称与分类。
- **模板加载确认**：说明“将合并到现有清单，不会清空已有物品”，列出新增/已有项。
- **清空确认**：说明“不能和单条删除一样撤销”。
- **删除撤销**：单条删除后底部深底撤销条，5 秒内点“撤销”恢复到原位置。

## Liquid Glass 实现（与 API 的关系，如实说明）

- **API 31+ 真实模糊（本次目标改为 Android 14 后才可用）**：
  - `FrostedGlowView`：页面薄荷光晕层，API 31+ 用 `RenderEffect.createBlurEffect`
    对光晕色块做真实模糊再画出；API 30 及以下画低透明度纯色光晕降级。
  - Bottom Sheet 弹窗：API 31+ 用窗口级真实背景模糊
    （`FLAG_BLUR_BEHIND` + `setBackgroundBlurRadius(20)`），弹窗后的首页内容会被
    真实磨砂模糊；API 30 及以下半透明玻璃底 + 高光描边降级。
  - 注意：没有对含文字的玻璃卡片本身用 `setRenderEffect`——那会把文字也模糊掉；
    卡片的玻璃感来自半透明底 + 白色高光描边 + 下方被模糊的光晕层。
- **克制使用**：玻璃只用于顶栏、进度卡、底导航、FAB、弹窗这几个悬浮层；
  清单主体保持白卡/浅底高可读，不过度透明、不让背景干扰文字。
- **深色模式**：项目无完整深色主题；`forceDarkAllowed=false` 防止系统强制反色
  导致白底白字。深色模式未完整适配，如实说明。

## 功能（与 v1.0/v1.1 一致，不改边界）

- **物品清单**：添加自定义物品、删除、点勾选/取消勾选表示已带；数据保存在
  SharedPreferences（JSON），退出重进还在。**存储结构向后兼容**：每项新增可选
  字段 `cat`（分类），老数据无 `cat` 时读作 `""`，按名称映射默认分类，不丢数据。
- **场景模板一键加载**：上班、上学、出差、旅行、运动、约会，每个模板预置 6–8 项；
  加载前先弹窗确认，说明“将合并到现有清单，不会清空已有物品”，并列出新增项与
  已重复项；确认后合并去重。
- **出门检查**：进度环 +「已带 x / 共 y」；全部勾选后显示「✓ 可以出门了」；
  一键「全部勾选 / 全部取消 / 清空清单」（清空前会确认）。
- **删除撤销**：单条删除后底部出现撤销条（深底，5 秒内点“撤销”可恢复到原位置）。
- **每日提醒**：提醒页开关 + 时间选择器（默认 07:30，改动即保存）；
  开启后每天该时间发通知（标题「出门前检查一下」，内容含未带物品数）；
  重启手机后由 BootReceiver 自动恢复提醒。
- **常用物品快速添加**：手机、钥匙、钱包、身份证、雨伞、充电宝、耳机、水杯、口罩、纸巾，
  点一下即加入清单；添加物品弹窗可勾选“同时加入常用物品”，新常用项会追加到快捷区并持久化。

## Android 14（targetSdk 34）适配点

- **通知权限（Android 13+）**：Manifest 声明 `POST_NOTIFICATIONS`；首次开启提醒时
  友好地请求一次（`KEY_NOTIF_ASKED` 记一次，不反复弹窗）；被拒时 Toast 说明
  “不开通知就收不到提醒，可以在系统设置里再开”，提醒定时照常设置、应用不崩。
- **精确闹钟（Android 12+）**：Manifest 声明 `SCHEDULE_EXACT_ALARM`（未声明
  `USE_EXACT_ALARM`，本应用不是闹钟类核心功能）；`ReminderReceiver.schedule()` 先查
  `canScheduleExactAlarms()`，能拿到时用 `setExactAndAllowWhileIdle` 精确触发一次，
  触发后由 `onReceive` 再约下一天；拿不到时降级为 `setRepeating` 非精确每日重复
  （可能晚几分钟），提醒页已有对应说明，不崩溃。
- **其他**：PendingIntent 已加 `FLAG_IMMUTABLE`；通知用 NotificationChannel；
  未引入前台服务；`exported` 按 API 31+ 规则声明。

## 技术

- 只用 `android.*` 原生 API 与 `org.json`，无 androidx、无 Jetpack Compose、无第三方库。
  （Compose 只在设计方案文档第 7 节给出组件拆分建议，未实装。）
- 单 Activity（Java）+ XML 布局 + 两个自定义 View（`RingProgressView`、
  `FrostedGlowView`）；通知用 NotificationChannel（API 26+）。
- 构建不用 Gradle（内存小），用 `javac + d8 + aapt2` 手工编译打包，见 `build.sh`。

## 目录

```
AndroidManifest.xml      versionCode 4 / versionName 1.3，targetSdk 34 / minSdk 21
src/com/nih/outingreminder/
  MainActivity.java      清单页/提醒页双页、分类清单、玻璃 Bottom Sheet、进度环、撤销条、
                         v1.3 提醒页 WiFi 守护设置节 + 权限申请 + 电池优化入口
  WifiWatchService.java  v1.3 前台服务 + NetworkCallback 监听 WiFi 断开 + 防误触 + 全屏通知
  WifiAlertActivity.java v1.3 全屏强提醒弹窗（锁屏亮屏、未带清单可直接勾选、全齐自动停）
  AlertPlayer.java       v1.3 强提醒三件套：震动循环 + 闹钟声循环 + 手电闪烁（30 秒上限）
  RingProgressView.java  圆形进度环（ValueAnimator 平滑过渡）
  FrostedGlowView.java   薄荷光晕层（API 31+ RenderEffect 真实模糊，API 30- 降级）
  ReminderReceiver.java  每日提醒通知 + 精确/非精确闹钟定时
  BootReceiver.java      重启后恢复提醒 + v1.3 恢复 WiFi 守护服务
res/layout/  activity_main.xml, item_row.xml, section_header.xml,
             dialog_add_item.xml, dialog_sheet.xml, activity_wifi_alert.xml
res/values/  strings.xml, colors.xml, styles.xml
res/drawable/  ic_launcher.png（自制图标）, glass_card_bg.xml, glass_card_done_bg.xml,
               glass_nav_bg.xml, glass_sheet_bg.xml, glass_top_bg.xml,
               glow_mint.xml, glow_mint_soft.xml（装饰层，FrostedGlowView 未直接引用）,
               card_bg.xml, row_bg.xml（含点击涟漪）, chip_bg.xml, quick_chip_bg.xml,
               chip_selected_bg.xml, chip_unselected_bg.xml, icon_circle_bg.xml,
               nav_selected_bg.xml, button_primary_bg.xml, fab_bg.xml,
               input_bg.xml, handle_bg.xml, undo_bg.xml
build.sh                 一键编译打包脚本（build-tools 34.0.0 + android-34）
```

## 重新编译

```bash
bash build.sh
# 产物：~/workspace/your_files/出门物品提醒.apk
```

前置条件：JDK 17（`java`/`javac`/`keytool`），Android SDK 含
`platform-tools`、`platforms;android-34`、`build-tools;34.0.0`，
SDK 默认位置 `~/Android/Sdk`（可用 `ANDROID_SDK_ROOT` 环境变量改）。
SDK 34 是用 curl 直接从 dl.google.com 下的官方包（platform-34-ext7_r01、
build-tools_r34-linux），因为 sdkmanager 走代理曾失败。
注意：本机 JDK 是 apt 安装的，如环境重置后 `java` 不见了，需重新
`apt-get install -y openjdk-17-jdk-headless`（apt 源里的 cogentco 镜像很慢，
先从 ubuntu.sources 里去掉它再 `apt-get update`）。

## 安装到手机

1. 把 APK 传到手机（微信/QQ/数据线/网盘均可）。v1.3 用原 keystore 签名，
   可直接覆盖安装 v1.2，清单数据保留（同一包名、同一 SharedPreferences，
   老数据无 `cat` 字段时自动按名称映射分类）。
2. 手机上「设置 → 允许安装未知来源应用」（首次安装 APK 时系统会提示开启）。
3. 点开 APK → 安装 → 打开即可使用。
4. 如需每日提醒：打开应用 → 点底导航「提醒」→ 选时间、打开开关；
   Android 13+ 手机首次开启时会弹一次通知权限请求，允许后到点会发通知。
   （Android 14 上如未给精确闹钟权限，提醒可能晚几分钟。）
5. 如需断开 WiFi 强提醒：打开应用 → 点底导航「提醒」→ 滑到“出门主动提醒
   （断开 WiFi）”→ 打开开关（连着家里 WiFi 时开，方便识别家里 WiFi）→
   按提示允许通知/相机/定位权限（相机、定位可以拒绝，拒绝后闪光跳过、
   家里 WiFi 识别降级为任意 WiFi）；先点【测试一下强提醒】试一次效果。
   开关打开后通知栏会出现一条“出门守护已开启”的常驻通知，关掉开关就消失。
   注意：Android 14 上全屏强提醒需要系统设置里允许“全屏通知”权限，
   否则断开 WiFi 时可能只出普通通知、弹不出全屏弹窗。

## 说明

- 签名：`build/release.keystore`（alias `outing`，自签名，仅用于安装本应用），v1.3 沿用同一 keystore。
- v1.3 验证（2026-12-11）：`bash build.sh` 一次通过；`apksigner verify` 退出码 0，
  v1/v2/v3 均 true，1 个签名者；`aapt2 dump badging` 包名 com.nih.outingreminder、
  versionCode 4 / versionName 1.3、compileSdkVersion 34、sdkVersion 21、targetSdkVersion 34，
  权限含 ACCESS_NETWORK_STATE、ACCESS_WIFI_STATE、FLASHLIGHT、CAMERA、
  ACCESS_FINE_LOCATION、USE_FULL_SCREEN_INTENT、FOREGROUND_SERVICE、
  FOREGROUND_SERVICE_SPECIAL_USE，相机/定位/WiFi 均标 uses-feature-not-required；
  `aapt2 dump xmltree` 确认 MainActivity、WifiAlertActivity、WifiWatchService（含
  specialUse property）、ReminderReceiver、BootReceiver 均已声明；
  `unzip -l` 含 classes.dex（70,856 字节）、AndroidManifest.xml、resources.arsc
  及新布局 `activity_wifi_alert.xml`；dex 内含 `WifiWatchService`、
  `WifiAlertActivity`、`AlertPlayer`、`registerNetworkCallback`、`setTorchMode`、
  `createBlurEffect`；`zipalign -c` 通过；产物 75KB。
- 未在真机/模拟器上实测安装运行；以上均为静态验证。界面实际显示效果、
  玻璃模糊实际观感、通知实际弹出、精确/非精确闹钟实际触发、重启恢复等，
  请在 Android 14 真机上试用后反馈。**v1.3 尤其未实测**：WiFi 断开后台触发、
  锁屏全屏弹窗、闪光、闹钟声在不同品牌 Android 14 手机上受后台/电池优化/
  全屏通知权限/厂商限制，实际效果必须在真机上试（先用【测试一下强提醒】试，
  再真拔一次 WiFi 试）。
