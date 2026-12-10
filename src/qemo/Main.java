package qemo;

import java.io.File;
import java.io.FileOutputStream;
import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;

import de.robv.android.xposed.IXposedHookLoadPackage;
import de.robv.android.xposed.callbacks.XC_LoadPackage;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;

/**
 * QEmo — 贴表情「更多 emoji」探针模块（第一版：只记录，不改变行为）
 *
 * 日志：/data/data/com.tencent.mobileqq/files/qemo.log
 * 打开「追加」实验模式：touch /data/data/com.tencent.mobileqq/files/qemo.append
 */
public class Main implements IXposedHookLoadPackage {

    private static final String LOG = "/data/data/com.tencent.mobileqq/files/qemo.log";
    private static final String FLAG = "/data/data/com.tencent.mobileqq/files/qemo.append";
    private static volatile boolean appendMode = false;

    static void log(String s) {
        try {
            String line = new SimpleDateFormat("HH:mm:ss.SSS").format(new Date()) + " " + s + "\n";
            FileOutputStream fos = new FileOutputStream(LOG, true);
            fos.write(line.getBytes("UTF-8"));
            fos.close();
        } catch (Throwable ignored) {
        }
    }


    private static volatile Boolean sShowPh = null;
    static final String SHOWPH = "/data/data/com.tencent.mobileqq/files/qemo.showph";

    /** 注册广播接收器：设置页拨开关时广播过来，避免跨应用 provider 可见性限制 */
    static void registerSettingReceiver(android.content.Context ctx) {
        try {
            if (ctx == null) {
                try {
                    ctx = (android.content.Context) Class.forName("android.app.ActivityThread")
                            .getMethod("currentApplication").invoke(null);
                } catch (Throwable ignore) { }
            }
            if (ctx == null) { log("receiver skip: no ctx"); return; }
            android.content.BroadcastReceiver r = new android.content.BroadcastReceiver() {
                @Override
                public void onReceive(android.content.Context c, android.content.Intent intent) {
                    try {
                        boolean v = intent.getBooleanExtra("v", false);
                        sShowPh = v;
                        try {
                            java.io.FileOutputStream fo = new java.io.FileOutputStream(SHOWPH);
                            fo.write((v ? "1" : "0").getBytes());
                            fo.close();
                        } catch (Throwable ignore) { }
                        log("recv setting=" + v);
                    } catch (Throwable t) {
                        log("recv err " + t);
                    }
                }
            };
            android.content.IntentFilter f = new android.content.IntentFilter("qemo.SETTING");
            try {
                ctx.getClass().getMethod("registerReceiver",
                        android.content.BroadcastReceiver.class, android.content.IntentFilter.class, int.class)
                        .invoke(ctx, r, f, 2); // RECEIVER_EXPORTED
            } catch (NoSuchMethodException nse) {
                ctx.registerReceiver(r, f);
            }
            log("receiver ok");
            try {
                android.content.Intent q = new android.content.Intent("qemo.QUERY");
                q.setPackage("qemo.probe");
                ctx.sendBroadcast(q);
                log("query sent");
            } catch (Throwable t) {
                log("query FAIL " + t);
            }
        } catch (Throwable t) {
            log("receiver FAIL " + t);
        }
    }

    /** 读模块设置页的「显示占位图」开关（跨进程 ContentProvider） */
    static boolean showPlaceholder() {
        Boolean cached = sShowPh;
        if (cached != null) return cached;
        try {
            java.io.File f = new java.io.File(SHOWPH);
            if (f.exists()) {
                byte[] buf = new byte[2];
                java.io.FileInputStream fi = new java.io.FileInputStream(f);
                int n = fi.read(buf); fi.close();
                if (n > 0) {
                    boolean v = buf[0] == '1';
                    sShowPh = v;
                    log("file flag=" + v);
                    return v;
                }
            }
        } catch (Throwable ignore) { }
        try {
            Class<?> at = Class.forName("android.app.ActivityThread");
            Object app = at.getMethod("currentApplication").invoke(null);
            if (app == null) return false;
            android.content.Context ctx = (android.content.Context) app;
            android.os.Bundle b = ctx.getContentResolver().call(
                    android.net.Uri.parse("content://qemo.settings"), "get", null, null);
            return b != null && b.getBoolean("show_placeholder", false);
        } catch (Throwable t) {
            log("settings err " + t);
            return false;
        }
    }

