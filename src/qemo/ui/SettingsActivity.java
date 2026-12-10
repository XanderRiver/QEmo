package qemo.ui;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.CompoundButton;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.Switch;
import android.widget.TextView;

/**
 * QEmo 设置页：跟随系统深浅色的空白背景 + 居中一个开关。
 * 开关打开 = 贴表情面板里也显示「占位图」emoji（本地无资源的那批）。
 */
public class SettingsActivity extends Activity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        FrameLayout root = new FrameLayout(this);

        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER_HORIZONTAL);

        TextView title = new TextView(this);
        title.setText("占位图（空 emoji）");
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        title.setGravity(Gravity.CENTER_VERTICAL);

        TextView hint = new TextView(this);
        hint.setText("打开后连占位图一起显示");
        hint.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        hint.setAlpha(0.6f);
        hint.setGravity(Gravity.CENTER);

        Switch sw = new Switch(this);
        sw.setChecked(SettingsProvider.isShowPlaceholder(this));
        sw.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
                SettingsProvider.setShowPlaceholder(SettingsActivity.this, isChecked);
                try {
                    Intent i = new Intent("qemo.SETTING");
                    i.putExtra("v", isChecked);
                    i.setPackage("com.tencent.mobileqq");
                    sendBroadcast(i);
                } catch (Throwable ignored) {
                }
            }
        });

        int fg = darkBackground() ? 0xFFEDEDED : 0xFF1B1B1B;
        int fgDim = darkBackground() ? 0x99EDEDED : 0x991B1B1B;
        title.setTextColor(fg);
        hint.setTextColor(fgDim);

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        tlp.rightMargin = dp(10);
        row.addView(title, tlp);
        row.addView(sw, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        hlp.topMargin = dp(8);
        box.addView(row, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        box.addView(hint, hlp);

        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT);
        lp.gravity = Gravity.CENTER;
        root.addView(box, lp);
        root.setBackgroundColor(backgroundColor());
        setContentView(root);
    }

    /** ?android:attr/colorBackground，随系统深浅色变化 */
    private boolean darkBackground() {
        int c = backgroundColor();
        int lum = (int) (0.299 * Color.red(c) + 0.587 * Color.green(c) + 0.114 * Color.blue(c));
        return lum < 128;
    }

    private int backgroundColor() {
        TypedValue tv = new TypedValue();
        if (getTheme().resolveAttribute(android.R.attr.colorBackground, tv, true)) {
            if (tv.type >= TypedValue.TYPE_FIRST_COLOR_INT && tv.type <= TypedValue.TYPE_LAST_COLOR_INT) {
                return tv.data;
            }
            try {
                return getResources().getColor(tv.resourceId);
            } catch (Throwable ignored) {
            }
        }
        return Color.BLACK;
    }

    private int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density + 0.5f);
    }
}
