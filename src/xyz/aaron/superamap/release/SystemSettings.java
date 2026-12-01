package xyz.aaron.superamap.release;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.SharedPreferences;
import android.net.wifi.WifiManager;
import android.os.Bundle;
import android.os.IBinder;
import android.os.ResultReceiver;
import android.provider.Settings;
import android.util.Log;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/** Persistent USB ADB, network ADB and hotspot state applied by the platform-signed relay. */
public final class SystemSettings {
    private static final String TAG = "SuperAmapSystemSettings";
    private static final String FILE = "superamap-system-settings";
    private static final String INITIALIZED = "initialized";
    private static final String USB = "usb_adb";
    private static final String NETWORK = "network_adb";
    private static final String HOTSPOT = "hotspot";
    private static final String PROP_USB_ADB = "persist.sv.debug.adb_enable";
    private static final int WIFI_AP_STATE_ENABLED = 13;
    private static final int BOOT_RETRY_ATTEMPTS = 5;
    private static final long BOOT_SETTLE_MS = 2000L;
    private static final long BOOT_RETRY_GAP_MS = 2500L;
    private static final long HOTSPOT_POLL_TIMEOUT_MS = 4000L;
    private static final long POLL_STEP_MS = 250L;

    private static final Object PREFS_LOCK = new Object();
    private static final Object ACTION_LOCK = new Object();
    private static volatile boolean hotspotReconciling;
    private static int hotspotGeneration;

    private SystemSettings() {}

    public static Bundle get(Context context) {
        Context app = context.getApplicationContext();
        synchronized (PREFS_LOCK) {
            SharedPreferences prefs = initialize(app);
            boolean usb = syncPref(prefs, USB, prefs.getBoolean(USB, true), readUsb(app));
            boolean network = syncPref(prefs, NETWORK, prefs.getBoolean(NETWORK, true), readNetwork());
            boolean hotspot = prefs.getBoolean(HOTSPOT, false);
            if (!hotspotReconciling) {
                hotspot = syncPref(prefs, HOTSPOT, hotspot, readHotspot(app));
            }
            Bundle result = new Bundle();
            result.putBoolean(USB, usb);
            result.putBoolean(NETWORK, network);
            result.putBoolean(HOTSPOT, hotspot);
            return result;
        }
    }

    public static Bundle set(Context context, String key, boolean enabled) {
        if (!USB.equals(key) && !NETWORK.equals(key) && !HOTSPOT.equals(key)) {
            throw new IllegalArgumentException("Unknown system setting");
        }
        Context app = context.getApplicationContext();
        boolean previous;
        int gen;
        synchronized (PREFS_LOCK) {
            SharedPreferences prefs = initialize(app);
            previous = prefs.getBoolean(key, false);
            if (HOTSPOT.equals(key)) {
                hotspotGeneration++;
                hotspotReconciling = false;
            }
            gen = hotspotGeneration;
        }
        boolean ok;
        synchronized (ACTION_LOCK) {
            if (USB.equals(key)) ok = applyUsb(app, enabled);
            else if (NETWORK.equals(key)) ok = applyNetwork(enabled);
            else ok = applyHotspot(app, enabled, enabled ? 2 : 1, gen);
        }
        synchronized (PREFS_LOCK) {
            SharedPreferences prefs = initialize(app);
            if (!ok) {
                prefs.edit().putBoolean(key, previous).commit();
            } else if (!prefs.edit().putBoolean(key, enabled).commit()) {
                throw new IllegalStateException("Setting not saved");
            }
        }
        return get(app);
    }

    public static void apply(Context context) {
        applyOnBoot(context, null);
    }

    public static void applyOnBoot(Context context, BroadcastReceiver.PendingResult pending) {
        Context app = context.getApplicationContext();
        final boolean usb;
        final boolean network;
        final boolean hotspot;
        final int gen;
        synchronized (PREFS_LOCK) {
            SharedPreferences prefs = initialize(app);
            usb = prefs.getBoolean(USB, true);
            network = prefs.getBoolean(NETWORK, true);
            hotspot = prefs.getBoolean(HOTSPOT, false);
            if (!hotspot) {
                gen = hotspotGeneration;
            } else {
                hotspotGeneration++;
                hotspotReconciling = true;
                gen = hotspotGeneration;
            }
        }
        if (!hotspot) {
            try {
                synchronized (ACTION_LOCK) {
                    applyUsb(app, usb);
                    applyNetwork(network);
                }
            } finally {
                if (pending != null) pending.finish();
            }
            return;
        }
        Thread worker = new Thread(() -> {
            try {
                synchronized (ACTION_LOCK) {
                    applyUsb(app, usb);
                    applyNetwork(network);
                }
                if (!sleepInterruptibly(BOOT_SETTLE_MS) || !isBootGenerationActive(gen)) return;
                boolean enabled = applyHotspotBootWithRetry(app, gen);
                if (!enabled && isBootGenerationActive(gen)) {
                    synchronized (PREFS_LOCK) {
                        if (hotspotGeneration == gen) {
                            initialize(app).edit().putBoolean(HOTSPOT, false).commit();
                            Log.w(TAG, "Hotspot boot enable exhausted retries; synced pref=false");
                        }
                    }
                }
            } finally {
                synchronized (PREFS_LOCK) {
                    if (hotspotGeneration == gen) hotspotReconciling = false;
                }
                if (pending != null) pending.finish();
            }
        }, "SuperAmapBootSettings");
        worker.start();
    }