    static boolean flagOn() {
        return appendMode || new File(FLAG).exists();
    }

    static boolean emojiFlag() {
        return new File("/data/data/com.tencent.mobileqq/files/qemo.emoji").exists();
    }

    private static boolean stackHas(String needle) {
        for (StackTraceElement e : Thread.currentThread().getStackTrace()) {
            String cn = e.getClassName();
            if (cn != null && cn.contains(needle)) return true;
        }
        return false;
    }

    private static int sizeOf(Object list) {
        if (list instanceof List) return ((List<?>) list).size();
        return -1;
    }

    /** 反射构造 QQ 的 SystemAndEmojiEmotionInfo(1, code, "") */
    private static Object newEmoInfo(ClassLoader cl, int type, int code) {
        try {
            Class<?> c = Class.forName("com.tencent.qqnt.emotion.info.SystemAndEmojiEmotionInfo", false, cl);
            Constructor<?> k = c.getConstructor(int.class, int.class, String.class);
            return k.newInstance(type, code, "");
        } catch (Throwable t) {
            log("newEmoInfo fail " + t);
            return null;
        }
    }

    private void hookSafe(String cls, String meth, Object[] typesAndCb, String tag) {
        try {
            XposedHelpers.findAndHookMethod(cls, Main.class.getClassLoader(), meth, typesAndCb);
            log("hook ok " + tag);
        } catch (Throwable t) {
            log("hook FAIL " + tag + " :: " + t);
        }
    }

