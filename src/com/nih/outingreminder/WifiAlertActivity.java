package com.nih.outingreminder;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/**
 * v1.3 · 断开 WiFi 强提醒全屏弹窗。
 * 锁屏也能亮屏弹出：setShowWhenLocked / setTurnScreenOn + FLAG_KEEP_SCREEN_ON。
 * 进入即开始震动+响铃+闪光（AlertPlayer），直到用户点掉、或在弹窗里把未带项
 * 全部勾完（自动停掉三件套并显示“可以出门了”）为止。
 * 未带物品带勾选框，点一下直接勾选为已带，实时更新还差数，数据写回
 * SharedPreferences，主界面清单同步变化。
 */
public class WifiAlertActivity extends Activity {

    static final String EXTRA_TEST = "extra_test";

    private LinearLayout listContainer;
    private TextView tvRemaining, tvDone;
    private Button btnDone, btnOpenList;
    private List<MainActivity.Item> items = new ArrayList<>();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        // 锁屏亮屏弹出
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true);
            setTurnScreenOn(true);
        } else {
            getWindow().addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED
                    | WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
                    | WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        }
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        setContentView(R.layout.activity_wifi_alert);

        listContainer = findViewById(R.id.alert_list_container);
        tvRemaining = findViewById(R.id.tv_alert_remaining);
        tvDone = findViewById(R.id.tv_alert_done);
        btnDone = findViewById(R.id.btn_alert_done);
        btnOpenList = findViewById(R.id.btn_alert_open_list);

        btnDone.setOnClickListener(v -> stopAndFinish());
        btnOpenList.setOnClickListener(v -> {
            AlertPlayer.stop(this);
            Intent intent = new Intent(this, MainActivity.class);
            intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
            intent.putExtra(MainActivity.EXTRA_SHOW_PAGE, MainActivity.PAGE_LIST);
            startActivity(intent);
            finish();
        });

        refreshList();
        // 进入即开始强提醒三件套
        AlertPlayer.start(this);
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        refreshList();
        AlertPlayer.start(this);
    }

    @Override
    public void onBackPressed() {
        stopAndFinish();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        AlertPlayer.stop(this);
    }

    private void stopAndFinish() {
        AlertPlayer.stop(this);
        finish();
    }

    /** 从 SharedPreferences 读最新清单，重建未带列表与还差数。 */
    private void refreshList() {
        items = MainActivity.loadItemsStatic(this);
        int total = items.size();
        int unchecked = 0;
        for (MainActivity.Item it : items) if (!it.checked) unchecked++;

        listContainer.removeAllViews();
        if (unchecked == 0) {
            // 全部带齐：自动停掉响铃/震动/闪光，显示完成态
            AlertPlayer.stop(this);
            tvDone.setVisibility(View.VISIBLE);
            tvRemaining.setText("✓ 全部带齐，可以出门了");
            btnDone.setText("知道了，出门吧");
            btnOpenList.setVisibility(View.GONE);
            return;
        }
        tvDone.setVisibility(View.GONE);
        btnOpenList.setVisibility(View.VISIBLE);
        btnDone.setText("都带齐了，知道了");
        tvRemaining.setText("还差 " + unchecked + " 样没带（共 " + total + " 样）");

        for (final MainActivity.Item item : items) {
            if (item.checked) continue;
            final CheckBox cb = new CheckBox(this);
            cb.setText(item.name);
            cb.setTextSize(18);
            cb.setTextColor(getResources().getColor(R.color.text));
            cb.setMinHeight(dp(56));
            cb.setMinWidth(48);
            cb.setPadding(dp(8), 0, dp(8), 0);
            cb.setOnCheckedChangeListener((buttonView, isChecked) -> {
                if (!isChecked) return;
                item.checked = true;
                MainActivity.saveItemsStatic(WifiAlertActivity.this, items);
                refreshList();
            });
            listContainer.addView(cb);
        }
    }

    private int dp(int value) {
        return (int) (value * getResources().getDisplayMetrics().density + 0.5f);
    }
}