    private static boolean applyHotspotBootWithRetry(Context app, int gen) {
        for (int attempt = 1; attempt <= BOOT_RETRY_ATTEMPTS; attempt++) {
            if (!isBootGenerationActive(gen)) return false;
            synchronized (ACTION_LOCK) {
                if (!isBootGenerationActive(gen)) return false;
                if (enableHotspotOnce(app, gen)) {
                    Log.i(TAG, "Hotspot boot enable succeeded on attempt " + attempt);
                    return true;
                }
            }
            if (attempt < BOOT_RETRY_ATTEMPTS && !sleepInterruptibly(BOOT_RETRY_GAP_MS)) return false;
        }
        return Boolean.TRUE.equals(readHotspot(app));
    }

    private static boolean isBootGenerationActive(int gen) {
        synchronized (PREFS_LOCK) {
            return hotspotGeneration == gen;
        }
    }

    private static boolean syncPref(SharedPreferences prefs, String key, boolean cached, Boolean live) {
        if (live == null || live == cached) return cached;
        prefs.edit().putBoolean(key, live).commit();
        return live;
    }

    private static boolean applyUsb(Context context, boolean enabled) {
        boolean ok = true;
        if (!setProperty(PROP_USB_ADB, enabled ? "1" : "0")) ok = false;
        try {
            Settings.Global.putInt(context.getContentResolver(), Settings.Global.ADB_ENABLED, enabled ? 1 : 0);
            Log.i(TAG, "USB ADB " + enabled + " prop=" + (enabled ? "1" : "0"));
        } catch (Throwable failure) {
            Log.e(TAG, "USB ADB failed", failure);
            ok = false;
        }
        return ok;
    }

    private static boolean applyNetwork(boolean enabled) {
        String port = enabled ? "5555" : "0";
        boolean ok = setProperty("service.adb.tcp.port", port) & setProperty("persist.adb.tcp.port", port);
        if (ok) Log.i(TAG, "Network ADB port " + port);
        try {
            java.lang.Process process = Runtime.getRuntime().exec(
                    new String[]{"setprop", "ctl.restart", "adbd"});
            int exit = process.waitFor();
            Log.i(TAG, "adbd restart exit=" + exit);
            if (exit != 0) ok = false;
        } catch (Throwable failure) {
            Log.e(TAG, "adbd restart failed", failure);
            ok = false;
        }
        return ok;
    }

    private static boolean applyHotspot(Context context, boolean enabled, int attempts, int gen) {
        if (!enabled) return disableHotspot(context);
        for (int attempt = 1; attempt <= attempts; attempt++) {
            if (!isBootGenerationActive(gen)) return false;
            if (enableHotspotOnce(context, gen)) return true;
            if (attempt < attempts && !sleepInterruptibly(1000L)) return false;
        }
        return Boolean.TRUE.equals(readHotspot(context));
    }

    private static boolean enableHotspotOnce(Context context, int gen) {
        if (Boolean.TRUE.equals(readHotspot(context))) return true;
        try {
            disableWifiStaIfNeeded(context);
            Object service = connectivityService();
            Class<?> contract = Class.forName("android.net.IConnectivityManager");
            CountDownLatch done = new CountDownLatch(1);
            AtomicInteger resultCode = new AtomicInteger(Integer.MIN_VALUE);
            ResultReceiver receiver = new ResultReceiver(null) {
                @Override protected void onReceiveResult(int code, Bundle data) {
                    Log.i(TAG, "Hotspot start result=" + code);
                    resultCode.set(code);
                    done.countDown();
                }
            };
            contract.getMethod("startTethering", Integer.TYPE, ResultReceiver.class, Boolean.TYPE, String.class)
                    .invoke(service, 0, receiver, false, context.getPackageName());
            Log.i(TAG, "Hotspot start requested");
            long deadline = System.currentTimeMillis() + HOTSPOT_POLL_TIMEOUT_MS;
            while (System.currentTimeMillis() < deadline) {
                if (!isBootGenerationActive(gen)) return false;
                if (Boolean.TRUE.equals(readHotspot(context))) return true;
                if (done.getCount() == 0 && resultCode.get() != 0) {
                    Log.w(TAG, "Hotspot start aborted with code=" + resultCode.get());
                    return false;
                }
                if (done.await(POLL_STEP_MS, TimeUnit.MILLISECONDS) && resultCode.get() != 0) {
                    Log.w(TAG, "Hotspot start failed code=" + resultCode.get());
                    return false;
                }
            }
            return Boolean.TRUE.equals(readHotspot(context));
        } catch (Throwable failure) {
            Log.e(TAG, "Hotspot enable failed", failure);
            return false;
        }
    }

