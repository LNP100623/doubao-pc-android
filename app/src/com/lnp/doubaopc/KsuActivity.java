package com.lnp.doubaopc;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AbsListView;
import android.widget.BaseAdapter;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;

/** KernelSU 模块管理页 */
public class KsuActivity extends Activity {
    private static final int REQ_ZIP = 4201;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private final List<Ksu.Module> data = new ArrayList<>();
    private ListView listView;
    private TextView title;
    private TextView footer;
    private ModuleAdapter adapter;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.parseColor("#0F1115"));

        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.setPadding(dp(16), dp(10), dp(10), dp(10));
        top.setBackgroundColor(Color.parseColor("#161A22"));

        title = new TextView(this);
        title.setText("KSU 模块");
        title.setTextColor(Color.parseColor("#F8FAFC"));
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        top.addView(title);

        Button install = topBtn("安装 ZIP");
        install.setOnClickListener(v -> pickZip());
        top.addView(install);

        Button refresh = topBtn("刷新");
        refresh.setOnClickListener(v -> refresh());
        top.addView(refresh);
        root.addView(top);

        footer = new TextView(this);
        footer.setTextColor(Color.parseColor("#94A3B8"));
        footer.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        footer.setPadding(dp(16), dp(8), dp(16), dp(8));
        root.addView(footer);

        listView = new ListView(this);
        listView.setDivider(null);
        listView.setDividerHeight(dp(8));
        listView.setPadding(dp(10), dp(2), dp(10), dp(10));
        listView.setClipToPadding(false);
        listView.setBackgroundColor(Color.parseColor("#0F1115"));
        adapter = new ModuleAdapter();
        listView.setAdapter(adapter);
        listView.setOnItemClickListener((p, v, pos, id) -> onModuleClick(data.get(pos)));
        listView.setOnItemLongClickListener((p, v, pos, id) -> {
            onModuleLongClick(data.get(pos));
            return true;
        });
        root.addView(listView, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        setContentView(root);
        refresh();
    }

    private void refresh() {
        new Thread(() -> {
            boolean root = Ksu.rootOk();
            List<Ksu.Module> list = root ? Ksu.list() : new ArrayList<>();
            ui.post(() -> {
                data.clear();
                data.addAll(list);
                adapter.notifyDataSetChanged();
                title.setText("KSU 模块 · " + list.size());
                footer.setText(root
                        ? "点击模块切换启用/禁用（重启后生效）· 长按更多操作"
                        : "未获取 root：请在 KernelSU 管理器中给「豆包电脑版」授权，然后点刷新");
            });
        }).start();
    }

    private void onModuleClick(Ksu.Module m) {
        boolean enable = m.disabled;
        String act = enable ? "启用" : "禁用";
        new AlertDialog.Builder(this)
                .setTitle(act + "模块")
                .setMessage(m.displayName() + " (" + m.id + ")\n\n" + act + "后需要重启生效。")
                .setPositiveButton("确定", (d, w) -> {
                    new Thread(() -> {
                        Sh.Result r = Ksu.setEnabled(m.id, enable);
                        ui.post(() -> {
                            Toast.makeText(this, r.code == 0 ? ("已" + act + "，重启后生效") : ("失败: " + r.err), Toast.LENGTH_SHORT).show();
                            refresh();
                        });
                    }).start();
                })
                .setNegativeButton("取消", null)
                .show();
    }

    private void onModuleLongClick(Ksu.Module m) {
        String[] items = {"启用 / 禁用", "卸载模块（重启生效）", "取消"};
        new AlertDialog.Builder(this)
                .setTitle(m.displayName())
                .setItems(items, (d, which) -> {
                    if (which == 0) {
                        onModuleClick(m);
                    } else if (which == 1) {
                        new AlertDialog.Builder(this)
                                .setTitle("卸载模块")
                                .setMessage("确定卸载 " + m.id + " ？\n重启后模块目录会被移除。")
                                .setPositiveButton("卸载", (d2, w2) -> new Thread(() -> {
                                    Sh.Result r = Ksu.uninstall(m.id);
                                    ui.post(() -> {
                                        Toast.makeText(this, "已标记卸载，重启后生效", Toast.LENGTH_SHORT).show();
                                        refresh();
                                    });
                                }).start())
                                .setNegativeButton("取消", null)
                                .show();
                    }
                })
                .show();
    }

    private void pickZip() {
        try {
            Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            i.addCategory(Intent.CATEGORY_OPENABLE);
            i.setType("*/*");
            startActivityForResult(i, REQ_ZIP);
        } catch (Exception e) {
            Toast.makeText(this, "无法打开文件选择器: " + e, Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != REQ_ZIP) return;
        if (resultCode != RESULT_OK || data == null || data.getData() == null) return;
        final Uri uri = data.getData();
        final File dst = new File(getCacheDir(), "module_install.zip");
        new Thread(() -> {
            String err = null;
            try {
                InputStream in = getContentResolver().openInputStream(uri);
                OutputStream out = new FileOutputStream(dst);
                byte[] buf = new byte[8192];
                int n;
                while (in != null && (n = in.read(buf)) > 0) out.write(buf, 0, n);
                if (in != null) in.close();
                out.close();
            } catch (Exception e) {
                err = String.valueOf(e);
            }
            if (err != null) {
                final String fe = err;
                ui.post(() -> Toast.makeText(this, "读取 ZIP 失败: " + fe, Toast.LENGTH_SHORT).show());
                return;
            }
            Sh.Result r = Ksu.install(dst.getAbsolutePath());
            final String msg = (r.out + "\n" + r.err).trim();
            ui.post(() -> {
                new AlertDialog.Builder(this)
                        .setTitle("安装结果")
                        .setMessage(TextUtils.isEmpty(msg) ? ("code=" + r.code) : msg)
                        .setPositiveButton("好", (d, w) -> refresh())
                        .show();
            });
        }).start();
    }

    private Button topBtn(String text) {
        Button b = new Button(this);
        b.setText(text);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        b.setTextColor(Color.parseColor("#E2E8F0"));
        b.setAllCaps(false);
        b.setPadding(dp(10), 0, dp(10), 0);
        b.setBackground(makeBg("#1E2633", 10, "#2B3648"));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(34));
        lp.leftMargin = dp(6);
        b.setLayoutParams(lp);
        return b;
    }

    private GradientDrawable makeBg(String color, int radiusDp, String stroke) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(Color.parseColor(color));
        g.setCornerRadius(dp(radiusDp));
        if (stroke != null) g.setStroke(dp(1), Color.parseColor(stroke));
        return g;
    }

    private int dp(int v) {
        return (int) (getResources().getDisplayMetrics().density * v + 0.5f);
    }

    private class ModuleAdapter extends BaseAdapter {
        @Override
        public int getCount() {
            return data.size();
        }

        @Override
        public Object getItem(int position) {
            return data.get(position);
        }

        @Override
        public long getItemId(int position) {
            return position;
        }

        @Override
        public View getView(int position, View convertView, ViewGroup parent) {
            Ksu.Module m = data.get(position);
            LinearLayout box = new LinearLayout(KsuActivity.this);
            box.setOrientation(LinearLayout.VERTICAL);
            box.setPadding(dp(14), dp(12), dp(14), dp(12));
            GradientDrawable bg = new GradientDrawable();
            bg.setColor(Color.parseColor("#171B24"));
            bg.setCornerRadius(dp(12));
            bg.setStroke(1, Color.parseColor("#232A36"));
            box.setBackground(bg);
            box.setLayoutParams(new AbsListView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

            TextView name = new TextView(KsuActivity.this);
            name.setText(m.displayName() + (TextUtils.isEmpty(m.version) ? "" : "  v" + m.version));
            name.setTextColor(Color.parseColor("#F1F5F9"));
            name.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
            name.setTypeface(Typeface.DEFAULT_BOLD);
            box.addView(name);

            TextView sub = new TextView(KsuActivity.this);
            sub.setText(m.id + (TextUtils.isEmpty(m.author) ? "" : "  ·  " + m.author));
            sub.setTextColor(Color.parseColor("#94A3B8"));
            sub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
            sub.setPadding(0, dp(2), 0, 0);
            box.addView(sub);

            TextView state = new TextView(KsuActivity.this);
            String s;
            int color;
            if (m.remove) {
                s = "✕ 待卸载（重启后移除）";
                color = Color.parseColor("#F87171");
            } else if (m.disabled) {
                s = "○ 已禁用";
                color = Color.parseColor("#94A3B8");
            } else {
                s = "● 已启用";
                color = Color.parseColor("#4ADE80");
            }
            state.setText(s);
            state.setTextColor(color);
            state.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
            state.setPadding(0, dp(4), 0, 0);
            box.addView(state);

            if (!TextUtils.isEmpty(m.desc)) {
                TextView desc = new TextView(KsuActivity.this);
                desc.setText(m.desc);
                desc.setTextColor(Color.parseColor("#64748B"));
                desc.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
                desc.setMaxLines(2);
                desc.setEllipsize(TextUtils.TruncateAt.END);
                desc.setPadding(0, dp(2), 0, 0);
                box.addView(desc);
            }
            return box;
        }
    }
}
