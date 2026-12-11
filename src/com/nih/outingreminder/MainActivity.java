package com.nih.outingreminder;

import android.Manifest;
import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.drawable.ColorDrawable;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.GridLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.TimePicker;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 出门提醒 v1.7 · 酷安风格 Liquid Glass（Material 3 视觉语言，原生 android.* 实现）
 * v1.7 只改视觉：彩色光斑底 + 更通透的亮玻璃 + 薄荷绿→天空蓝渐变强调色，
 * 分类淡彩点缀、圆角放大、标题字重加粗；功能与 v1.6 完全一致。
 * 目标平台 Android 14（API 34）：targetSdk 34 / compileSdk 34 / minSdk 21。
 *
 * 首页：玻璃顶栏（问候 + 日期 + 提示 + 提醒时间入口）→ 玻璃进度卡（圆形进度环）
 * → 场景模板 chips → 常用物品快捷区 → 分类清单（未带在前、已带在后）
 * → 批量操作；底部悬浮玻璃导航：清单 / + / 提醒（v1.6：FAB 嵌在导航正中间）。
 * 提醒页：当前时间大字 + 开关 + 时间选择器 + 通知/精确闹钟友好说明。
 * 弹窗一律玻璃 Bottom Sheet（API 31+ 窗口级真实背景模糊 FLAG_BLUR_BEHIND；
 * API 30 及以下半透明底 + 高光描边降级）。
 *
 * 功能边界与 v1.0/v1.1 一致：清单持久化（SharedPreferences JSON，cat 为可选字段，
 * 老数据无 cat 时按名称映射默认分类）、模板合并去重、常用快捷添加、每日提醒
 * （AlarmManager + NotificationChannel，重启恢复）、删除 5 秒撤销、清空确认。
 * 不加登录 / 网络 / 云同步 / 社区 / 商城 / 复杂统计。
 * v1.4 例外：远程更新需要联网查新版（GitHub Releases / version.json）和下载 APK，
 * 除此之外本应用仍不联网、不上传任何数据。
 */
public class MainActivity extends Activity {

    static final String PREFS = "outing_reminder";
    static final String KEY_ITEMS = "items_json";
    static final String KEY_REMINDER_ON = "reminder_on";
    static final String KEY_HOUR = "reminder_hour";
    static final String KEY_MINUTE = "reminder_minute";
    static final String KEY_QUICK_EXTRA = "quick_extra_json";
    static final String KEY_NOTIF_ASKED = "notif_asked";
    static final int REQ_NOTIF = 1001;
    // v1.3 · 断开 WiFi 主动提醒
    static final String KEY_WIFI_ON = "wifi_watch_on";
    static final String KEY_HOME_SSID = "wifi_home_ssid";
    static final String KEY_WIFI_LAST_TRIGGER = "wifi_last_trigger";
    static final String KEY_WIFI_RUNNING = "wifi_watch_running";
    static final String KEY_WIFI_PERMS_ASKED = "wifi_perms_asked";
    static final int REQ_WIFI_PERMS = 1002;
    // v1.4 · 远程更新：上次自动检查的时间戳
    static final String KEY_UPDATE_LAST_CHECK = "update_last_check";
    static final String EXTRA_SHOW_PAGE = "extra_show_page";
    static final int PAGE_LIST = 0;
    static final int PAGE_REMINDER = 1;

    static class Item {
        String name;
        boolean checked;
        String cat; // 可选分类；老数据无此字段时为 ""，按名称映射默认分类
        Item(String name, boolean checked, String cat) {
            this.name = name;
            this.checked = checked;
            this.cat = cat == null ? "" : cat;
        }
    }

    // 分类（固定顺序）与名称映射；自定义物品默认“随身必备”
    static final String[] CATEGORIES = {"随身必备", "数码", "学习", "出行", "生活"};
    // v1.7 · 分类淡彩（只用薄荷/天蓝/淡紫/蓝绿系）：图标圆底 + 字色按分类走
    static final int[] CAT_BG = {0xFFD9F5E8, 0xFFDCEFFF, 0xFFE9E4FF, 0xFFD3EBFF, 0xFFDEF5E3};
    static final int[] CAT_FG = {0xFF1F7A5C, 0xFF1D6FD1, 0xFF6A5AE0, 0xFF1668B5, 0xFF2E7D4F};
    static int catIndex(String cat) {
        for (int i = 0; i < CATEGORIES.length; i++) if (CATEGORIES[i].equals(cat)) return i;
        return 0;
    }
    /** 分类淡彩圆（图标圆用） */
    static android.graphics.drawable.GradientDrawable catTint(String cat) {
        int i = catIndex(cat);
        android.graphics.drawable.GradientDrawable d = new android.graphics.drawable.GradientDrawable();
        d.setShape(android.graphics.drawable.GradientDrawable.OVAL);
        d.setColor(CAT_BG[i]);
        d.setStroke(2, (CAT_FG[i] & 0x00FFFFFF) | 0x66000000);
        return d;
    }

    static String categoryFor(String name, String stored) {
        if (stored != null && !stored.isEmpty()) return stored;
        if (name == null) return CATEGORIES[0];
        switch (name) {
            case "充电宝": case "充电器": case "充电线": case "耳机":
            case "笔记本电脑": case "相机":
                return "数码";
            case "书包": case "课本": case "文具盒":
                return "学习";
            case "雨伞": case "水杯": case "口罩": case "纸巾":
            case "机票/车票": case "零食":
                return "出行";
            case "换洗衣物": case "洗漱包": case "洗漱用品":
            case "运动鞋": case "运动服": case "毛巾":
                return "生活";
            default:
                return "随身必备";
        }
    }

    private List<Item> items = new ArrayList<>();
    private List<String> quickExtra = new ArrayList<>();
    private TextView tvGreeting, tvDate, tvTip, tvProgress, tvStatus, tvPrepLabel,
            tvReminderStatus, tvReminderBigTime, tvReminderSummary,
            tvWifiStatus, tvWifiCurrent, tvWifiHome, tvWifiLast, tvWifiMode,
            tvUpdateVersion, tvUpdateStatus;
    private RingProgressView ringProgress;
    private View progressCard, pageList, pageReminder;
    private Switch switchReminder, switchWifi;
    private Button btnReminderTime, btnNavList, btnNavReminder, btnFab;
    private GridLayout quickGrid;
    private LinearLayout listContainer;
    private TimePicker timePickerPage;

    private Item deletedItem;
    private int deletedPos = -1;
    private final Handler undoHandler = new Handler();
    private final Runnable hideUndoRunnable = new Runnable() {
        @Override public void run() {
            findViewById(R.id.undo_bar).setVisibility(View.GONE);
        }
    };

