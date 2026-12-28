package com.lnp.doubaopc;

import android.app.Activity;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.util.TypedValue;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** 终端：容器 chroot 或安卓 su */
public class TermActivity extends Activity {
    private int mode = 1; // 1 = 容器 chroot, 0 = 安卓 su
    private TextView outView;
    private TextView modeBtn;
    private EditText input;
    private final StringBuilder buf = new StringBuilder();
    private final Handler ui = new Handler(Looper.getMainLooper());
    private volatile boolean busy;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        mode = getIntent().getIntExtra("mode", 1);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.parseColor("#05070D"));

        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setBackgroundColor(Color.parseColor("#161A22"));
        top.setPadding(dp(8), dp(6), dp(8), dp(6));

        modeBtn = new TextView(this);
        modeBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        modeBtn.setTextColor(Color.parseColor("#E2E8F0"));
        modeBtn.setPadding(dp(10), dp(8), dp(10), dp(8));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Color.parseColor("#1E293B"));
        bg.setCornerRadius(dp(8));
        modeBtn.setBackground(bg);
        modeBtn.setOnClickListener(v -> toggleMode());
        top.addView(modeBtn);

        TextView clear = new TextView(this);
        clear.setText("清屏");
        clear.setTextColor(Color.parseColor("#94A3B8"));
        clear.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        clear.setPadding(dp(14), dp(8), dp(10), dp(8));
        clear.setOnClickListener(v -> {
            buf.setLength(0);
            outView.setText("");
        });
        top.addView(clear);
        root.addView(top);

        ScrollView sv = new ScrollView(this);
        outView = new TextView(this);
        outView.setTextColor(Color.parseColor("#4ADE80"));
        outView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        outView.setTypeface(Typeface.MONOSPACE);
        outView.setTextIsSelectable(true);
        outView.setPadding(dp(10), dp(8), dp(10), dp(8));
        sv.addView(outView);
        root.addView(sv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        LinearLayout bottom = new LinearLayout(this);
        bottom.setOrientation(LinearLayout.HORIZONTAL);
        bottom.setBackgroundColor(Color.parseColor("#161A22"));
        bottom.setPadding(dp(6), dp(6), dp(6), dp(6));
        input = new EditText(this);
        input.setHint("输入命令");
        input.setHintTextColor(Color.parseColor("#64748B"));
        input.setTextColor(Color.WHITE);
        input.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        input.setSingleLine(true);
        input.setTypeface(Typeface.MONOSPACE);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        input.setImeOptions(EditorInfo.IME_ACTION_SEND);
        bottom.addView(input, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        Button run = new Button(this);
        run.setText("运行");
        run.setAllCaps(false);
        run.setTextSize(13);
        run.setTextColor(Color.WHITE);
        GradientDrawable rbg = new GradientDrawable();
        rbg.setColor(Color.parseColor("#1D4ED8"));
        rbg.setCornerRadius(dp(8));
        run.setBackground(rbg);
        run.setOnClickListener(v -> submit());
        bottom.addView(run);
        root.addView(bottom);

        setContentView(root);
        updateModeBtn();
        append(mode == 1 ? "容器 chroot 终端（Ubuntu 24.04 arm64）。例: apt update / adb devices / ls /sdcard"
                : "安卓 su 终端。例: id / getprop ro.product.model / ls /data/adb/modules");
        input.setOnEditorActionListener((v, actionId, e) -> {
            submit();
            return true;
        });
    }

    private void toggleMode() {
        mode = 1 - mode;
        updateModeBtn();
        append("切换到: " + (mode == 1 ? "容器 chroot" : "安卓 su"));
    }

    private void updateModeBtn() {
        modeBtn.setText(mode == 1 ? "模式: 容器 chroot" : "模式: 安卓 su");
    }

    private void submit() {
        final String cmd = input.getText().toString().trim();
        if (cmd.isEmpty() || busy) return;
        input.setText("");
        busy = true;
        append("$ " + cmd);
        new Thread(() -> {
            Sh.Result r;
            if (mode == 1) {
                Sh.mounts();
                r = Sh.chroot(cmd, 180000);
            } else {
                r = Sh.run(cmd, 180000);
            }
            final Sh.Result fr = r;
            ui.post(() -> {
                busy = false;
                if (!fr.out.isEmpty()) append(fr.out);
                if (!fr.err.isEmpty()) append("[stderr] " + fr.err);
                append("[exit " + fr.code + "]");
            });
        }).start();
    }

    private void append(String s) {
        if (s == null) return;
        buf.append(s).append('\n');
        if (buf.length() > 200000) buf.delete(0, buf.length() - 150000);
        outView.setText(buf.toString());
    }

    private int dp(int v) {
        return (int) (getResources().getDisplayMetrics().density * v + 0.5f);
    }
}
