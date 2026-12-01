import subprocess
from pathlib import Path
from tempfile import TemporaryDirectory
import unittest

SOURCES = Path(__file__).parent / 'src/xyz/aaron/superamap/release'

ANDROID = {
    'android/util/Log.java': '''package android.util;
        public class Log {
          public static int i(String t, String m) { return 0; }
          public static int w(String t, String m) { return 0; }
          public static int w(String t, String m, Throwable e) { return 0; }
          public static int e(String t, String m, Throwable e) { return 0; }
        }''',
    'android/os/Bundle.java': '''package android.os;
        import java.util.*;
        public class Bundle {
          private final Map<String, Boolean> map = new HashMap<>();
          public void putBoolean(String k, boolean v) { map.put(k, v); }
          public boolean getBoolean(String k) { return map.getOrDefault(k, false); }
          public boolean getBoolean(String k, boolean d) { return map.getOrDefault(k, d); }
        }''',
    'android/os/IBinder.java': '''package android.os;
        public interface IBinder {}''',
    'android/os/Handler.java': '''package android.os;
        public class Handler {}''',
    'android/os/ResultReceiver.java': '''package android.os;
        public class ResultReceiver {
          public ResultReceiver(Handler handler) {}
          protected void onReceiveResult(int code, Bundle data) {}
          public void send(int code, Bundle data) { onReceiveResult(code, data); }
        }''',
    'android/os/SystemProperties.java': '''package android.os;
        import java.util.*;
        public class SystemProperties {
          public static final Map<String, String> props = new HashMap<>();
          public static String get(String k) { return props.getOrDefault(k, ""); }
          public static String get(String k, String d) { return props.getOrDefault(k, d); }
          public static void set(String k, String v) { props.put(k, v); }
        }''',
    'android/os/ServiceManager.java': '''package android.os;
        public class ServiceManager {
          public static IBinder binder = new IBinder() {};
          public static IBinder getService(String name) { return "connectivity".equals(name) ? binder : null; }
        }''',
    'android/net/IConnectivityManager.java': '''package android.net;
        import android.os.*;
        public interface IConnectivityManager {
          void startTethering(int type, ResultReceiver receiver, boolean showUi, String pkg);
          void stopTethering(int type, String pkg);
          public static class Stub {
            public static IConnectivityManager instance;
            public static IConnectivityManager asInterface(IBinder b) { return instance; }
          }
        }''',
    'android/content/ContentResolver.java': '''package android.content;
        public class ContentResolver {}''',
    'android/provider/Settings.java': '''package android.provider;
        import android.content.ContentResolver;
        import java.util.*;
        public class Settings {
          public static class Global {
            public static final String ADB_ENABLED = "adb_enabled";
            public static final Map<String, Integer> ints = new HashMap<>();
            public static int getInt(ContentResolver cr, String name, int def) { return ints.getOrDefault(name, def); }
            public static boolean putInt(ContentResolver cr, String name, int val) { ints.put(name, val); return true; }
          }
        }''',
    'android/content/SharedPreferences.java': '''package android.content;
        import java.util.*;
        public class SharedPreferences {
          public final Map<String, Boolean> store = new HashMap<>();
          public boolean getBoolean(String k, boolean d) { return store.getOrDefault(k, d); }
          public Editor edit() { return new Editor(this); }
          public static class Editor {
            private final SharedPreferences owner;
            private final Map<String, Boolean> staged = new HashMap<>();
            Editor(SharedPreferences o) { this.owner = o; }
            public Editor putBoolean(String k, boolean v) { staged.put(k, v); return this; }
            public boolean commit() { owner.store.putAll(staged); return true; }
          }
        }''',
    'android/content/Intent.java': '''package android.content;
        public class Intent {
          public static final String ACTION_BOOT_COMPLETED = "android.intent.action.BOOT_COMPLETED";
          private final String action;
          public Intent(String action) { this.action = action; }
          public String getAction() { return action; }
        }''',
    'android/content/BroadcastReceiver.java': '''package android.content;
        public abstract class BroadcastReceiver {
          public static PendingResult nextPending;
          public static class PendingResult {
            public volatile boolean finished;
            public void finish() { finished = true; }
          }
          public final PendingResult goAsync() {
            PendingResult p = new PendingResult();
            nextPending = p;
            return p;
          }
          public abstract void onReceive(Context context, Intent intent);
        }''',
    'android/net/wifi/WifiManager.java': '''package android.net.wifi;
        public class WifiManager {
          public volatile boolean staEnabled = false;
          public volatile int apState = 11;
          public boolean isWifiEnabled() { return staEnabled; }
          public boolean setWifiEnabled(boolean on) { staEnabled = on; return true; }
          public int getWifiApState() { return apState; }
        }''',
    'android/content/Context.java': '''package android.content;
        import android.net.wifi.WifiManager;
        import java.util.*;
        public class Context {
          public static final int MODE_PRIVATE = 0;
          public static final String WIFI_SERVICE = "wifi";
          public final ContentResolver resolver = new ContentResolver();
          public final Map<String, SharedPreferences> prefsMap = new HashMap<>();
          public WifiManager wifi = new WifiManager();
          public Context getApplicationContext() { return this; }
          public ContentResolver getContentResolver() { return resolver; }
          public SharedPreferences getSharedPreferences(String name, int mode) {
            return prefsMap.computeIfAbsent(name, k -> new SharedPreferences());
          }
          public Object getSystemService(String name) { return WIFI_SERVICE.equals(name) ? wifi : null; }
          public String getPackageName() { return "com.autonavi.amapauto"; }
        }''',
}

