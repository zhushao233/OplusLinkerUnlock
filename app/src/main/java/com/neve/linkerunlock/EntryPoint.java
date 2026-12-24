package com.neve.linkerunlock;

import android.content.Context;
import android.util.Log;

import java.lang.reflect.Method;
import java.util.concurrent.atomic.AtomicBoolean;

import io.github.libxposed.api.XposedInterface;
import io.github.libxposed.api.XposedModule;
import io.github.libxposed.api.XposedModuleInterface;

/**
 * Re-enables the phone-side keyboard/mouse sharing gate that com.oplus.linker introduced
 * in the 17.x series.
 *
 * <p>The 17.25.6 package gates KMS behind l10.l(Context), which additionally requires the
 * foldable-device feature. The old 17.7.30 package did not use that check inside the KMS
 * service. Returning true here makes the phone advertise KM sharing again and lets
 * KmsCoreManager.startKmsLink / KmsMsgSyncImpl process KMS traffic.</p>
 */
public final class EntryPoint extends XposedModule {
    private static final String TAG = "OplusLinkerUnlock";
    private static final String HOST = "com.oplus.linker";
    private static final AtomicBoolean installed = new AtomicBoolean();

    @Override
    public void onModuleLoaded(XposedModuleInterface.ModuleLoadedParam param) {
        log("module loaded in " + param.getProcessName());
    }

    @Override
    public void onPackageLoaded(XposedModuleInterface.PackageLoadedParam param) {
        if (HOST.equals(param.getPackageName())) {
            install(param.getDefaultClassLoader());
        }
    }

    @Override
    public void onPackageReady(XposedModuleInterface.PackageReadyParam param) {
        if (HOST.equals(param.getPackageName())) {
            install(param.getClassLoader());
        }
    }

    private void install(ClassLoader loader) {
        if (loader == null || !installed.compareAndSet(false, true)) {
            return;
        }

        // Primary gate: defpackage.l10.l(Context) == "local device supports KM share".
        boolean lHook = hookTrue(loader, "defpackage.l10", "l",
                new Class<?>[]{Context.class});
        if (!lHook) {
            // Fallback for builds where the obfuscated l10 class moved: force the
            // foldable feature check that l10.l() calls.
            hookTrue(loader, "defpackage.jy0", "g", new Class<?>[0]);
        }

        // The KMS core calls these directly, so cover them even if l10.l() is hooked
        // too late or the cache was populated before the hook.
        hookTrue(loader, "com.oplus.linker.keymouselink.utils.CommonUtils",
                "isLocalDeviceSupportKMShare", new Class<?>[]{Context.class});
        hookTrue(loader, "com.oplus.linker.keymouselink.utils.CommonUtils",
                "isLocalDeviceSupportKMShare", new Class<?>[0]);
        hookTrue(loader, "com.oplus.linker.keymouselink.utils.CommonUtils$Companion",
                "isLocalDeviceSupportKMShare", new Class<?>[]{Context.class});

        log("hooks installed: l10.l=" + lHook);
    }

    private boolean hookTrue(ClassLoader loader, String className, String methodName,
                             Class<?>[] parameterTypes) {
        try {
            Class<?> type = Class.forName(className, false, loader);
            Method method = type.getDeclaredMethod(methodName, parameterTypes);
            hook(method)
                    .setExceptionMode(XposedInterface.ExceptionMode.PASSTHROUGH)
                    .intercept(chain -> Boolean.TRUE);
            Log.i(TAG, "hooked " + className + "#" + methodName);
            return true;
        } catch (Throwable failure) {
            Log.w(TAG, "cannot hook " + className + "#" + methodName, failure);
            try {
                log(Log.WARN, TAG, "cannot hook " + className + "#" + methodName, failure);
            } catch (Throwable ignored) {
                // Host logging is best effort.
            }
            return false;
        }
    }

    private void log(String message) {
        try {
            log(Log.INFO, TAG, message);
        } catch (Throwable ignored) {
            // Host logging is best effort.
        }
    }
}
