package de.robv.android.xposed;

public final class XposedHelpers {
    public static XC_MethodHook.Unhook findAndHookMethod(String className, ClassLoader cl, String methodName,
                                           Object... parameterTypesAndCallback) {
        return null;
    }

    public static XC_MethodHook.Unhook findAndHookMethod(Class<?> clazz, String methodName,
                                           Object... parameterTypesAndCallback) {
        return null;
    }

    public static java.lang.reflect.Method findMethodExact(Class<?> clazz, String methodName,
                                                           Class<?>... parameterTypes) {
        return null;
    }

    public static Class<?> findClass(String className, ClassLoader cl) {
        return null;
    }
}