    // v1.6：FAB 嵌在底导航正中间（72dp 导航内居中），撤销条在导航上方 104dp，
    // 两者不再同一高度，删除时 FAB 保持可见，不再收起/恢复。
    private boolean suppressSwitchCallback = false;
    private boolean firstRefresh = true;

    static final Map<String, String[]> TEMPLATES = new LinkedHashMap<>();
    static {
        TEMPLATES.put("上班", new String[]{"手机", "钥匙", "钱包", "工牌", "充电宝", "雨伞", "水杯", "口罩"});
        TEMPLATES.put("上学", new String[]{"书包", "课本", "文具盒", "水杯", "饭卡", "钥匙", "手机", "雨伞"});
        TEMPLATES.put("出差", new String[]{"身份证", "手机", "充电器", "充电宝", "笔记本电脑", "换洗衣物", "洗漱包", "机票/车票"});
        TEMPLATES.put("旅行", new String[]{"身份证", "手机", "充电宝", "相机", "换洗衣物", "洗漱用品", "雨伞", "零食"});
        TEMPLATES.put("运动", new String[]{"运动鞋", "运动服", "水杯", "毛巾", "耳机", "手机"});
        TEMPLATES.put("约会", new String[]{"手机", "钱包", "钥匙", "口红", "香水", "纸巾", "充电宝"});
    }

    static final String[] QUICK_ITEMS = {"手机", "钥匙", "钱包", "身份证", "雨伞",
            "充电宝", "耳机", "水杯", "口罩", "纸巾"};

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        pageList = findViewById(R.id.page_list);
        pageReminder = findViewById(R.id.page_reminder);
        tvGreeting = findViewById(R.id.tv_greeting);
        tvDate = findViewById(R.id.tv_date);
        tvTip = findViewById(R.id.tv_tip);
        tvProgress = findViewById(R.id.tv_progress);
        tvStatus = findViewById(R.id.tv_status);
        tvPrepLabel = findViewById(R.id.tv_prep_label);
        tvReminderStatus = findViewById(R.id.tv_reminder_status);
        tvReminderBigTime = findViewById(R.id.tv_reminder_big_time);
        tvReminderSummary = findViewById(R.id.tv_reminder_summary);
        ringProgress = findViewById(R.id.ring_progress);
        progressCard = findViewById(R.id.progress_card);
        switchReminder = findViewById(R.id.switch_reminder);
        btnReminderTime = findViewById(R.id.btn_reminder_time);
        btnNavList = findViewById(R.id.btn_nav_list);
        btnNavReminder = findViewById(R.id.btn_nav_reminder);
        btnFab = findViewById(R.id.btn_add_fab);
        quickGrid = findViewById(R.id.quick_grid);
        listContainer = findViewById(R.id.list_container);
        timePickerPage = findViewById(R.id.time_picker_page);

        loadItems();
        loadQuickExtra();

        setGreetingAndDate();

        // FAB：嵌在底导航正中间的玻璃圆按钮，轻微弹性缩放 + 打开添加 Bottom Sheet
        btnFab.setOnClickListener(v -> {
            bounce(v);
            openAddDialog();
        });
        findViewById(R.id.btn_empty_load_work).setOnClickListener(v -> showTemplateConfirm("上班"));

        // 场景模板：先弹窗确认（说明合并、不清空、新增/重复项），确认后才加载
        findViewById(R.id.btn_tpl_work).setOnClickListener(v -> { bounce(v); showTemplateConfirm("上班"); });
        findViewById(R.id.btn_tpl_school).setOnClickListener(v -> { bounce(v); showTemplateConfirm("上学"); });
        findViewById(R.id.btn_tpl_trip).setOnClickListener(v -> { bounce(v); showTemplateConfirm("出差"); });
        findViewById(R.id.btn_tpl_travel).setOnClickListener(v -> { bounce(v); showTemplateConfirm("旅行"); });
        findViewById(R.id.btn_tpl_sport).setOnClickListener(v -> { bounce(v); showTemplateConfirm("运动"); });
        findViewById(R.id.btn_tpl_date).setOnClickListener(v -> { bounce(v); showTemplateConfirm("约会"); });

        // 常用物品 chips
        int[] chipIds = {R.id.chip_phone, R.id.chip_keys, R.id.chip_wallet, R.id.chip_idcard,
                R.id.chip_umbrella, R.id.chip_powerbank, R.id.chip_earphone, R.id.chip_cup,
                R.id.chip_mask, R.id.chip_tissue};
        for (int i = 0; i < chipIds.length; i++) {
            final String name = QUICK_ITEMS[i];
            findViewById(chipIds[i]).setOnClickListener(v -> { bounce(v); addItem(name, categoryFor(name, ""), false); });
        }
        for (String name : quickExtra) addQuickChip(name);

        // 删除撤销
        findViewById(R.id.btn_undo).setOnClickListener(v -> {
            undoHandler.removeCallbacks(hideUndoRunnable);
            findViewById(R.id.undo_bar).setVisibility(View.GONE);
            if (deletedItem != null) {
                int pos = Math.min(Math.max(deletedPos, 0), items.size());
                items.add(pos, deletedItem);
                deletedItem = null;
                deletedPos = -1;
                saveItems();
                refresh();
                Toast.makeText(this, "已恢复", Toast.LENGTH_SHORT).show();
            }
        });

        // 批量操作
        findViewById(R.id.btn_check_all).setOnClickListener(v -> {
            for (Item it : items) it.checked = true;
            saveItems(); refresh();
        });
        findViewById(R.id.btn_uncheck_all).setOnClickListener(v -> {
            for (Item it : items) it.checked = false;
            saveItems(); refresh();
        });
        findViewById(R.id.btn_clear).setOnClickListener(v -> {
            if (items.isEmpty()) { Toast.makeText(this, "清单已经是空的", Toast.LENGTH_SHORT).show(); return; }
            showSheetConfirm(getString(R.string.clear_title),
                    getString(R.string.clear_message), null,
                    getString(R.string.clear_list), () -> {
                        items.clear(); saveItems(); refresh();
                    });
        });

        // 底部导航：清单 / 提醒（两个真实入口）
        btnNavList.setOnClickListener(v -> { bounce(v); showPage(true); });
        btnNavReminder.setOnClickListener(v -> { bounce(v); showPage(false); });
        // 顶栏时间入口：跳到提醒页
        btnReminderTime.setOnClickListener(v -> showPage(false));

