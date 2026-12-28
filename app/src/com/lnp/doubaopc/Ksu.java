package com.lnp.doubaopc;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/** KernelSU 模块读写（全部走 su） */
public final class Ksu {
    public static final String DIR = "/data/adb/modules";

    public static class Module {
        public String id = "";
        public String name = "";
        public String version = "";
        public String author = "";
        public String desc = "";
        public boolean disabled;
        public boolean remove;
        public boolean update;
        public boolean hasAction;
        public boolean hasWebui;

        public String displayName() {
            return name.isEmpty() ? id : name;
        }
    }

    private static String q(String s) {
        return "'" + s.replace("'", "'\\''") + "'";
    }

    private static boolean safeId(String id) {
        return id != null && id.matches("[A-Za-z0-9._-]+");
    }

    public static boolean rootOk() {
        Sh.Result r = Sh.run("id -u", 60000);
        return r.code == 0 && "0".equals(r.out.trim());
    }

    public static List<Module> list() {
        List<Module> out = new ArrayList<>();
        String script = "cd " + DIR + " 2>/dev/null || exit 0; " +
                "for d in */; do [ -d \"$d\" ] || continue; d=${d%/}; echo \"@@MOD $d\"; cat \"$d/module.prop\" 2>/dev/null; " +
                "for f in disable remove update action.sh webroot skip_mount; do [ -e \"$d/$f\" ] && echo \"@@FLAG $f\"; done; " +
                "echo \"@@END\"; done";
        Sh.Result r = Sh.run(script);
        Module cur = null;
        boolean in = false;
        String[] lines = r.out.split("\n");
        for (String raw : lines) {
            String line = raw.trim();
            if (line.startsWith("@@MOD ")) {
                cur = new Module();
                cur.id = line.substring(6).trim();
                in = true;
            } else if (line.equals("@@END")) {
                if (cur != null) out.add(cur);
                cur = null;
                in = false;
            } else if (line.startsWith("@@FLAG ")) {
                if (cur != null) {
                    String f = line.substring(7).trim();
                    if ("disable".equals(f)) cur.disabled = true;
                    else if ("remove".equals(f)) cur.remove = true;
                    else if ("update".equals(f)) cur.update = true;
                    else if ("action.sh".equals(f)) cur.hasAction = true;
                    else if ("webroot".equals(f)) cur.hasWebui = true;
                }
            } else if (in && cur != null) {
                int i = line.indexOf('=');
                if (i <= 0) continue;
                String k = line.substring(0, i).trim();
                String v = line.substring(i + 1).trim();
                if ("name".equals(k)) cur.name = v;
                else if ("version".equals(k)) cur.version = v;
                else if ("author".equals(k)) cur.author = v;
                else if ("description".equals(k)) cur.desc = v;
            }
        }
        if (out.isEmpty()) {
            Sh.Result l = Sh.run("ls -1 " + DIR + " 2>/dev/null");
            for (String raw : l.out.split("\n")) {
                String id = raw.trim();
                if (id.isEmpty()) continue;
                Module m = new Module();
                m.id = id;
                m.name = id;
                out.add(m);
            }
        }
        Collections.sort(out, new Comparator<Module>() {
            @Override
            public int compare(Module a, Module b) {
                return a.id.compareToIgnoreCase(b.id);
            }
        });
        return out;
    }

    public static Sh.Result setEnabled(String id, boolean enable) {
        if (!safeId(id)) return fail("非法模块 id");
        String path = DIR + "/" + id + "/disable";
        if (enable) return Sh.run("rm -f " + q(path) + " && echo OK");
        return Sh.run("touch " + q(path) + " && echo OK");
    }

    public static Sh.Result uninstall(String id) {
        if (!safeId(id)) return fail("非法模块 id");
        String d = DIR + "/" + id;
        String script = "if [ -d " + q(d) + " ]; then " +
                "KS=/data/adb/ksu/bin/ksud; [ -x $KS ] || KS=$(command -v ksud 2>/dev/null); " +
                "if [ -n \"$KS\" ] && [ -x \"$KS\" ]; then $KS module uninstall " + q(id) + " 2>&1; else touch " + q(d + "/remove") + "; fi; " +
                "[ -d " + q(d) + " ] && touch " + q(d + "/remove") + "; echo DONE; " +
                "else echo NO_DIR; fi";
        return Sh.run(script, 40000);
    }

    public static Sh.Result install(String zipPath) {
        if (zipPath == null || !zipPath.startsWith("/")) return fail("zip 路径无效");
        String z = q(zipPath);
        String manual = "T=$(mktemp -d); unzip -qo " + z + " -d $T 2>/dev/null; " +
                "ID=$(grep -m1 '^id=' $T/module.prop 2>/dev/null | cut -d= -f2 | tr -d '\\r'); " +
                "if [ -z \"$ID\" ]; then echo NO_ID; rm -rf $T; else " +
                "rm -rf " + q(DIR) + "/$ID; mkdir -p " + q(DIR) + "/$ID; cp -a $T/. " + q(DIR) + "/$ID/; " +
                "find " + q(DIR) + "/$ID -type f -exec chmod 644 {} \\; ; chmod 755 " + q(DIR) + "/$ID; rm -rf $T; " +
                "echo INSTALLED:$ID; fi";
        String script = "KS=/data/adb/ksu/bin/ksud; [ -x $KS ] || KS=$(command -v ksud 2>/dev/null); OK=0; " +
                "if [ -n \"$KS\" ] && [ -x \"$KS\" ] && $KS module install " + z + " 2>&1; then OK=1; fi; " +
                "if [ \"$OK\" = \"1\" ]; then echo DONE; else " + manual + "; fi";
        return Sh.run(script, 90000);
    }

    private static Sh.Result fail(String msg) {
        Sh.Result r = new Sh.Result();
        r.code = -1;
        r.err = msg;
        return r;
    }
}