    private static boolean disableHotspot(Context context) {
        try {
            Object service = connectivityService();
            Class<?> contract = Class.forName("android.net.IConnectivityManager");
            contract.getMethod("stopTethering", Integer.TYPE, String.class)
                    .invoke(service, 0, context.getPackageName());
            Log.i(TAG, "Hotspot stop requested");
            long deadline = System.currentTimeMillis() + 2500L;
            while (System.currentTimeMillis() < deadline) {
                Boolean state = readHotspot(context);
                if (state != null && !state) return true;
                if (!sleepInterruptibly(POLL_STEP_MS)) break;
            }
            Boolean state = readHotspot(context);
            return state == null || !state;
        } catch (Throwable failure) {
            Log.e(TAG, "Hotspot stop failed", failure);
            return false;
        }
    }

    private static void disableWifiStaIfNeeded(Context context) {
        try {
            WifiManager wifi = (WifiManager) context.getApplicationContext().getSystemService(Context.WIFI_SERVICE);
            if (wifi == null || !wifi.isWifiEnabled()) return;
            Log.i(TAG, "Disabling Wi-Fi STA before enabling hotspot");
            wifi.setWifiEnabled(false);
            long deadline = System.currentTimeMillis() + 1500L;
            while (wifi.isWifiEnabled() && System.currentTimeMillis() < deadline) {
                if (!sleepInterruptibly(POLL_STEP_MS)) break;
            }
        } catch (Throwable failure) {
            Log.w(TAG, "Unable to disable Wi-Fi STA", failure);
        }
    }

    private static Object connectivityService() throws Exception {
        Class<?> manager = Class.forName("android.os.ServiceManager");
        IBinder binder = (IBinder) manager.getMethod("getService", String.class).invoke(null, "connectivity");
        if (binder == null) throw new IllegalStateException("connectivity service missing");
        return Class.forName("android.net.IConnectivityManager$Stub")
                .getMethod("asInterface", IBinder.class).invoke(null, binder);
    }

    private static Boolean readUsb(Context context) {
        try {
            boolean global = Settings.Global.getInt(context.getContentResolver(), Settings.Global.ADB_ENABLED, 1) != 0;
            String prop = getProperty(PROP_USB_ADB, "1");
            if (prop == null) return null;
            return global && "1".equals(prop);
        } catch (Throwable failure) {
            Log.w(TAG, "Read USB ADB failed", failure);
            return null;
        }
    }

    private static Boolean readNetwork() {
        try {
            String port = getProperty("service.adb.tcp.port", "");
            if (port == null) return null;
            return !port.isEmpty() && !"0".equals(port) && !"-1".equals(port);
        } catch (Throwable failure) {
            Log.w(TAG, "Read network ADB failed", failure);
            return null;
        }
    }

    private static Boolean readHotspot(Context context) {
        try {
            WifiManager wifi = (WifiManager) context.getApplicationContext().getSystemService(Context.WIFI_SERVICE);
            if (wifi == null) return null;
            return (Integer) WifiManager.class.getMethod("getWifiApState").invoke(wifi) == WIFI_AP_STATE_ENABLED;
        } catch (Throwable failure) {
            Log.w(TAG, "Read hotspot state failed", failure);
            return null;
        }
    }

    private static String getProperty(String key, String fallback) {
        try {
            Class<?> properties = Class.forName("android.os.SystemProperties");
            String value = (String) properties.getMethod("get", String.class, String.class).invoke(null, key, fallback);
            return value == null ? fallback : value;
        } catch (Throwable failure) {
            Log.w(TAG, "Read property failed: " + key, failure);
            return null;
        }
    }

    private static boolean setProperty(String key, String value) {
        try {
            Class<?> properties = Class.forName("android.os.SystemProperties");
            properties.getMethod("set", String.class, String.class).invoke(null, key, value);
            return true;
        } catch (Throwable failure) {
            Log.e(TAG, "Set property failed: " + key, failure);
            return false;
        }
    }

    private static boolean sleepInterruptibly(long millis) {
        try {
            Thread.sleep(millis);
            return true;
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            return false;
        }
    }

    private static SharedPreferences initialize(Context context) {
        SharedPreferences prefs = context.getSharedPreferences(FILE, Context.MODE_PRIVATE);
        if (prefs.getBoolean(INITIALIZED, false)) return prefs;
        Boolean liveUsb = readUsb(context);
        Boolean liveNetwork = readNetwork();
        Boolean liveHotspot = readHotspot(context);
        prefs.edit()
                .putBoolean(USB, liveUsb != null ? liveUsb : true)
                .putBoolean(NETWORK, liveNetwork != null ? liveNetwork : true)
                .putBoolean(HOTSPOT, liveHotspot != null ? liveHotspot : false)
                .putBoolean(INITIALIZED, true)
                .commit();
        return prefs;
    }
}