HARNESS = '''package xyz.aaron.superamap.release;

import android.content.*;
import android.net.IConnectivityManager;
import android.os.*;
import android.provider.Settings;

public class SystemSettingsTest {
    static void check(boolean b) { if (!b) throw new AssertionError(); }

    public static void main(String[] args) throws Exception {
        Context ctx = new Context();
        SystemProperties.props.put("persist.sv.debug.adb_enable", "1");
        SystemProperties.props.put("service.adb.tcp.port", "0");
        Settings.Global.ints.put(Settings.Global.ADB_ENABLED, 1);

        final int[] apFailUntilAttempt = {0};
        final int[] startCalls = {0};
        IConnectivityManager.Stub.instance = new IConnectivityManager() {
            @Override public void startTethering(int type, ResultReceiver receiver, boolean showUi, String pkg) {
                startCalls[0]++;
                if (startCalls[0] <= apFailUntilAttempt[0]) {
                    receiver.send(1, null);
                } else {
                    ctx.wifi.apState = 13;
                    receiver.send(0, null);
                }
            }
            @Override public void stopTethering(int type, String pkg) {
                ctx.wifi.apState = 11;
            }
        };

        // 1. Disabling USB ADB updates both Settings.Global and persist.sv.debug.adb_enable.
        Bundle b = SystemSettings.set(ctx, "usb_adb", false);
        check(!b.getBoolean("usb_adb"));
        check(Settings.Global.ints.get(Settings.Global.ADB_ENABLED) == 0);
        check("0".equals(SystemProperties.props.get("persist.sv.debug.adb_enable")));

        // External EngMode enable should reflect cleanly in get().
        SystemProperties.props.put("persist.sv.debug.adb_enable", "1");
        Settings.Global.ints.put(Settings.Global.ADB_ENABLED, 1);
        check(SystemSettings.get(ctx).getBoolean("usb_adb"));

        // 2. Enabling hotspot disables STA Wi-Fi first and reaches state 13.
        ctx.wifi.staEnabled = true;
        b = SystemSettings.set(ctx, "hotspot", true);
        check(b.getBoolean("hotspot"));
        check(!ctx.wifi.staEnabled);
        check(ctx.wifi.apState == 13);

        // 3. Reboot scenario: AP starts OFF; boot attempt 1 fails, attempt 2 succeeds cleanly.
        ctx.wifi.apState = 11;
        ctx.wifi.staEnabled = true;
        startCalls[0] = 0;
        apFailUntilAttempt[0] = 1;
        SettingsBootReceiver receiver = new SettingsBootReceiver();
        receiver.onReceive(ctx, new Intent(Intent.ACTION_BOOT_COMPLETED));
        BroadcastReceiver.PendingResult pending = BroadcastReceiver.nextPending;
        check(pending != null);
        // During active boot retry, get() preserves ON intent.
        check(SystemSettings.get(ctx).getBoolean("hotspot"));
        long deadline = System.currentTimeMillis() + 15000L;
        while (!pending.finished && System.currentTimeMillis() < deadline) Thread.sleep(100);
        check(pending.finished);
        check(startCalls[0] == 2);
        check(ctx.wifi.apState == 13 && !ctx.wifi.staEnabled);
        check(SystemSettings.get(ctx).getBoolean("hotspot"));

        // 4. External system hotspot off is reconciled cleanly by get().
        ctx.wifi.apState = 11;
        check(!SystemSettings.get(ctx).getBoolean("hotspot"));

        // 5. Re-enable hotspot, then simulate persistent boot failure across all retries -> syncs to false.
        check(SystemSettings.set(ctx, "hotspot", true).getBoolean("hotspot"));
        ctx.wifi.apState = 11;
        startCalls[0] = 0;
        apFailUntilAttempt[0] = 99;
        receiver.onReceive(ctx, new Intent(Intent.ACTION_BOOT_COMPLETED));
        pending = BroadcastReceiver.nextPending;
        deadline = System.currentTimeMillis() + 25000L;
        while (!pending.finished && System.currentTimeMillis() < deadline) Thread.sleep(100);
        check(pending.finished);
        check(startCalls[0] == 5);
        check(!SystemSettings.get(ctx).getBoolean("hotspot"));

        System.out.println("SystemSettings assertions passed");
    }
}
'''


class SystemSettingsTests(unittest.TestCase):
    def test_usb_adb_and_hotspot_boot_reconciliation(self):
        with TemporaryDirectory() as tmp:
            root = Path(tmp)
            src = root / 'src'
            out = root / 'classes'
            out.mkdir()
            files = []
            for rel, content in ANDROID.items():
                p = src / rel
                p.parent.mkdir(parents=True, exist_ok=True)
                p.write_text(content, encoding='utf-8')
                files.append(str(p))
            for name in ('SystemSettings.java', 'SettingsBootReceiver.java'):
                files.append(str(SOURCES / name))
            test_file = src / 'xyz/aaron/superamap/release/SystemSettingsTest.java'
            test_file.parent.mkdir(parents=True, exist_ok=True)
            test_file.write_text(HARNESS, encoding='utf-8')
            files.append(str(test_file))
            compiled = subprocess.run(['javac', '-encoding', 'UTF-8', '-d', str(out), *files],
                                      capture_output=True, text=True, check=False)
            self.assertEqual(compiled.returncode, 0, compiled.stderr)
            res = subprocess.run(['java', '-cp', str(out), 'xyz.aaron.superamap.release.SystemSettingsTest'],
                                 capture_output=True, text=True, check=False)
            self.assertEqual(res.returncode, 0, res.stderr + res.stdout)


if __name__ == '__main__':
    unittest.main()
