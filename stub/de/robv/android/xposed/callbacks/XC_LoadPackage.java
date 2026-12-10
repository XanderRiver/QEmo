package de.robv.android.xposed.callbacks;

/** 真实 API 位于 de.robv.android.xposed.callbacks 包下 */
public final class XC_LoadPackage {
    public static final class LoadPackageParam extends XCallback.Param {
        public String packageName;
        public String processName;
        public ClassLoader classLoader;
        public boolean isFirstApplication;
    }
}