        // 提醒页：开关 + 时间选择器（改动即保存）
        switchReminder.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (suppressSwitchCallback) return;
            SharedPreferences prefs = getSharedPreferences(PREFS, Context.MODE_PRIVATE);
            saveReminder(isChecked, prefs.getInt(KEY_HOUR, 7), prefs.getInt(KEY_MINUTE, 30));
            updateReminderUI();
        });
        timePickerPage.setIs24HourView(true);
        SharedPreferences prefs = getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        timePickerPage.setHour(prefs.getInt(KEY_HOUR, 7));
        timePickerPage.setMinute(prefs.getInt(KEY_MINUTE, 30));
        timePickerPage.setOnTimeChangedListener((view, hourOfDay, minute) -> {
            boolean on = getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                    .getBoolean(KEY_REMINDER_ON, false);
            saveReminder(on, hourOfDay, minute);
            updateReminderUI();
        });

        // v1.3 · 断开 WiFi 主动提醒（提醒页新增一节）
        tvWifiStatus = findViewById(R.id.tv_wifi_status);
        tvWifiCurrent = findViewById(R.id.tv_wifi_current);
        tvWifiHome = findViewById(R.id.tv_wifi_home);
        tvWifiLast = findViewById(R.id.tv_wifi_last);
        tvWifiMode = findViewById(R.id.tv_wifi_mode);
        switchWifi = findViewById(R.id.switch_wifi);
        switchWifi.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (suppressSwitchCallback) return;
            setWifiWatch(isChecked);
            updateWifiUI();
        });
        findViewById(R.id.btn_wifi_test).setOnClickListener(v -> {
            boolean on = getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                    .getBoolean(KEY_WIFI_ON, false);
            if (!on) {
                Toast.makeText(this, "请先打开“出门主动提醒”开关", Toast.LENGTH_SHORT).show();
                return;
            }
            Toast.makeText(this, "正在触发一次测试强提醒，点“知道了”可以停掉",
                    Toast.LENGTH_SHORT).show();
            WifiWatchService.test(this);
        });
        findViewById(R.id.btn_wifi_battery).setOnClickListener(v -> openBatterySettings());

        // v1.4 · 远程更新：提醒页底部“关于与更新”区 + 每天打开自动检查一次
        tvUpdateVersion = findViewById(R.id.tv_update_version);
        tvUpdateStatus = findViewById(R.id.tv_update_status);
        findViewById(R.id.btn_check_update).setOnClickListener(v -> {
            bounce(v);
            checkForUpdate(true);
        });
        updateUpdateUI();

        updateReminderUI();
        refresh();
        updateWifiUI();
        maybeAutoCheckUpdate();
        int startPage = getIntent() != null
                ? getIntent().getIntExtra(EXTRA_SHOW_PAGE, PAGE_LIST) : PAGE_LIST;
        showPage(startPage == PAGE_LIST);
        entranceAnimation();
    }

    /** 轻微弹性缩放（按钮点击反馈），克制使用 */
    private void bounce(View v) {
        v.animate().scaleX(0.94f).scaleY(0.94f).setDuration(80)
                .withEndAction(() -> v.animate().scaleX(1f).scaleY(1f).setDuration(120).start())
                .start();
    }

    /** 入场：顶栏与进度卡淡入上浮（各一次，低端设备也轻量） */
    private void entranceAnimation() {
        View header = findViewById(R.id.header_glass);
        header.setAlpha(0f);
        header.setTranslationY(16f);
        header.animate().alpha(1f).translationY(0f).setDuration(320).start();
        progressCard.setAlpha(0f);
        progressCard.setTranslationY(20f);
        progressCard.animate().alpha(1f).translationY(0f).setDuration(380).setStartDelay(70).start();
    }

    // ---------- 问候 + 日期 ----------

    private void setGreetingAndDate() {
        Calendar cal = Calendar.getInstance();
        int hour = cal.get(Calendar.HOUR_OF_DAY);
        String greeting;
        if (hour >= 5 && hour < 9) greeting = "早上好";
        else if (hour < 12) greeting = "上午好";
        else if (hour < 14) greeting = "中午好";
        else if (hour < 18) greeting = "下午好";
        else if (hour < 23) greeting = "晚上好";
        else greeting = "夜深了";
        tvGreeting.setText(greeting);
        String[] week = {"星期日", "星期一", "星期二", "星期三", "星期四", "星期五", "星期六"};
        tvDate.setText((cal.get(Calendar.MONTH) + 1) + "月" + cal.get(Calendar.DAY_OF_MONTH) + "日 "
                + week[cal.get(Calendar.DAY_OF_WEEK) - 1]);
    }

    // ---------- 双页切换 ----------

    private void showPage(boolean list) {
        pageList.setVisibility(list ? View.VISIBLE : View.GONE);
        pageReminder.setVisibility(list ? View.GONE : View.VISIBLE);
        btnFab.setVisibility(list ? View.VISIBLE : View.GONE);
        btnNavList.setBackgroundResource(list
                ? R.drawable.nav_selected_bg : android.R.color.transparent);
        btnNavReminder.setBackgroundResource(!list
                ? R.drawable.nav_selected_bg : android.R.color.transparent);
        btnNavList.setTextColor(list ? getResources().getColor(R.color.primary)
                : getResources().getColor(R.color.muted_dark));
        btnNavReminder.setTextColor(!list ? getResources().getColor(R.color.primary)
                : getResources().getColor(R.color.muted_dark));
        if (!list) {
            ((ScrollView) pageReminder).smoothScrollTo(0, 0);
        } else {
            ((ScrollView) pageList).smoothScrollTo(0, 0);
        }
    }

    // ---------- 玻璃 Bottom Sheet（通用） ----------

    /**
     * 底部弹窗：贴底、宽满屏、键盘弹出时 adjustResize 不遮输入框。
     * API 31+：窗口级真实背景模糊（FLAG_BLUR_BEHIND + setBackgroundBlurRadius），
     * 弹窗后的首页内容会被真实磨砂模糊；API 30 及以下：半透明玻璃底 + 高光描边降级。
     */
    private Dialog makeBottomSheet(int layoutRes) {
        Dialog dialog = new Dialog(this, R.style.BottomSheetDialogTheme);
        dialog.setContentView(layoutRes);
        dialog.setCanceledOnTouchOutside(true);
        Window w = dialog.getWindow();
        if (w != null) {
            w.setGravity(Gravity.BOTTOM);
            w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            WindowManager.LayoutParams lp = w.getAttributes();
            lp.width = WindowManager.LayoutParams.MATCH_PARENT;
            lp.height = WindowManager.LayoutParams.WRAP_CONTENT;
            w.setAttributes(lp);
            w.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                w.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND);
                w.setBackgroundBlurRadius(20);
            }
        }
        return dialog;
    }

    /** 通用确认 Bottom Sheet：标题 + 说明 + 可选清单 + 取消/确认 */
    private void showSheetConfirm(String title, String message, String listText,
                                  String positiveText, final Runnable onConfirm) {
        Dialog dialog = makeBottomSheet(R.layout.dialog_sheet);
        ((TextView) dialog.findViewById(R.id.tv_sheet_title)).setText(title);
        ((TextView) dialog.findViewById(R.id.tv_sheet_message)).setText(message);
        TextView tvList = dialog.findViewById(R.id.tv_sheet_list);
        if (listText != null && !listText.isEmpty()) {
            tvList.setVisibility(View.VISIBLE);
            tvList.setText(listText);
        }
        Button btnSave = dialog.findViewById(R.id.btn_sheet_save);
        btnSave.setText(positiveText);
        btnSave.setOnClickListener(v -> { bounce(v); dialog.dismiss(); onConfirm.run(); });
        dialog.findViewById(R.id.btn_sheet_cancel).setOnClickListener(v -> dialog.dismiss());
        dialog.show();
    }

    // ---------- 添加 / 重命名物品：玻璃 Bottom Sheet ----------

    private void openAddDialog() {
        openItemSheet(null);
    }

    private void openRenameDialog(final Item item) {
        openItemSheet(item);
    }

    /**
     * 添加与重命名共用一张 Bottom Sheet。
     * item == null 为添加；否则为重命名（预填名称与分类，隐藏常用区）。
     */
    private void openItemSheet(final Item editItem) {
        final boolean isRename = editItem != null;
        final Dialog dialog = makeBottomSheet(R.layout.dialog_add_item);
        final EditText et = dialog.findViewById(R.id.et_dialog_item);
        final TextView tvError = dialog.findViewById(R.id.tv_add_error);
        final CheckBox cbQuick = dialog.findViewById(R.id.cb_add_to_quick);
        final LinearLayout catContainer = dialog.findViewById(R.id.cat_chips_container);
        final LinearLayout quickContainer = dialog.findViewById(R.id.quick_chips_container);
        final TextView tvTitle = dialog.findViewById(R.id.tv_sheet_title);
        final Button btnSave = dialog.findViewById(R.id.btn_sheet_save);

        tvTitle.setText(isRename ? getString(R.string.rename_title) : getString(R.string.add_item_title));
        btnSave.setText(isRename ? getString(R.string.save) : getString(R.string.add));
        // 重命名时不提供“加入常用 / 快捷填入”
        dialog.findViewById(R.id.quick_row).setVisibility(isRename ? View.GONE : View.VISIBLE);

        final String[] selectedCat = {isRename
                ? categoryFor(editItem.name, editItem.cat) : CATEGORIES[0]};
        if (isRename) et.setText(editItem.name);

        // 分类 chips（单选）
        final List<Button> catChips = new ArrayList<>();
        for (final String cat : CATEGORIES) {
            final Button chip = new Button(this);
            chip.setText(cat);
            chip.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
            chip.setMinHeight(dp(48));
            chip.setMinWidth(dp(48));
            int pad = dp(16);
            chip.setPadding(pad, 0, pad, 0);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.setMargins(dp(4), 0, dp(4), 0);
            chip.setLayoutParams(lp);
            chip.setOnClickListener(v -> {
                selectedCat[0] = cat;
                refreshCatChips(catChips, cat);
            });
            catChips.add(chip);
            catContainer.addView(chip);
        }
        refreshCatChips(catChips, selectedCat[0]);

        // 常用物品快捷填入（仅添加时）
        if (!isRename) {
            List<String> allQuick = new ArrayList<>();
            for (String q : QUICK_ITEMS) allQuick.add(q);
            for (String q : quickExtra) if (!allQuick.contains(q)) allQuick.add(q);
            for (final String q : allQuick) {
                final Button chip = new Button(this);
                chip.setBackgroundResource(R.drawable.quick_chip_bg);
                chip.setText(q);
                chip.setTextColor(getResources().getColor(R.color.text));
                chip.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
                chip.setMinHeight(dp(48));
                chip.setMinWidth(dp(48));
                int pad = dp(12);
                chip.setPadding(pad, 0, pad, 0);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                lp.setMargins(dp(4), 0, dp(4), 0);
                chip.setLayoutParams(lp);
                chip.setOnClickListener(v -> {
                    et.setText(q);
                    et.setSelection(q.length());
                    tvError.setVisibility(View.GONE);
                });
                quickContainer.addView(chip);
            }
        }

        btnSave.setOnClickListener(v -> {
            String name = et.getText().toString().trim();
            if (name.isEmpty()) {
                tvError.setText(getString(R.string.err_empty_name));
                tvError.setVisibility(View.VISIBLE);
                return;
            }
            if (isRename) {
                for (Item it : items) {
                    if (it != editItem && it.name.equals(name)) {
                        tvError.setText("清单里已经有「" + name + "」了");
                        tvError.setVisibility(View.VISIBLE);
                        return;
                    }
                }
                editItem.name = name;
                editItem.cat = selectedCat[0];
                saveItems();
                refresh();
                dialog.dismiss();
                Toast.makeText(this, "已重命名为「" + name + "」", Toast.LENGTH_SHORT).show();
            } else {
                if (addItem(name, selectedCat[0], cbQuick.isChecked())) dialog.dismiss();
                else {
                    tvError.setText("清单里已经有「" + name + "」了");
                    tvError.setVisibility(View.VISIBLE);
                }
            }
        });
        dialog.findViewById(R.id.btn_sheet_cancel).setOnClickListener(v -> dialog.dismiss());
        et.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_DONE) {
                btnSave.performClick();
                return true;
            }
            return false;
        });
        dialog.show();
    }

    private void refreshCatChips(List<Button> chips, String selected) {
        for (Button chip : chips) {
            boolean sel = chip.getText().toString().equals(selected);
            chip.setBackgroundResource(sel
                    ? R.drawable.chip_selected_bg : R.drawable.chip_unselected_bg);
            chip.setTextColor(sel ? Color.WHITE : getResources().getColor(R.color.text));
        }
    }

    // ---------- 场景模板：加载确认（玻璃 Bottom Sheet） ----------

    private void showTemplateConfirm(final String scene) {
        String[] preset = TEMPLATES.get(scene);
        if (preset == null) return;
        List<String> toAdd = new ArrayList<>();
        List<String> dup = new ArrayList<>();
        for (String name : preset) {
            boolean exists = false;
            for (Item it : items) if (it.name.equals(name)) { exists = true; break; }
            if (exists) dup.add(name); else toAdd.add(name);
        }
        if (toAdd.isEmpty()) {
            Toast.makeText(this, "「" + scene + "」模板里的物品都已在清单里了",
                    Toast.LENGTH_SHORT).show();
            return;
        }
        StringBuilder list = new StringBuilder("新增 " + toAdd.size() + " 项：")
                .append(joinNames(toAdd));
        if (!dup.isEmpty()) {
            list.append("\n已有 ").append(dup.size()).append(" 项将跳过：")
                    .append(joinNames(dup));
        }
        showSheetConfirm(getString(R.string.template_title, scene),
                "将合并到现有清单，不会清空已有物品。",
                list.toString(), "加载", () -> {
                    for (String name : toAdd) {
                        items.add(new Item(name, false, categoryFor(name, "")));
                    }
                    saveItems();
                    refresh();
                    Toast.makeText(this, "已加载「" + scene + "」模板，新增 " + toAdd.size() + " 项",
                            Toast.LENGTH_SHORT).show();
                });
    }

    private String joinNames(List<String> names) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < names.size(); i++) {
            if (i > 0) sb.append("、");
            sb.append(names.get(i));
        }
        return sb.toString();
    }

    // ---------- 每日提醒 ----------

    private void saveReminder(boolean on, int hour, int minute) {
        getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putBoolean(KEY_REMINDER_ON, on)
                .putInt(KEY_HOUR, hour)
                .putInt(KEY_MINUTE, minute)
                .apply();
        if (on) {
            ReminderReceiver.schedule(MainActivity.this, hour, minute);
            requestNotifPermissionIfNeeded();
        } else {
            ReminderReceiver.cancel(MainActivity.this);
        }
    }

    /**
     * Android 13+ 通知权限：首次开启提醒时友好地请求一次，不反复弹窗；
     * 被拒也不崩——提醒定时照常设置，只是不出通知，提醒页已有说明文字。
     */
    private void requestNotifPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return;
        if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                == PackageManager.PERMISSION_GRANTED) return;
        SharedPreferences prefs = getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        if (prefs.getBoolean(KEY_NOTIF_ASKED, false)) return;
        prefs.edit().putBoolean(KEY_NOTIF_ASKED, true).apply();
        requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, REQ_NOTIF);
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQ_NOTIF) {
            if (grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                Toast.makeText(this, "通知已允许，到点会提醒你检查清单", Toast.LENGTH_SHORT).show();
            } else {
                Toast.makeText(this, getString(R.string.notif_denied_note), Toast.LENGTH_LONG).show();
            }
        } else if (requestCode == REQ_WIFI_PERMS) {
            // v1.3：相机/定位任一被拒都不崩——闪光跳过、家里 WiFi 识别降级为任意 WiFi
            updateWifiUI();
            Toast.makeText(this, "已按当前权限开启：没给相机权限就不闪光，没给定位权限就对任意 WiFi 断开都提醒",
                    Toast.LENGTH_LONG).show();
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (tvWifiStatus != null) updateWifiUI();
    }

    // ---------- v1.3 · 断开 WiFi 主动提醒 ----------

    /** 开关：开 → 记下家里 WiFi（能读到时）+ 申请权限 + 启动前台守护服务；关 → 停服务。 */
    private void setWifiWatch(boolean on) {
        SharedPreferences prefs = getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        prefs.edit().putBoolean(KEY_WIFI_ON, on).apply();
        if (on) {
            String ssid = WifiWatchService.readSsid(this);
            if (ssid != null && !ssid.isEmpty()
                    && prefs.getString(KEY_HOME_SSID, "").isEmpty()) {
                prefs.edit().putString(KEY_HOME_SSID, ssid).apply();
            }
            requestWifiPermissionsIfNeeded();
            WifiWatchService.start(this);
        } else {
            WifiWatchService.stop(this);
            AlertPlayer.stop(this);
        }
    }

    /**
     * 运行时权限（Android 14）：通知（已有逻辑外再补）、相机（闪光用）、
     * 定位（仅用于识别家里 WiFi，可不给）。只友好申请一次，拒绝也以降级模式运行。
     */
    private void requestWifiPermissionsIfNeeded() {
        java.util.List<String> need = new java.util.ArrayList<>();
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
            need.add(Manifest.permission.POST_NOTIFICATIONS);
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M
                && checkSelfPermission(Manifest.permission.CAMERA)
                != PackageManager.PERMISSION_GRANTED) {
            need.add(Manifest.permission.CAMERA);
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M
                && checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)
                != PackageManager.PERMISSION_GRANTED) {
            need.add(Manifest.permission.ACCESS_FINE_LOCATION);
        }
        if (need.isEmpty()) return;
        SharedPreferences prefs = getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        if (prefs.getBoolean(KEY_WIFI_PERMS_ASKED, false)) return;
        prefs.edit().putBoolean(KEY_WIFI_PERMS_ASKED, true).apply();
        requestPermissions(need.toArray(new String[0]), REQ_WIFI_PERMS);
    }

    /** 提醒页“出门主动提醒”一节的状态刷新：开关同步 + 运行状态 + 当前/家里 WiFi + 最近触发。 */
    private void updateWifiUI() {
        SharedPreferences prefs = getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        boolean on = prefs.getBoolean(KEY_WIFI_ON, false);
        boolean running = prefs.getBoolean(KEY_WIFI_RUNNING, false);
        suppressSwitchCallback = true;
        switchWifi.setChecked(on);
        suppressSwitchCallback = false;
        tvWifiStatus.setText(on
                ? (running ? "守护运行中：断开 WiFi 时会强提醒你检查物品"
                        : "已开启，守护正在启动…（若一直显示这句，请检查后台运行权限）")
                : "已关闭：断开 WiFi 时不会提醒");
        String current = WifiWatchService.readSsid(this);
        tvWifiCurrent.setText("当前 WiFi：" + (current != null ? current : "未连接或读不到（未给定位权限时读不到）"));
        String home = prefs.getString(KEY_HOME_SSID, "");
        tvWifiHome.setText("家里 WiFi：" + ((home == null || home.isEmpty())
                ? "未识别（将对任意 WiFi 断开都提醒）" : home));
        long last = prefs.getLong(KEY_WIFI_LAST_TRIGGER, 0);
        tvWifiLast.setText(last == 0 ? "最近一次触发：还没有触发过"
                : "最近一次触发：" + formatTime(last));
        boolean locGranted = Build.VERSION.SDK_INT < Build.VERSION_CODES.M
                || checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)
                == PackageManager.PERMISSION_GRANTED;
        boolean camGranted = Build.VERSION.SDK_INT < Build.VERSION_CODES.M
                || checkSelfPermission(Manifest.permission.CAMERA)
                == PackageManager.PERMISSION_GRANTED;
        tvWifiMode.setText("当前模式：" + (locGranted
                ? "只在断开家里 WiFi 时提醒" : "任意 WiFi 断开都提醒（未给定位权限，识别不了家里 WiFi）")
                + "；闪光：" + (camGranted ? "已允许" : "未允许，触发时只震动+响铃"));
    }

    private String formatTime(long millis) {
        java.text.SimpleDateFormat fmt = new java.text.SimpleDateFormat(
                "M月d日 HH:mm", java.util.Locale.CHINA);
        return fmt.format(new java.util.Date(millis));
    }

    /** 跳系统电池优化设置：让用户自行允许后台运行，文案友好、不恐吓。 */
    private void openBatterySettings() {
        try {
            android.content.Intent intent = new android.content.Intent(
                    android.provider.Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS);
            intent.setData(android.net.Uri.parse("package:" + getPackageName()));
            startActivity(intent);
        } catch (Exception e) {
            try {
                startActivity(new android.content.Intent(
                        android.provider.Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS));
            } catch (Exception ignored) {
                Toast.makeText(this, "打不开系统设置，请手动在设置里找到本应用，关闭电池优化",
                        Toast.LENGTH_LONG).show();
            }
        }
    }

    // ---------- v1.4 · 远程更新 ----------
    //
    // 更新源：公开仓库 AIGC66/outing-reminder。
    // 优先查 GitHub Releases 最新版（tag + .apk 附件），没有 Release 时降级查
    // 仓库根目录 version.json（按 versionCode 比）。检查逻辑在 UpdateChecker，
    // 这里只负责 UI：手动检查 / 每天自动检查一次 / 有新版弹窗 / 下载进度 / 调起安装。

    private void updateUpdateUI() {
        tvUpdateVersion.setText("当前版本：" + UpdateChecker.currentVersionName(this)
                + "（versionCode " + UpdateChecker.currentVersionCode(this) + "）");
    }

    /** 打开 App 时每天自动检查一次；手动点“检查更新”不受 24 小时间隔限制。 */
    private void maybeAutoCheckUpdate() {
        SharedPreferences prefs = getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        long last = prefs.getLong(KEY_UPDATE_LAST_CHECK, 0);
        long now = System.currentTimeMillis();
        if (now - last < UpdateChecker.AUTO_CHECK_INTERVAL_MS) return;
        prefs.edit().putLong(KEY_UPDATE_LAST_CHECK, now).apply();
        checkForUpdate(false);
    }

    private void checkForUpdate(final boolean manual) {
        if (manual) {
            tvUpdateStatus.setText(getString(R.string.update_checking));
        }
        UpdateChecker.checkForUpdate(this, manual, new UpdateChecker.CheckCallback() {
            @Override public void onResult(UpdateChecker.UpdateInfo info) {
                if (info.available) {
                    tvUpdateStatus.setText("发现新版本 " + info.versionName
                            + "（来自 " + info.source + "）");
                    showUpdateAvailable(info);
                } else {
                    tvUpdateStatus.setText("已是最新版（"
                            + UpdateChecker.currentVersionName(MainActivity.this)
                            + "），上次检查：" + formatTime(System.currentTimeMillis()));
                    if (manual) {
                        Toast.makeText(MainActivity.this,
                                getString(R.string.update_latest), Toast.LENGTH_SHORT).show();
                    }
                }
            }
            @Override public void onError(String message) {
                // 无网络 / Release 和 version.json 都查不到：友好提示，不崩溃、不反复弹窗。
                // 自动检查失败时只改一行小字，不弹 Toast 打扰；手动检查才 Toast。
                tvUpdateStatus.setText(getString(R.string.update_failed));
                if (manual) {
                    Toast.makeText(MainActivity.this,
                            getString(R.string.update_failed), Toast.LENGTH_LONG).show();
                }
            }
        });
    }

    /** 有新版：玻璃 Bottom Sheet 显示版本号 + 更新内容，【立即更新】开始下载。 */
    private void showUpdateAvailable(final UpdateChecker.UpdateInfo info) {
        String changelog = info.changelog == null ? "" : info.changelog.trim();
        String listText = changelog.isEmpty() ? null : changelog;
        showSheetConfirm(getString(R.string.update_available_title, info.versionName),
                getString(R.string.update_available_msg),
                listText, getString(R.string.update_now),
                new Runnable() {
                    @Override public void run() {
                        startDownload(info);
                    }
                });
    }

    /** 下载 APK（带进度条的玻璃 Bottom Sheet），下载完调起系统安装器。 */
    private void startDownload(final UpdateChecker.UpdateInfo info) {
        final Dialog dialog = makeBottomSheet(R.layout.dialog_update);
        final android.widget.ProgressBar pb =
                dialog.findViewById(R.id.pb_update_dl);
        final TextView tvPct = dialog.findViewById(R.id.tv_update_dl_pct);
        final TextView tvInfo = dialog.findViewById(R.id.tv_update_dl_info);
        ((TextView) dialog.findViewById(R.id.tv_update_dl_title))
                .setText(getString(R.string.update_downloading));
        tvInfo.setText("正在下载 v" + info.versionName + "，请保持网络畅通");
        dialog.setCancelable(false);
        dialog.findViewById(R.id.btn_update_dl_cancel).setOnClickListener(v -> {
            UpdateChecker.cancelDownload = true;
            dialog.dismiss();
        });
        dialog.show();
        UpdateChecker.downloadApk(this, info, new UpdateChecker.DownloadCallback() {
            @Override public void onProgress(int percent) {
                pb.setProgress(percent);
                tvPct.setText(percent + "%");
            }
            @Override public void onDone(java.io.File apkFile) {
                dialog.dismiss();
                Toast.makeText(MainActivity.this,
                        getString(R.string.update_download_done), Toast.LENGTH_SHORT).show();
                try {
                    UpdateChecker.installApk(MainActivity.this, apkFile);
                } catch (Exception e) {
                    Toast.makeText(MainActivity.this,
                            "打不开安装器：" + e.getMessage()
                                    + "，请去系统设置里允许本应用“安装未知应用”后重试",
                            Toast.LENGTH_LONG).show();
                }
            }
            @Override public void onError(String message) {
                dialog.dismiss();
                tvUpdateStatus.setText(getString(R.string.update_download_failed, message));
                Toast.makeText(MainActivity.this,
                        getString(R.string.update_download_failed, message),
                        Toast.LENGTH_LONG).show();
            }
        });
    }

    private void updateReminderUI() {
        SharedPreferences prefs = getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        boolean on = prefs.getBoolean(KEY_REMINDER_ON, false);
        int h = prefs.getInt(KEY_HOUR, 7);
        int m = prefs.getInt(KEY_MINUTE, 30);
        suppressSwitchCallback = true;
        switchReminder.setChecked(on);
        suppressSwitchCallback = false;
        tvReminderBigTime.setText(String.format("%02d:%02d", h, m));
        btnReminderTime.setText(String.format("%02d:%02d", h, m));
        if (on) {
            tvReminderStatus.setText(String.format("提醒已开启，每天 %02d:%02d 提醒你检查物品", h, m));
        } else {
            tvReminderStatus.setText("提醒未开启（打开开关后，每天按设定时间提醒）");
        }
        int total = items.size();
        int done = 0;
        for (Item it : items) if (it.checked) done++;
        tvReminderSummary.setText(total == 0 ? getString(R.string.reminder_today_none)
                : String.format("今天的清单：已带 %d / 共 %d", done, total));
    }

    // ---------- 物品增删改 ----------

    /** 添加物品，已存在（同名）则提示并不重复添加；返回是否成功添加 */
    private boolean addItem(String name, String cat, boolean toQuick) {
        for (Item it : items) {
            if (it.name.equals(name)) {
                Toast.makeText(this, "清单里已经有「" + name + "」了", Toast.LENGTH_SHORT).show();
                return false;
            }
        }
        items.add(new Item(name, false, cat));
        saveItems();
        refresh();
        if (toQuick) addExtraQuick(name);
        return true;
    }

    /** 把物品加入常用区（持久化，下次打开仍在） */
    private void addExtraQuick(String name) {
        for (String q : QUICK_ITEMS) if (q.equals(name)) return;
        for (String q : quickExtra) if (q.equals(name)) return;
        quickExtra.add(name);
        saveQuickExtra();
        addQuickChip(name);
        Toast.makeText(this, "已加入常用物品", Toast.LENGTH_SHORT).show();
    }

    private void addQuickChip(final String name) {
        Button chip = new Button(this);
        // v1.7 · 常用 chip 按分类淡彩：圆角 16dp 的淡彩底 + 分类深色字
        android.graphics.drawable.GradientDrawable bg = new android.graphics.drawable.GradientDrawable();
        bg.setShape(android.graphics.drawable.GradientDrawable.RECTANGLE);
        bg.setCornerRadius(dp(16));
        int ci = catIndex(categoryFor(name, ""));
        bg.setColor(CAT_BG[ci]);
        bg.setStroke(2, (CAT_FG[ci] & 0x00FFFFFF) | 0x66000000);
        chip.setBackground(bg);
        chip.setText(name);
        chip.setTextColor(CAT_FG[ci]);
        chip.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        int pad = dp(8);
        chip.setPadding(pad, 0, pad, 0);
        chip.setMinHeight(dp(48));
        chip.setMinWidth(dp(48));
        GridLayout.LayoutParams lp = new GridLayout.LayoutParams();
        int m = dp(3);
        lp.setMargins(m, m, m, m);
        chip.setLayoutParams(lp);
        chip.setOnClickListener(v -> { bounce(v); addItem(name, categoryFor(name, ""), false); });
        quickGrid.addView(chip);
    }

    private void deleteItem(final Item item) {
        deletedItem = item;
        deletedPos = items.indexOf(item);
        items.remove(item);
        saveItems();
        refresh();
        TextView tvUndo = findViewById(R.id.tv_undo_text);
        tvUndo.setText("已删除「" + item.name + "」");
        findViewById(R.id.undo_bar).setVisibility(View.VISIBLE);
        undoHandler.removeCallbacks(hideUndoRunnable);
        undoHandler.postDelayed(hideUndoRunnable, 5000);
    }

    // ---------- 刷新：问候提示 + 进度环 + 分类清单 ----------

    private void refresh() {
        int total = items.size();
        int done = 0;
        for (Item it : items) if (it.checked) done++;
        int remaining = total - done;

        // 顶部提示跟着剩余数量走
        if (total == 0) {
            tvTip.setText(getString(R.string.greeting_tip));
        } else if (remaining == 0) {
            tvTip.setText("东西都带齐了，放心出门吧");
        } else {
            tvTip.setText("还差 " + remaining + " 样，检查一下再出门");
        }

        tvProgress.setText("已带 " + done + " / 共 " + total);
        int pct = total == 0 ? 0 : done * 100 / total;
        if (firstRefresh) {
            ringProgress.setProgressImmediate(pct);
            firstRefresh = false;
        } else {
            ringProgress.setProgressAnimated(pct);
        }
        if (total == 0) {
            tvStatus.setText("清单是空的");
            setProgressCard(false);
        } else if (done == total) {
            tvStatus.setText(getString(R.string.all_checked));
            setProgressCard(true);
        } else {
            tvStatus.setText(getString(R.string.not_all, remaining));
            setProgressCard(false);
        }

        buildList();
        updateReminderUI();
    }

    /** 进度卡两种状态：未完成=玻璃底深色字；全部带齐=深绿玻璃底白字 */
    private void setProgressCard(boolean allDone) {
        progressCard.setBackgroundResource(allDone
                ? R.drawable.glass_card_done_bg : R.drawable.glass_card_bg);
        tvStatus.setTextColor(allDone ? Color.WHITE
                : getResources().getColor(R.color.text));
        tvPrepLabel.setTextColor(allDone ? Color.parseColor("#CCFBF1")
                : getResources().getColor(R.color.primary));
        tvProgress.setTextColor(allDone ? Color.parseColor("#CCFBF1")
                : getResources().getColor(R.color.muted_dark));
        ringProgress.setColors(allDone ? Color.parseColor("#1E7A70") : Color.parseColor("#DCE9F5"),
                allDone ? Color.WHITE : getResources().getColor(R.color.primary));
    }

    /** 按分类分组生成清单：分组标题 + 物品行；组内未带在前、已带在后（稳定排序） */
    private void buildList() {
        listContainer.removeAllViews();
        boolean empty = items.isEmpty();
        findViewById(R.id.empty_state).setVisibility(empty ? View.VISIBLE : View.GONE);
        listContainer.setVisibility(empty ? View.GONE : View.VISIBLE);
        if (empty) return;

        Map<String, List<Item>> groups = new LinkedHashMap<>();
        for (String cat : CATEGORIES) groups.put(cat, new ArrayList<Item>());
        for (Item it : items) {
            String cat = categoryFor(it.name, it.cat);
            if (!groups.containsKey(cat)) groups.put(cat, new ArrayList<Item>());
            groups.get(cat).add(it);
        }
        LayoutInflater inflater = LayoutInflater.from(this);
        for (Map.Entry<String, List<Item>> entry : groups.entrySet()) {
            List<Item> group = entry.getValue();
            if (group.isEmpty()) continue;
            Collections.sort(group, new Comparator<Item>() {
                @Override public int compare(Item a, Item b) {
                    return (a.checked ? 1 : 0) - (b.checked ? 1 : 0);
                }
            });
            TextView header = (TextView) inflater.inflate(
                    R.layout.section_header, listContainer, false);
            header.setText(entry.getKey() + " · " + group.size());
            listContainer.addView(header);
            for (Item item : group) {
                listContainer.addView(buildRow(inflater, item));
            }
        }
    }

    private View buildRow(LayoutInflater inflater, final Item item) {
        View row = inflater.inflate(R.layout.item_row, listContainer, false);
        CheckBox cb = row.findViewById(R.id.cb_checked);
        TextView tvName = row.findViewById(R.id.tv_name);
        TextView tvCat = row.findViewById(R.id.tv_cat);
        TextView tvIcon = row.findViewById(R.id.tv_icon);
        Button btnDelete = row.findViewById(R.id.btn_delete);
        Button btnEdit = row.findViewById(R.id.btn_edit);

        tvIcon.setText(item.name.isEmpty() ? "·" : item.name.substring(0, 1));
        tvName.setText(item.name);
        tvCat.setText(categoryFor(item.name, item.cat));
        // v1.7 · 图标圆 + 分类字按分类淡彩
        int ci = catIndex(categoryFor(item.name, item.cat));
        tvIcon.setBackground(catTint(categoryFor(item.name, item.cat)));
        tvIcon.setTextColor(CAT_FG[ci]);
        tvCat.setTextColor(CAT_FG[ci]);
        cb.setOnCheckedChangeListener(null);
        cb.setChecked(item.checked);
        cb.setContentDescription(item.checked
                ? "已带「" + item.name + "」，点按取消"
                : "未带「" + item.name + "」，点按标记为已带");
        tvName.setPaintFlags(item.checked
                ? tvName.getPaintFlags() | Paint.STRIKE_THRU_TEXT_FLAG
                : tvName.getPaintFlags() & ~Paint.STRIKE_THRU_TEXT_FLAG);
        tvName.setAlpha(item.checked ? 0.55f : 1.0f);
        tvCat.setAlpha(item.checked ? 0.55f : 1.0f);
        tvIcon.setAlpha(item.checked ? 0.55f : 1.0f);
        btnDelete.setContentDescription("删除「" + item.name + "」");
        btnEdit.setContentDescription("重命名「" + item.name + "」");

        View.OnClickListener toggle = v -> {
            item.checked = !item.checked;
            saveItems();
            refresh();
        };
        cb.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (item.checked == isChecked) return;
            item.checked = isChecked;
            saveItems();
            refresh();
        });
        row.setOnClickListener(toggle);
        btnEdit.setOnClickListener(v -> openRenameDialog(item));
        row.setOnLongClickListener(v -> {
            openRenameDialog(item);
            return true;
        });
        btnDelete.setOnClickListener(v -> deleteItem(item));
        return row;
    }

    private int dp(int value) {
        return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value,
                getResources().getDisplayMetrics());
    }

    // ---------- 持久化（cat 为可选字段，老数据无 cat 时默认 ""，不丢数据） ----------

    private void loadItems() {
        items = loadItemsStatic(this);
    }

    /** 供 WifiAlertActivity 读取/写回清单（同一 SharedPreferences，同一 JSON 结构）。 */
    static List<Item> loadItemsStatic(Context ctx) {
        List<Item> list = new ArrayList<>();
        SharedPreferences prefs = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        String json = prefs.getString(KEY_ITEMS, "[]");
        try {
            JSONArray arr = new JSONArray(json);
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.getJSONObject(i);
                list.add(new Item(o.optString("name", ""),
                        o.optBoolean("checked", false), o.optString("cat", "")));
            }
        } catch (Exception e) {
            list.clear();
        }
        List<Item> kept = new ArrayList<>();
        for (Item it : list) if (it.name != null && !it.name.trim().isEmpty()) kept.add(it);
        return kept;
    }

    static void saveItemsStatic(Context ctx, List<Item> list) {
        try {
            JSONArray arr = new JSONArray();
            for (Item it : list) {
                JSONObject o = new JSONObject();
                o.put("name", it.name);
                o.put("checked", it.checked);
                o.put("cat", it.cat == null ? "" : it.cat);
                arr.put(o);
            }
            ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                    .edit().putString(KEY_ITEMS, arr.toString()).apply();
        } catch (Exception ignored) { }
    }

    private void saveItems() {
        saveItemsStatic(this, items);
    }

    private void loadQuickExtra() {
        quickExtra.clear();
        SharedPreferences prefs = getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        try {
            JSONArray arr = new JSONArray(prefs.getString(KEY_QUICK_EXTRA, "[]"));
            for (int i = 0; i < arr.length(); i++) {
                String s = arr.optString(i, "");
                if (!s.isEmpty()) quickExtra.add(s);
            }
        } catch (Exception ignored) { }
    }

    private void saveQuickExtra() {
        try {
            JSONArray arr = new JSONArray();
            for (String s : quickExtra) arr.put(s);
            getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                    .edit().putString(KEY_QUICK_EXTRA, arr.toString()).apply();
        } catch (Exception ignored) { }
    }

    /** 供 ReminderReceiver / BootReceiver 读取未带数量 */
    static int countUnchecked(Context ctx) {
        int n = 0;
        try {
            String json = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                    .getString(KEY_ITEMS, "[]");
            JSONArray arr = new JSONArray(json);
            for (int i = 0; i < arr.length(); i++) {
                if (!arr.getJSONObject(i).optBoolean("checked", false)) n++;
            }
        } catch (Exception ignored) { }
        return n;
    }

    static int countTotal(Context ctx) {
        try {
            String json = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                    .getString(KEY_ITEMS, "[]");
            return new JSONArray(json).length();
        } catch (Exception e) {
            return 0;
        }
    }
}
