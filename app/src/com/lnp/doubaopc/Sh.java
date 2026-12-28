package com.lnp.doubaopc;

import java.io.InputStream;
import java.util.concurrent.TimeUnit;

/** 通过 su 执行 shell 命令（安卓 root / Linux 容器 chroot） */
public final class Sh {
    public static final String LINUX_ROOT = "/data/local/tmp/doubao_linux";
    public static final String LINUX_ROOTFS = LINUX_ROOT + "/rootfs";

    public static class Result {
        public int code;
        public String out = "";
        public String err = "";
        public boolean timeout;
    }

    public static String sq(String s) {
        return "'" + s.replace("'", "'\\''") + "'";
    }

    public static Result run(String cmd) {
        return run(cmd, 25000);
    }

    public static Result run(String cmd, long timeoutMs) {
        Result r = new Result();
        Process p = null;
        try {
            ProcessBuilder pb = new ProcessBuilder("su", "-c", cmd);
            p = pb.start();
            final Process fp = p;
            final StringBuilder so = new StringBuilder();
            final StringBuilder se = new StringBuilder();
            Thread t1 = new Thread(() -> drain(fp.getInputStream(), so));
            Thread t2 = new Thread(() -> drain(fp.getErrorStream(), se));
            t1.start();
            t2.start();
            boolean done = p.waitFor(timeoutMs, TimeUnit.MILLISECONDS);
            if (!done) {
                r.timeout = true;
                p.destroy();
            }
            t1.join(1200);
            t2.join(1200);
            r.out = so.toString();
            r.err = se.toString();
            r.code = done ? p.exitValue() : -1;
        } catch (Exception e) {
            r.code = -1;
            r.err = String.valueOf(e);
        } finally {
            if (p != null) p.destroy();
        }
        return r;
    }

    /** 在 Ubuntu 容器里以 root 执行 bash 脚本片段 */
    public static Result chroot(String script, long timeoutMs) {
        String cmd = "chroot " + LINUX_ROOTFS + " /usr/bin/env -i HOME=/root " +
                "PATH=/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin " +
                "LANG=C.UTF-8 LC_ALL=C.UTF-8 TERM=xterm DEBIAN_FRONTEND=noninteractive " +
                "/bin/bash -c " + sq(script);
        return run(cmd, timeoutMs);
    }

    public static Result chroot(String script) {
        return chroot(script, 60000);
    }

    /** 挂载 /dev /proc /sys /sdcard 和宿主目录到容器（重复执行无害） */
    public static void mounts() {
        run("mount -o bind /dev " + LINUX_ROOTFS + "/dev 2>/dev/null; " +
                "mount -o bind /proc " + LINUX_ROOTFS + "/proc 2>/dev/null; " +
                "mount -o bind /sys " + LINUX_ROOTFS + "/sys 2>/dev/null; " +
                "mkdir -p " + LINUX_ROOTFS + "/sdcard " + LINUX_ROOTFS + "/mnt/host; " +
                "mount -o bind /sdcard " + LINUX_ROOTFS + "/sdcard 2>/dev/null; " +
                "mount -o bind " + LINUX_ROOT + " " + LINUX_ROOTFS + "/mnt/host 2>/dev/null; true", 15000);
    }

    private static void drain(InputStream in, StringBuilder sb) {
        try {
            byte[] buf = new byte[4096];
            int n;
            while ((n = in.read(buf)) > 0) {
                sb.append(new String(buf, 0, n, "UTF-8"));
            }
        } catch (Exception ignored) {
        }
    }
}
