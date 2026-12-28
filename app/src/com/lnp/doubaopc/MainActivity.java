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
import android.text.InputType;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.text.SimpleDateFormat;
import java.util.ArrayDeque;
import java.util.Date;
import java.util.Locale;
import java.util.concurrent.Callable;
import java.util.function.Consumer;

/** 豆包电脑版 · 安卓本地 Linux 容器 控制台 */
public class MainActivity extends Activity {
    private static final int REQ_DEB = 4301;

    private final Handler ui = new Handler(Looper.getMainLooper());
    private final ArrayDeque<String> logs = new ArrayDeque<>();
    private TextView logView;
    private TextView statusView;
    private volatile boolean busy;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        setTitle("豆包电脑版");

        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(Color.parseColor("#0F1115"));
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(14), dp(12), dp(14), dp(24));
        scroll.addView(content);

        TextView title = new TextView(this);
        title.setText("豆包电脑版 · 本地 Linux 容器");
        title.setTextColor(Color.parseColor("#F8FAFC"));
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 19);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        content.addView(title);

        TextView sub = new TextView(this);
        sub.setText("Ubuntu 24.04 arm64 (root chroot) + 桌面(VNC) + adb/fastboot 工具链");
        sub.setTextColor(Color.parseColor("#94A3B8"));
        sub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        sub.setPadding(0, dp(2), 0, dp(6));
        content.addView(sub);

        statusView = new TextView(this);
        statusView.setText("root: 检测中…");
        statusView.setTextColor(Color.parseColor("#CBD5E1"));
        statusView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        statusView.setPadding(dp(10), dp(8), dp(10), dp(8));
        GradientDrawable sg = new GradientDrawable();
        sg.setColor(Color.parseColor("#171B24"));
        sg.setCornerRadius(dp(10));
        statusView.setBackground(sg);
        content.addView(statusView);

        content.addView(mkBtn("① 部署 Ubuntu 容器（首次，约 30MB）", true, v -> deploy()));
        content.addView(mkBtn("② 安装工具链（adb / fastboot / 桌面 / VNC）", true, v -> installTools()));
        content.addView(mkBtn("③ 启动 Linux 桌面（VNC）", true, v -> startDesktop()));
        content.addView(mkBtn("④ 导入豆包 Linux 安装包（.deb）", true, v -> pickDeb()));
        content.addView(mkBtn("⑤ 启动豆包（Linux 版）", true, v -> launchDoubao()));
        content.addView(mkBtnRow("终端 · 容器", v -> openTerm(1), "终端 · 安卓 su", v -> openTerm(0)));
        content.addView(mkBtnRow("无线 ADB", v -> wirelessDialog(), "刷机 · fastboot", v -> flashDialog()));
        content.addView(mkBtn("KSU 模块管理", false, v -> startActivity(new Intent(this, KsuActivity.class))));

        TextView logTitle = new TextView(this);
        logTitle.setText("日志");
        logTitle.setTextColor(Color.parseColor("#94A3B8"));
        logTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        logTitle.setPadding(0, dp(14), 0, dp(4));
        content.addView(logTitle);

        logView = new TextView(this);
        logView.setText("(暂无日志)");
        logView.setTextColor(Color.parseColor("#A5F3FC"));
        logView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10);
        logView.setTypeface(Typeface.MONOSPACE);
        logView.setTextIsSelectable(true);
        logView.setBackgroundColor(Color.parseColor("#0B1020"));
        logView.setPadding(dp(10), dp(8), dp(10), dp(8));
        logView.setMinHeight(dp(220));
        content.addView(logView);

        setContentView(scroll);
        refreshStatus();
    }

    /* ---------- UI helpers ---------- */
    private Button mkBtn(String text, boolean primary, android.view.View.OnClickListener l) {
        Button b = new Button(this);
        b.setText(text);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        b.setTextColor(Color.parseColor("#F1F5F9"));
        b.setAllCaps(false);
        b.setGravity(Gravity.CENTER_VERTICAL | Gravity.LEFT);
        b.setPadding(dp(14), 0, dp(14), 0);
        GradientDrawable g = new GradientDrawable();
        g.setColor(Color.parseColor(primary ? "#1D4ED8" : "#1E293B"));
        g.setCornerRadius(dp(12));
        b.setBackground(g);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(46));
        lp.topMargin = dp(8);
        b.setLayoutParams(lp);
        b.setOnClickListener(l);
        return b;
    }

    private LinearLayout mkBtnRow(String t1, android.view.View.OnClickListener l1, String t2, android.view.View.OnClickListener l2) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rlp.topMargin = dp(8);
        row.setLayoutParams(rlp);

        Button b1 = mkBtn(t1, false, l1);
        LinearLayout.LayoutParams lp1 = new LinearLayout.LayoutParams(0, dp(46), 1f);
        b1.setLayoutParams(lp1);
        Button b2 = mkBtn(t2, false, l2);
        LinearLayout.LayoutParams lp2 = new LinearLayout.LayoutParams(0, dp(46), 1f);
        lp2.leftMargin = dp(8);
        b2.setLayoutParams(lp2);
        b1.setTextSize(13);
        b2.setTextSize(13);
        row.addView(b1);
        row.addView(b2);
        return row;
    }

    private int dp(int v) {
        return (int) (getResources().getDisplayMetrics().density * v + 0.5f);
    }

    private void toast(String s) {
        Toast.makeText(this, s, Toast.LENGTH_SHORT).show();
    }

    /* ---------- 日志 ---------- */
    private void append(String s) {
        if (s == null || s.trim().isEmpty()) return;
        String ts = new SimpleDateFormat("HH:mm:ss", Locale.US).format(new Date());
        synchronized (logs) {
            for (String line : s.split("\n")) {
                logs.addLast(ts + " " + line);
            }
            while (logs.size() > 260) logs.removeFirst();
        }
        ui.post(this::renderLog);
    }

    private void renderLog() {
        StringBuilder sb = new StringBuilder();
        synchronized (logs) {
            for (String l : logs) sb.append(l).append('\n');
        }
        logView.setText(sb.length() == 0 ? "(暂无日志)" : sb.toString());
    }

    private static String clip(String s, int n) {
        if (s == null) return "";
        return s.length() > n ? s.substring(0, n) + "…" : s;
    }

    private String readAsset(String name) throws Exception {
        InputStream in = getAssets().open(name);
        ByteArrayOutputStream bo = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int n;
        while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
        in.close();
        return new String(bo.toByteArray(), "UTF-8");
    }

    /* ---------- 状态 ---------- */
    private void refreshStatus() {
        new Thread(() -> {
            boolean root = false;
            try {
                Sh.Result r = Sh.run("id -u", 60000);
                root = r.code == 0 && "0".equals(r.out.trim());
            } catch (Exception ignored) {
            }
            String q = "[ -x " + Sh.LINUX_ROOTFS + "/usr/bin/bash ] || [ -x " + Sh.LINUX_ROOTFS + "/bin/bash ]";
            boolean rootfs = root && Sh.run(q + " && echo Y").out.contains("Y");
            boolean tools = rootfs && Sh.run("[ -x " + Sh.LINUX_ROOTFS + "/usr/bin/adb ] && echo Y").out.contains("Y");
            boolean doubao = rootfs && !Sh.run("ls " + Sh.LINUX_ROOTFS + "/usr/share/applications/ 2>/dev/null | grep -i doubao | head -1").out.trim().isEmpty();
            String st = "root: " + (root ? "✓ 已授权" : "✗ 未授权") +
                    "   容器: " + (rootfs ? "✓ 已部署" : "✗ 未部署") + "\n" +
                    "工具链: " + (tools ? "✓ 已安装" : "✗ 未安装") +
                    "   豆包: " + (doubao ? "✓ 已安装" : "✗ 未安装");
            ui.post(() -> statusView.setText(st));
        }).start();
    }

    /* ---------- 任务框架 ---------- */
    private void runAsync(String title, Callable<Sh.Result> job, Consumer<Sh.Result> done) {
        if (busy) {
            toast("还有任务在跑，稍等…");
            return;
        }
        busy = true;
        append("▶ " + title);
        new Thread(() -> {
            Sh.Result r;
            try {
                r = job.call();
            } catch (Exception e) {
                r = new Sh.Result();
                r.code = -1;
                r.err = String.valueOf(e);
            }
            final Sh.Result fr = r;
            ui.post(() -> {
                busy = false;
                append(clip(fr.out, 5000));
                if (!fr.err.isEmpty()) append("[stderr] " + clip(fr.err, 1200));
                append("exit=" + fr.code + (fr.timeout ? "（超时）" : ""));
                if (done != null) done.accept(fr);
                refreshStatus();
            });
        }).start();
    }

    /* ---------- 按钮动作 ---------- */
    private static final String[] ROOTFS_URLS = {
            "https://mirrors.ustc.edu.cn/ubuntu-cdimage/ubuntu-base/releases/24.04/release/ubuntu-base-24.04.5-base-arm64.tar.gz",
            "https://mirrors.tuna.tsinghua.edu.cn/ubuntu-cdimage/ubuntu-base/releases/24.04/release/ubuntu-base-24.04.5-base-arm64.tar.gz",
            "https://mirrors.aliyun.com/ubuntu-cdimage/ubuntu-base/releases/24.04/release/ubuntu-base-24.04.5-base-arm64.tar.gz",
            "https://cdimage.ubuntu.com/ubuntu-base/releases/24.04/release/ubuntu-base-24.04.5-base-arm64.tar.gz"
    };

    private void deploy() {
        if (busy) {
            toast("还有任务在跑，稍等…");
            return;
        }
        busy = true;
        append("▶ 部署 Ubuntu 容器");
        new Thread(() -> {
            Sh.Result r = new Sh.Result();
            try {
                Sh.Result chk = Sh.run("[ -s " + Sh.LINUX_ROOT + "/base.tar.gz ] && echo HAVE || echo NO");
                if (!chk.out.contains("HAVE")) {
                    File dst = new File(getCacheDir(), "base.tar.gz");
                    boolean ok = false;
                    for (String u : ROOTFS_URLS) {
                        try {
                            append("下载 " + u);
                            download(u, dst);
                            ok = true;
                            break;
                        } catch (Exception e) {
                            append("  失败: " + e.getMessage());
                        }
                    }
                    if (!ok) throw new Exception("所有 rootfs 镜像都下载失败");
                    Sh.Result cp = Sh.run("mkdir -p " + Sh.LINUX_ROOT + " && cp " + Sh.sq(dst.getAbsolutePath()) + " " + Sh.LINUX_ROOT + "/base.tar.gz && echo COPIED", 60000);
                    append(cp.out);
                    if (!cp.out.contains("COPIED")) throw new Exception("复制 rootfs 到 /data/local/tmp 失败");
                    dst.delete();
                }
                r = Sh.run(readAsset("setup.sh"), 600000);
            } catch (Exception e) {
                r.code = -1;
                r.err = String.valueOf(e);
            }
            final Sh.Result fr = r;
            ui.post(() -> {
                busy = false;
                append(clip(fr.out, 5000));
                if (!fr.err.isEmpty()) append("[stderr] " + clip(fr.err, 1200));
                append("exit=" + fr.code + (fr.timeout ? "（超时）" : ""));
                refreshStatus();
            });
        }).start();
    }

    private void download(String url, File dst) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(20000);
        c.setReadTimeout(30000);
        c.setInstanceFollowRedirects(true);
        c.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android) DoubaoPC");
        int code = c.getResponseCode();
        if (code != 200) throw new Exception("HTTP " + code);
        long total = c.getContentLengthLong();
        InputStream in = c.getInputStream();
        FileOutputStream fo = new FileOutputStream(dst);
        byte[] buf = new byte[65536];
        long got = 0, last = 0;
        int n;
        while ((n = in.read(buf)) > 0) {
            fo.write(buf, 0, n);
            got += n;
            if (got - last > 5 * 1024 * 1024) {
                last = got;
                append("  " + (got / 1048576) + " MB / " + (total / 1048576) + " MB");
            }
        }
        in.close();
        fo.close();
        append("下载完成: " + (got / 1048576) + " MB");
    }

    private void installTools() {
        runAsync("容器内 apt 安装工具链（adb/fastboot/xvfb/x11vnc/xdotool…）", () -> {
            try {
                Sh.mounts();
                return Sh.chroot(readAsset("tools.sh"), 1200000);
            } catch (Exception e) {
                Sh.Result r = new Sh.Result();
                r.code = -1;
                r.err = String.valueOf(e);
                return r;
            }
        }, r -> {
            if (r.out.contains("TOOLS_DONE")) toast("工具链安装完成");
        });
    }

    private void startDesktop() {
        runAsync("启动 Xvfb + openbox + x11vnc", () -> {
            try {
                Sh.mounts();
                return Sh.chroot(readAsset("desktop.sh"), 60000);
            } catch (Exception e) {
                Sh.Result r = new Sh.Result();
                r.code = -1;
                r.err = String.valueOf(e);
                return r;
            }
        }, r -> {
            if (r.out.contains("VNC_OK")) {
                startActivity(new Intent(this, VncActivity.class));
            } else {
                toast("桌面启动失败，看日志（先执行 ①②）");
            }
        });
    }

    private void launchDoubao() {
        runAsync("启动豆包（Linux 版）", () -> {
            try {
                Sh.mounts();
                return Sh.chroot(readAsset("launch_doubao.sh"), 30000);
            } catch (Exception e) {
                Sh.Result r = new Sh.Result();
                r.code = -1;
                r.err = String.valueOf(e);
                return r;
            }
        }, r -> {
            if (r.out.contains("NO_DOUBAO")) {
                toast("还没装豆包：先点 ④ 导入麒麟的 app.web.doubao deb");
            } else if (r.out.contains("LAUNCHED")) {
                toast("已启动，打开 ③ 桌面查看");
            }
        });
    }

    private void pickDeb() {
        try {
            Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            i.addCategory(Intent.CATEGORY_OPENABLE);
            i.setType("*/*");
            startActivityForResult(i, REQ_DEB);
        } catch (Exception e) {
            toast("打不开文件选择器: " + e);
        }
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req != REQ_DEB || res != RESULT_OK || data == null || data.getData() == null) return;
        final Uri uri = data.getData();
        final java.io.File tmp = new java.io.File(getCacheDir(), "doubao.deb");
        new Thread(() -> {
            try {
                InputStream in = getContentResolver().openInputStream(uri);
                java.io.FileOutputStream fo = new java.io.FileOutputStream(tmp);
                byte[] buf = new byte[8192];
                int n;
                while (in != null && (n = in.read(buf)) > 0) fo.write(buf, 0, n);
                if (in != null) in.close();
                fo.close();
            } catch (Exception e) {
                append("读取文件失败: " + e);
                return;
            }
            runAsync("安装 .deb（apt-get install ./doubao.deb）", () -> {
                Sh.Result c = Sh.run("cp " + Sh.sq(tmp.getAbsolutePath()) + " " + Sh.LINUX_ROOT + "/incoming.deb && echo COPIED", 30000);
                if (!c.out.contains("COPIED")) return c;
                Sh.mounts();
                return Sh.chroot("export DEBIAN_FRONTEND=noninteractive; " +
                        "apt-get install -y /mnt/host/incoming.deb || (dpkg -i /mnt/host/incoming.deb; apt-get install -fy -y) " +
                        "; ls /usr/share/applications | grep -i doubao", 600000);
            }, r -> refreshStatus());
        }).start();
    }

    private void openTerm(int mode) {
        Intent i = new Intent(this, TermActivity.class);
        i.putExtra("mode", mode);
        startActivity(i);
    }

    /* ---------- 无线 ADB ---------- */
    private void wirelessDialog() {
        final String[] items = {"adb pair（配对码配对）", "adb connect（IP:端口）", "adb devices", "本机无线调试怎么连？"};
        new AlertDialog.Builder(this).setTitle("无线 ADB（容器内 adb）")
                .setItems(items, (d, w) -> {
                    if (w == 0) pairDialog();
                    else if (w == 1) connectDialog();
                    else if (w == 2) runAsync("adb devices", () -> Sh.chroot("adb devices", 30000), null);
                    else {
                        new AlertDialog.Builder(this).setTitle("本机无线调试")
                                .setMessage("1. 手机 设置 → 开发者选项 → 无线调试，打开开关\n" +
                                        "2. 点「使用配对码配对设备」→ 看到 IP:端口 和 6 位配对码\n" +
                                        "3. 点上面「adb pair」填进去\n" +
                                        "4. 回到无线调试主页，看 IP:端口，点「adb connect」（本机可用 127.0.0.1:端口）\n" +
                                        "5. adb devices 出现 device 即可用 adb shell / 装应用 / 刷机")
                                .setPositiveButton("好", null).show();
                    }
                }).show();
    }

    private EditText et(String hint, int type) {
        EditText e = new EditText(this);
        e.setHint(hint);
        e.setTextSize(13);
        e.setInputType(type);
        e.setTextColor(Color.parseColor("#111827"));
        return e;
    }

    private void pairDialog() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(22), dp(10), dp(22), 0);
        final EditText host = et("IP:端口  例如 192.168.1.5:37001", InputType.TYPE_CLASS_TEXT);
        final EditText code = et("6 位配对码", InputType.TYPE_CLASS_TEXT);
        box.addView(host);
        box.addView(code);
        new AlertDialog.Builder(this).setTitle("adb pair")
                .setView(box)
                .setPositiveButton("配对", (d, w) -> {
                    final String hp = host.getText().toString().trim();
                    final String cd = code.getText().toString().trim();
                    if (hp.isEmpty() || cd.isEmpty()) return;
                    runAsync("adb pair", () -> Sh.chroot("adb pair " + Sh.sq(hp) + " " + Sh.sq(cd), 40000), null);
                })
                .setNegativeButton("取消", null).show();
    }

    private void connectDialog() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(22), dp(10), dp(22), 0);
        final EditText host = et("IP:端口  例如 192.168.1.5:37001 / 127.0.0.1:37001", InputType.TYPE_CLASS_TEXT);
        box.addView(host);
        new AlertDialog.Builder(this).setTitle("adb connect")
                .setView(box)
                .setPositiveButton("连接", (d, w) -> {
                    final String hp = host.getText().toString().trim();
                    if (hp.isEmpty()) return;
                    runAsync("adb connect", () -> Sh.chroot("adb connect " + Sh.sq(hp) + "; adb devices", 40000), null);
                })
                .setNegativeButton("取消", null).show();
    }

    /* ---------- 刷机 ---------- */
    private void flashDialog() {
        final String[] items = {"adb devices（查已连接设备）", "fastboot devices（查 fastboot 设备）",
                "adb reboot bootloader（重启到 fastboot）", "fastboot reboot（重启设备）",
                "USB 授权（chmod -R 666 /dev/bus/usb）", "查看 /dev/bus/usb"};
        new AlertDialog.Builder(this).setTitle("刷机 · fastboot（容器内）")
                .setItems(items, (d, w) -> {
                    if (w == 0) runAsync("adb devices", () -> Sh.chroot("adb devices", 30000), null);
                    else if (w == 1) runAsync("fastboot devices", () -> Sh.chroot("fastboot devices", 30000), null);
                    else if (w == 2) runAsync("adb reboot bootloader", () -> Sh.chroot("adb reboot bootloader", 30000), null);
                    else if (w == 3) runAsync("fastboot reboot", () -> Sh.chroot("fastboot reboot", 30000), null);
                    else if (w == 4) runAsync("USB 授权", () -> Sh.run("chmod -R 666 /dev/bus/usb 2>/dev/null; ls -l /dev/bus/usb 2>/dev/null | head -20", 15000), null);
                    else runAsync("/dev/bus/usb", () -> Sh.run("ls -lR /dev/bus/usb 2>/dev/null | head -40", 15000), null);
                }).show();
    }
}