    @Override
    public void handleLoadPackage(XC_LoadPackage.LoadPackageParam lp) {
        try {
            if (!"com.tencent.mobileqq".equals(lp.packageName)) return;
            if (!lp.processName.endsWith(":msf") && !lp.processName.equals("com.tencent.mobileqq")) {
                // 只要主进程，其它进程也记录一下便于确认
                log("proc " + lp.processName);
            }
            log("=== load " + lp.processName + " v1 ===");

            final ClassLoader cl = lp.classLoader;
            // 进程加载得早，此时还没有 Application；等 Application.onCreate 再注册广播
            // Application 还没创建：后台线程等 ActivityThread 里出现 Application 再注册
            log("reg thread start");
            new Thread(new Runnable() {
                @Override
                public void run() {
                    log("reg thread run");
                    String lastErr = "";
                    for (int i = 0; i < 150; i++) {
                        android.content.Context c = null;
                        try {
                            c = (android.content.Context) Class.forName("android.app.AndroidAppHelper")
                                    .getMethod("currentApplication").invoke(null);
                        } catch (Throwable t) {
                            lastErr = String.valueOf(t);
                        }
                        if (c == null) {
                            try {
                                c = (android.content.Context) Class.forName("android.app.ActivityThread")
                                        .getMethod("currentApplication").invoke(null);
                            } catch (Throwable t) {
                                lastErr = String.valueOf(t);
                            }
                        }
                        if (c != null) { registerSettingReceiver(c); return; }
                        try { Thread.sleep(200); } catch (InterruptedException e) { return; }
                    }
                    log("receiver give up, lastErr=" + lastErr);
                    log("receiver give up");
                }
            }, "qemo-reg").start();

            // 1) 贴表情候选列表
            try {
                XposedHelpers.findAndHookMethod("com.tencent.qqnt.aio.emoReply.c", cl, "b",
                        Integer.class, new XC_MethodHook() {
                            @Override
                            protected void afterHookedMethod(MethodHookParam p) {
                                try {
                                    List<?> r = (List<?>) p.getResult();
                                    StringBuilder sb = new StringBuilder();
                                    int n = 0;
                                    for (StackTraceElement e : Thread.currentThread().getStackTrace()) {
                                        String cn = e.getClassName();
                                        if (cn.startsWith("qemo.") || cn.startsWith("java.lang.Thread")
                                                || cn.startsWith("de.robv.") || cn.startsWith("fmd.")) continue;
                                        sb.append(" <- ").append(cn).append(".").append(e.getMethodName());
                                        if (++n >= 6) break;
                                    }
                                    log("c.b() -> size=" + (r == null ? "null" : r.size()) + sb);
                                } catch (Throwable t) {
                                    log("c.b err " + t);
                                }
                            }
                        });
                log("hook ok c.b");
            } catch (Throwable t) {
                log("hook FAIL c.b :: " + t);
            }

            // 2) recentList 被裁剪的地方（疑似 bug：subList(0, COLUMNNUM*0)）
            try {
                XposedHelpers.findAndHookMethod("com.tencent.qqnt.emotion.emoreply.EmoReplyUtils",
                        cl, "b", List.class, new XC_MethodHook() {
                            @Override
                            protected void afterHookedMethod(MethodHookParam p) {
                                try {
                                    log("EmoReplyUtils.b in=" + sizeOf(p.args[0])
                                            + " out=" + sizeOf(p.getResult()));
                                } catch (Throwable t) {
                                    log("EmoReplyUtils.b err " + t);
                                }
                            }
                        });
                log("hook ok EmoReplyUtils.b");
            } catch (Throwable t) {
                log("hook FAIL EmoReplyUtils.b :: " + t);
            }

            // 3) 面板网格数据（全部表情 / emoji表情 组）
            try {
                XposedHelpers.findAndHookMethod(
                        "com.tencent.mobileqq.emoticonview.SystemAndEmojiEmoticonInfo",
                        cl, "getEmoticonListFromConfig",
                        "com.tencent.mobileqq.emoticonview.IEmoticonMainPanelApp", boolean.class,
                        int.class, int.class,
                        "com.tencent.mobileqq.emoticonview.SystemAndEmojiEmoticonInfo$EmoticonParams",
                        new XC_MethodHook() {
                            @Override
                            protected void afterHookedMethod(MethodHookParam p) {
                                try {
                                    log("getEmoticonListFromConfig size=" + sizeOf(p.getResult())
                                            + " reactStack=" + stackHas("AIOEmoReplyDialog"));
                                } catch (Throwable t) {
                                    log("gelc err " + t);
                                }
                            }
                        });
                log("hook ok getEmoticonListFromConfig");
            } catch (Throwable t) {
                log("hook FAIL getEmoticonListFromConfig :: " + t);
            }

            // 4) 最近使用组
            try {
                XposedHelpers.findAndHookMethod(
                        "com.tencent.mobileqq.emoticonview.SystemAndEmojiEmoticonInfo",
                        cl, "getCommonUsedSystemEmojiPanelData",
                        "com.tencent.mobileqq.emoticonview.IEmoticonMainPanelApp", int.class, boolean.class,
                        new XC_MethodHook() {
                            @Override
                            protected void afterHookedMethod(MethodHookParam p) {
                                try {
                                    log("commonUsed size=" + sizeOf(p.getResult())
                                            + " reactStack=" + stackHas("AIOEmoReplyDialog"));
                                } catch (Throwable t) {
                                    log("commonUsed err " + t);
                                }
                            }
                        });
                log("hook ok getCommonUsedSystemEmojiPanelData");
            } catch (Throwable t) {
                log("hook FAIL getCommonUsedSystemEmojiPanelData :: " + t);
            }

            // 5) 系统表情 / emoji 的候选池大小
            try {
                XposedHelpers.findAndHookMethod("com.tencent.mobileqq.emoticon.QQSysFaceUtil",
                        cl, "getFullFaceCodeList", new XC_MethodHook() {
                            @Override
                            protected void afterHookedMethod(MethodHookParam p) {
                                log("getFullFaceCodeList size=" + sizeOf(p.getResult()));
                            }
                        });
                log("hook ok getFullFaceCodeList");
            } catch (Throwable t) {
                log("hook FAIL getFullFaceCodeList :: " + t);
            }

            try {
                XposedHelpers.findAndHookMethod("com.tencent.mobileqq.emoticon.QQSysFaceUtil",
                        cl, "getLimitedEmjOrderList", new XC_MethodHook() {
                            @Override
                            protected void afterHookedMethod(MethodHookParam p) {
                                log("getLimitedEmjOrderList size=" + sizeOf(p.getResult()));
                            }
                        });
                log("hook ok getLimitedEmjOrderList");
            } catch (Throwable t) {
                log("hook FAIL getLimitedEmjOrderList :: " + t);
            }

            // 6) 面板构建入口（确认贴表情走的是哪个 dialog/binder）
            try {
                XposedHelpers.findAndHookMethod(
                        "com.tencent.qqnt.aio.adapter.api.impl.AIOEmoReplyApiImpl",
                        cl, "showAIOEmoReplyPanel",
                        "android.content.Context",
                        "com.tencent.qqnt.kernel.nativeinterface.MsgRecord",
                        "com.tencent.qqnt.aio.emoreply.j", String.class,
                        new XC_MethodHook() {
                            @Override
                            protected void afterHookedMethod(MethodHookParam p) {
                                log("showAIOEmoReplyPanel called");
                            }
                        });
                log("hook ok showAIOEmoReplyPanel");
            } catch (Throwable t) {
                log("hook FAIL showAIOEmoReplyPanel :: " + t);
            }

            // 7) 贴表情 UI 载体（正确包：com.tencent.qqnt.aio.menu.emoreply.ui.*）
            try {
                XposedHelpers.findAndHookMethod(
                        "com.tencent.qqnt.aio.menu.emoreply.ui.AIOEmoReplyMorePanel",
                        cl, "a", "android.content.Context",
                        "com.tencent.qqnt.kernel.nativeinterface.MsgRecord",
                        "android.view.View", "android.view.View", String.class,
                        "com.tencent.qqnt.aio.adapter.api.IAIOEmoReplyMorePanel$Source",
                        int.class, "com.tencent.qqnt.aio.emoreply.j",
                        new XC_MethodHook() {
                            @Override
                            protected void beforeHookedMethod(MethodHookParam p) {
                                log("MorePanel.a src=" + p.args[5] + " chatType=" + p.args[6]);
                            }
                        });
                log("hook ok AIOEmoReplyMorePanel.a");
            } catch (Throwable t) {
                log("hook FAIL AIOEmoReplyMorePanel.a :: " + t);
            }

            // 8) 三组合体的真正入口：系统表情 + emoji + 最近使用
            try {
                XposedHelpers.findAndHookMethod(
                        "com.tencent.mobileqq.emoticonview.SystemAndEmojiEmoticonInfo",
                        cl, "getRecentEmoticonPanelData", boolean.class, int.class,
                        "com.tencent.mobileqq.emoticonview.SystemAndEmojiEmoticonInfo$EmoticonParams",
                        List.class,
                        new XC_MethodHook() {
                            @Override
                            protected void afterHookedMethod(MethodHookParam p) {
                                log("recentPanelData total=" + sizeOf(p.getResult()));
                            }
                        });
                XposedHelpers.findAndHookMethod(
                        "com.tencent.mobileqq.emoticonview.SystemAndEmojiEmoticonInfo",
                        cl, "getSysEmotionPanelData", boolean.class, int.class,
                        "com.tencent.mobileqq.emoticonview.SystemAndEmojiEmoticonInfo$EmoticonParams",
                        new XC_MethodHook() {
                            @Override
                            protected void afterHookedMethod(MethodHookParam p) {
                                log("sysEmotionPanelData size=" + sizeOf(p.getResult()));
                            }
                        });
                log("hook ok panelData");
            } catch (Throwable t) {
                log("hook FAIL panelData :: " + t);
            }

            // 9) emoji 组来源：QQEmojiUtil.getOrderList()（决定 emoji 表情组有哪几项）
            try {
                XposedHelpers.findAndHookMethod("com.tencent.mobileqq.emoticon.QQEmojiUtil",
                        cl, "getOrderList", new XC_MethodHook() {
                            @Override
                            protected void afterHookedMethod(MethodHookParam p) {
                                try {
                                    ClassLoader loader = cl;
                                    Class<?> qu = XposedHelpers.findClass(
                                            "com.tencent.mobileqq.emoticon.QQEmojiUtil", loader);
                                    int cnt = (Integer) qu.getDeclaredMethod("getEmojiCount").invoke(null);
                                    List<?> orig = (List<?>) p.getResult();
                                    int osz = orig == null ? -1 : orig.size();
                                    // 取样：哪些 code 真的能取到资源（类别相同则是占位图）
                                    try {
                                        java.lang.reflect.Method gd = qu.getDeclaredMethod("getEmojiDrawable", int.class);
                                        StringBuilder ps = new StringBuilder("probe:");
                                        int[] samples = {1, 5, 30, 60, 100, 150, 200, 223, 300, 500};
                                        for (int sc : samples) {
                                            Object dw = null;
                                            String cn = "null";
                                            int iw = -1;
                                            try { dw = gd.invoke(null, sc); } catch (Throwable t) { cn = "ERR"; }
                                            if (dw != null) {
                                                cn = dw.getClass().getSimpleName();
                                                try { iw = (Integer) dw.getClass().getMethod("getIntrinsicWidth").invoke(dw); }
                                                catch (Throwable ignored) {}
                                            }
                                            ps.append(" ").append(sc).append("=").append(cn).append("/").append(iw);
                                        }
                                        log(ps.toString());
                                    } catch (Throwable t) {
                                        log("probe err " + t);
                                    }
                                    // 逐 id 取图，按 bitmap 身份区分「真图」与「共用占位图」
                                    try {
                                        java.lang.reflect.Method gd = qu.getDeclaredMethod("getEmojiDrawable", int.class);
                                        java.util.Map<Integer, Integer> uniq = new java.util.HashMap<>();
                                        StringBuilder sh = new StringBuilder("map:");
                                        for (int i = 1; i <= 240; i++) {
                                            Object dw = gd.invoke(null, i);
                                            int bid = 0;
                                            String cn = "null";
                                            if (dw != null) {
                                                cn = dw.getClass().getSimpleName();
                                                try {
                                                    Object bm = dw.getClass().getMethod("getBitmap").invoke(dw);
                                                    bid = bm == null ? -1 : System.identityHashCode(bm);
                                                } catch (Throwable ignored) {}
                                            }
                                            uniq.put(bid, uniq.getOrDefault(bid, 0) + 1);
                                            if (i <= 60) sh.append(" ").append(i).append(":").append(cn).append(bid % 1000);
                                        }
                                        log("distinct bitmaps=" + uniq.size() + " " + uniq);
                                        log(sh.toString());
                                    } catch (Throwable t) {
                                        log("map err " + t);
                                    }
                                    // 取样像素：判断不同 id 的位图是否其实是同一张占位图
                                    try {
                                        java.lang.reflect.Method gd = qu.getDeclaredMethod("getEmojiDrawable", int.class);
                                        StringBuilder px = new StringBuilder("px:");
                                        int[] ss = {1, 5, 20, 40, 41, 50, 60, 100, 150, 200, 223};
                                        for (int sc : ss) {
                                            Object dw = gd.invoke(null, sc);
                                            Object bm = dw.getClass().getMethod("getBitmap").invoke(dw);
                                            if (bm == null) { px.append(" ").append(sc).append("=null"); continue; }
                                            Class<?> bc = bm.getClass();
                                            int w = (Integer) bc.getMethod("getWidth").invoke(bm);
                                            int h = (Integer) bc.getMethod("getHeight").invoke(bm);
                                            int c1 = (Integer) bc.getMethod("getPixel", int.class, int.class).invoke(bm, 1, 1);
                                            int c2 = (Integer) bc.getMethod("getPixel", int.class, int.class)
                                                    .invoke(bm, Math.max(0, w / 2), Math.max(0, h / 2));
                                            px.append(" ").append(sc).append("=").append(w).append("x").append(h)
                                                    .append("#").append(Integer.toHexString(c1)).append("/")
                                                    .append(Integer.toHexString(c2));
                                        }
                                        log(px.toString());
                                    } catch (Throwable t) {
                                        log("px err " + t);
                                    }
                                    if (new File("/data/data/com.tencent.mobileqq/files/qemo.off").exists()) {
                                        log("emojiOrderList size=" + osz + " (disabled by qemo.off)");
                                        return;
                                    }
                                    java.util.HashSet<Integer> seen = new java.util.HashSet<Integer>();
                                    for (Object o : orig) if (o instanceof Integer) seen.add((Integer) o);
                                    java.lang.reflect.Method uni = qu.getDeclaredMethod("getEmojiUnicode", int.class);
                                    // 以 QQ 自己的 emoji 资源管理器为准（QQSysAndEmojiResMgr → ResInfo）
                                    Object resInfo = null;
                                    int cfgCnt = -1, maxLocal = -1;
                                    try {
                                        Class<?> mgrc = XposedHelpers.findClass(
                                                "com.tencent.mobileqq.emoticon.QQSysAndEmojiResMgr", loader);
                                        Object mgr = mgrc.getMethod("getInstance").invoke(null);
                                        resInfo = mgrc.getMethod("getResImpl", int.class).invoke(mgr, 2);
                                        Class<?> ric = resInfo.getClass();
                                        while (ric != null && ric != Object.class) {
                                            try {
                                                cfgCnt = (Integer) ric.getDeclaredMethod("getConfigEmoCount")
                                                        .invoke(resInfo);
                                                break;
                                            } catch (NoSuchMethodException nsm) { ric = ric.getSuperclass(); }
                                            catch (Throwable t) { break; }
                                        }
                                        ric = resInfo.getClass();
                                        while (ric != null && ric != Object.class) {
                                            try {
                                                maxLocal = (Integer) ric.getDeclaredMethod("getMaxLocalId")
                                                        .invoke(resInfo);
                                                break;
                                            } catch (NoSuchMethodException nsm) { ric = ric.getSuperclass(); }
                                            catch (Throwable t) { break; }
                                        }
                                    } catch (Throwable t) {
                                        log("resmgr err " + t);
                                    }
                                    // 资源管理器自己认为合法的 emoji 顺序表
                                    try {
                                        if (resInfo != null) {
                                            java.lang.reflect.Method gol = null, gfc = null;
                                            Class<?> ric2 = resInfo.getClass();
                                            while (ric2 != null && ric2 != Object.class && (gol == null || gfc == null)) {
                                                if (gol == null) try { gol = ric2.getDeclaredMethod("getOrderList"); } catch (NoSuchMethodException n1) {}
                                                if (gfc == null) try { gfc = ric2.getDeclaredMethod("getFullFaceCodeList"); } catch (NoSuchMethodException n2) {}
                                                ric2 = ric2.getSuperclass();
                                            }
                                            Object ol = gol == null ? null : gol.invoke(resInfo);
                                            Object fcl = gfc == null ? null : gfc.invoke(resInfo);
                                            log("resInfo orderList=" + sizeOf(ol) + " fullFaceCodeList=" + sizeOf(fcl)
                                                    + " cfgCnt=" + cfgCnt + " maxLocal=" + maxLocal);
                                        }
                                    } catch (Throwable t) {
                                        log("resInfo err " + t);
                                    }
                                    boolean showPh = showPlaceholder();
                                    log("showPlaceholder=" + showPh);
                                    int added = 0, noUni = 0, noDraw = 0;
                                    java.lang.reflect.Method gd2 = qu.getDeclaredMethod("getEmojiDrawable", int.class);
                                    for (int i = 1; i <= cnt; i++) {
                                        if (seen.contains(i)) continue;
                                        if (!showPh && maxLocal > 0 && i > maxLocal) { noDraw++; continue; }
                                        Object u = uni.invoke(null, i);
                                        if (u == null || u.toString().isEmpty()) { noUni++; continue; }
                                        if (!showPh) {
                                            Object dw = null;
                                            try { dw = gd2.invoke(null, i); } catch (Throwable ignored) {}
                                            String dcn = dw == null ? "null" : dw.getClass().getSimpleName();
                                            if (!"BitmapDrawable".equals(dcn)) { noDraw++; continue; }
                                        }
                                        ((List) orig).add(i);
                                        added++;
                                    }
                                    log("emojiOrderList size=" + osz + " -> " + sizeOf(orig)
                                            + " (+" + added + "/" + cnt + " noUni=" + noUni
                                            + " noValid=" + noDraw + " cfgCnt=" + cfgCnt
                                            + " maxLocal=" + maxLocal + ")");
                                } catch (Throwable t) {
                                    log("emojiOrderList err " + t);
                                }
                            }
                        });
                log("hook ok QQEmojiUtil.getOrderList");
            } catch (Throwable t) {
                log("hook FAIL QQEmojiUtil.getOrderList :: " + t);
            }
        } catch (Throwable t) {
            log("FATAL " + t);
            XposedBridge.log(t);
        }
    }
}
