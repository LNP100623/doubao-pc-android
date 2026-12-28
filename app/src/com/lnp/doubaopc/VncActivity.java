package com.lnp.doubaopc;

import android.app.Activity;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.util.Base64;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.Socket;

/** 极简 VNC(RFB 3.8) 客户端：连 127.0.0.1:5901，看/操作容器里的 Linux 桌面 */
public class VncActivity extends Activity {
    private VncView view;
    private EditText input;
    private TextView tip;
    private volatile Socket sock;
    private volatile OutputStream out;
    private volatile boolean running = true;
    private volatile Bitmap fb;
    private volatile int fbW = 0, fbH = 0;
    private final Handler ui = new Handler(Looper.getMainLooper());

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.BLACK);

        view = new VncView(this);
        root.addView(view, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        tip = new TextView(this);
        tip.setText("连接中 127.0.0.1:5901 …");
        tip.setTextColor(Color.parseColor("#CBD5E1"));
        tip.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        tip.setPadding(dp(10), dp(4), dp(10), dp(4));
        tip.setBackgroundColor(Color.parseColor("#161A22"));
        root.addView(tip);

        LinearLayout bar1 = new LinearLayout(this);
        bar1.setOrientation(LinearLayout.HORIZONTAL);
        bar1.setBackgroundColor(Color.parseColor("#161A22"));
        bar1.setPadding(dp(6), dp(4), dp(6), 2);
        input = new EditText(this);
        input.setHint("输入文本（中文走 xdotool）");
        input.setHintTextColor(Color.parseColor("#64748B"));
        input.setTextColor(Color.WHITE);
        input.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        input.setSingleLine(true);
        input.setInputType(InputType.TYPE_CLASS_TEXT);
        bar1.addView(input, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        bar1.addView(smallBtn("输入", v -> sendText()));
        root.addView(bar1);

        HorizontalScrollView hs = new HorizontalScrollView(this);
        hs.setHorizontalScrollBarEnabled(false);
        hs.setBackgroundColor(Color.parseColor("#161A22"));
        LinearLayout bar2 = new LinearLayout(this);
        bar2.setOrientation(LinearLayout.HORIZONTAL);
        bar2.setPadding(dp(6), 0, dp(6), dp(4));
        bar2.addView(smallBtn("Enter", v -> sendKeyTap(0xff0d)));
        bar2.addView(smallBtn("⌫", v -> sendKeyTap(0xff08)));
        bar2.addView(smallBtn("Tab", v -> sendKeyTap(0xff09)));
        bar2.addView(smallBtn("Esc", v -> sendKeyTap(0xff1b)));
        bar2.addView(smallBtn("Ctrl+V", v -> sendCtrlV()));
        bar2.addView(smallBtn("←", v -> sendKeyTap(0xff51)));
        bar2.addView(smallBtn("↑", v -> sendKeyTap(0xff52)));
        bar2.addView(smallBtn("↓", v -> sendKeyTap(0xff54)));
        bar2.addView(smallBtn("→", v -> sendKeyTap(0xff53)));
        bar2.addView(smallBtn("Ctrl+C", v -> sendCtrl(0x63)));
        hs.addView(bar2);
        root.addView(hs);

        setContentView(root);
        connect();
    }

    private Button smallBtn(String t, View.OnClickListener l) {
        Button b = new Button(this);
        b.setText(t);
        b.setAllCaps(false);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        b.setTextColor(Color.parseColor("#E2E8F0"));
        b.setPadding(dp(8), 0, dp(8), 0);
        GradientDrawable g = new GradientDrawable();
        g.setColor(Color.parseColor("#1E293B"));
        g.setCornerRadius(dp(8));
        b.setBackground(g);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(34));
        lp.leftMargin = dp(4);
        b.setLayoutParams(lp);
        b.setOnClickListener(l);
        return b;
    }

    private int dp(int v) {
        return (int) (getResources().getDisplayMetrics().density * v + 0.5f);
    }

    private void setTip(String s) {
        ui.post(() -> tip.setText(s));
    }

    private void toast(String s) {
        Toast.makeText(this, s, Toast.LENGTH_SHORT).show();
    }

    /* ---------- RFB 连接 ---------- */
    private void connect() {
        new Thread(() -> {
            Socket s = null;
            try {
                s = new Socket();
                s.connect(new InetSocketAddress("127.0.0.1", 5901), 5000);
                s.setTcpNoDelay(true);
                sock = s;
                DataInputStream in = new DataInputStream(new BufferedInputStream(s.getInputStream()));
                out = s.getOutputStream();

                byte[] ver = new byte[12];
                in.readFully(ver);
                writeRaw("RFB 003.008\n".getBytes("US-ASCII"));

                int nsec = in.readUnsignedByte();
                if (nsec == 0) throw new IOException("拒绝: " + readStr(in));
                byte[] sec = new byte[nsec];
                in.readFully(sec);
                boolean none = false;
                for (byte x : sec) if (x == 1) none = true;
                if (!none) throw new IOException("需要 VNC 密码（不支持）");
                writeRaw(new byte[]{1});

                int res = in.readInt();
                if (res != 0) throw new IOException("认证失败: " + readStr(in));

                writeRaw(new byte[]{1}); // ClientInit shared

                int w = in.readUnsignedShort();
                int h = in.readUnsignedShort();
                byte[] pf = new byte[16];
                in.readFully(pf);
                long nameLen = in.readInt() & 0xffffffffL;
                skipFully(in, nameLen);
                fbW = w;
                fbH = h;
                fb = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
                ui.post(() -> {
                    tip.setText("已连接 " + w + "x" + h + " · 点按=鼠标左键 · 拖动=移动");
                    view.invalidate();
                });

                // SetPixelFormat: 32bpp, depth 24, little-endian, truecolor, R<<16 G<<8 B<<0
                byte[] spf = new byte[20];
                spf[0] = 0;
                spf[4] = 32;
                spf[5] = 24;
                spf[6] = 0;
                spf[7] = 1;
                spf[9] = (byte) 255;
                spf[11] = (byte) 255;
                spf[13] = (byte) 255;
                spf[14] = 16;
                spf[15] = 8;
                spf[16] = 0;
                writeRaw(spf);

                // SetEncodings: 只有 Raw(0)
                byte[] se = new byte[8];
                se[0] = 2;
                se[1] = 0;
                se[2] = 0;
                se[3] = 1;
                writeRaw(se);

                sendFbRequest(false, 0, 0, w, h);

                while (running) {
                    int type = in.readUnsignedByte();
                    if (type == 0) {
                        in.readUnsignedByte();
                        int nrect = in.readUnsignedShort();
                        for (int k = 0; k < nrect; k++) {
                            int rx = in.readUnsignedShort();
                            int ry = in.readUnsignedShort();
                            int rw = in.readUnsignedShort();
                            int rh = in.readUnsignedShort();
                            int enc = in.readInt();
                            if (enc != 0) throw new IOException("不支持的编码 " + enc);
                            byte[] buf = new byte[rw * 4];
                            int[] row = new int[rw];
                            for (int r = 0; r < rh; r++) {
                                in.readFully(buf);
                                for (int c = 0; c < rw; c++) {
                                    int i = c * 4;
                                    int b0 = buf[i] & 0xff;
                                    int b1 = buf[i + 1] & 0xff;
                                    int b2 = buf[i + 2] & 0xff;
                                    row[c] = 0xff000000 | (b2 << 16) | (b1 << 8) | b0;
                                }
                                fb.setPixels(row, 0, rw, rx, ry + r, rw, 1);
                            }
                        }
                        ui.post(() -> view.invalidate());
                        sendFbRequest(true, 0, 0, fbW, fbH);
                    } else if (type == 1) { // SetColourMapEntries
                        in.readUnsignedByte();
                        in.readUnsignedShort();
                        int n = in.readUnsignedShort();
                        skipFully(in, n * 6L);
                    } else if (type == 2) { // Bell
                    } else if (type == 3) { // ServerCutText
                        skipFully(in, 3);
                        long len = in.readInt() & 0xffffffffL;
                        skipFully(in, len);
                    } else {
                        throw new IOException("未知消息类型 " + type);
                    }
                }
            } catch (Exception e) {
                if (running) setTip("连接失败: " + e.getMessage() + "（先回主界面点 ③ 启动 Linux 桌面）");
            } finally {
                try {
                    if (s != null) s.close();
                } catch (Exception ignored) {
                }
                out = null;
            }
        }).start();
    }

    private static String readStr(DataInputStream in) throws IOException {
        int len = in.readInt();
        if (len <= 0 || len > 8192) return "";
        byte[] b = new byte[len];
        in.readFully(b);
        return new String(b, "UTF-8");
    }

    private static void skipFully(DataInputStream in, long n) throws IOException {
        long left = n;
        while (left > 0) {
            long k = in.skip(left);
            if (k <= 0) throw new IOException("eof");
            left -= k;
        }
    }

    private synchronized void writeRaw(byte[] b) throws IOException {
        OutputStream o = out;
        if (o == null) throw new IOException("未连接");
        o.write(b);
        o.flush();
    }

    private void sendFbRequest(boolean inc, int x, int y, int w, int h) {
        byte[] m = new byte[10];
        m[0] = 3;
        m[1] = (byte) (inc ? 1 : 0);
        m[2] = (byte) (x >> 8);
        m[3] = (byte) x;
        m[4] = (byte) (y >> 8);
        m[5] = (byte) y;
        m[6] = (byte) (w >> 8);
        m[7] = (byte) w;
        m[8] = (byte) (h >> 8);
        m[9] = (byte) h;
        try {
            writeRaw(m);
        } catch (IOException ignored) {
        }
    }

    private void sendPointer(int mask, int x, int y) {
        byte[] m = new byte[6];
        m[0] = 5;
        m[1] = (byte) mask;
        m[2] = (byte) (x >> 8);
        m[3] = (byte) x;
        m[4] = (byte) (y >> 8);
        m[5] = (byte) y;
        try {
            writeRaw(m);
        } catch (IOException ignored) {
        }
    }

    private void sendKey(int keysym, boolean down) {
        byte[] m = new byte[8];
        m[0] = 4;
        m[1] = (byte) (down ? 1 : 0);
        m[4] = (byte) (keysym >> 24);
        m[5] = (byte) (keysym >> 16);
        m[6] = (byte) (keysym >> 8);
        m[7] = (byte) keysym;
        try {
            writeRaw(m);
        } catch (IOException ignored) {
        }
    }

    private void sendKeyTap(final int keysym) {
        new Thread(() -> {
            sendKey(keysym, true);
            try {
                Thread.sleep(30);
            } catch (InterruptedException ignored) {
            }
            sendKey(keysym, false);
        }).start();
    }

    private void sendCtrl(int ch) {
        new Thread(() -> {
            sendKey(0xffe3, true);
            sendKey(ch, true);
            try {
                Thread.sleep(30);
            } catch (InterruptedException ignored) {
            }
            sendKey(ch, false);
            sendKey(0xffe3, false);
        }).start();
    }

    private void sendCtrlV() {
        sendCtrl(0x76);
    }

    /** 中文文本：通过容器内 xdotool 输入（xdotool 支持任意 Unicode） */
    private void sendText() {
        final String t = input.getText().toString();
        if (t.isEmpty()) return;
        input.setText("");
        new Thread(() -> {
            try {
                String b64 = Base64.encodeToString(t.getBytes("UTF-8"), Base64.NO_WRAP);
                String script = "echo " + Sh.sq(b64) + " | base64 -d > /tmp/dbt.txt && " +
                        "DISPLAY=:1 HOME=/root xdotool type --delay 25 -- \"$(cat /tmp/dbt.txt)\"";
                Sh.Result r = Sh.chroot(script, 30000);
                if (r.code != 0) {
                    ui.post(() -> toast("xdotool: " + r.err + r.out));
                }
            } catch (Exception e) {
                ui.post(() -> toast("发送失败: " + e));
            }
        }).start();
    }

    @Override
    protected void onDestroy() {
        running = false;
        try {
            if (sock != null) sock.close();
        } catch (Exception ignored) {
        }
        super.onDestroy();
    }

    /* ---------- 画面 + 触摸 ---------- */
    private class VncView extends View {
        private final Paint paint = new Paint(Paint.FILTER_BITMAP_FLAG);
        private final RectF dst = new RectF();
        private float scale = 1f, offX = 0, offY = 0;
        private long lastMove = 0;

        VncView(Activity c) {
            super(c);
            setFocusable(true);
        }

        @Override
        protected void onDraw(Canvas c) {
            Bitmap b = fb;
            if (b == null) return;
            int w = b.getWidth(), h = b.getHeight();
            float sx = (float) getWidth() / w;
            float sy = (float) getHeight() / h;
            scale = Math.min(sx, sy);
            float dw = w * scale, dh = h * scale;
            offX = (getWidth() - dw) / 2f;
            offY = (getHeight() - dh) / 2f;
            dst.set(offX, offY, offX + dw, offY + dh);
            c.drawBitmap(b, null, dst, paint);
        }

        private int[] map(float x, float y) {
            int fx = (int) ((x - offX) / scale);
            int fy = (int) ((y - offY) / scale);
            if (fx < 0) fx = 0;
            if (fy < 0) fy = 0;
            if (fbW > 0 && fx >= fbW) fx = fbW - 1;
            if (fbH > 0 && fy >= fbH) fy = fbH - 1;
            return new int[]{fx, fy};
        }

        @Override
        public boolean onTouchEvent(MotionEvent e) {
            if (fb == null) return true;
            int action = e.getActionMasked();
            if (action == MotionEvent.ACTION_DOWN) {
                int[] p = map(e.getX(), e.getY());
                sendPointer(1, p[0], p[1]);
            } else if (action == MotionEvent.ACTION_MOVE) {
                long now = System.currentTimeMillis();
                if (now - lastMove >= 30) {
                    lastMove = now;
                    int[] p = map(e.getX(), e.getY());
                    sendPointer(1, p[0], p[1]);
                }
            } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                int[] p = map(e.getX(), e.getY());
                sendPointer(0, p[0], p[1]);
            }
            return true;
        }
    }
}
