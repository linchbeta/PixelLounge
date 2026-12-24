/*
 * SPDX-License-Identifier: GPL-3.0-or-later
 * Adapted for the embedded player from the RetroArch team's v1.22.2
 * pkg/android/phoenix-common/src/com/retroarch/browser/retroactivity/RetroActivityCommon.java
 * and RetroActivityCamera.java. See README.md for sources and changes.
 */
package com.retroarch.browser.retroactivity;

import android.app.NativeActivity;
import android.app.UiModeManager;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.UriPermission;
import android.content.pm.ActivityInfo;
import android.content.res.Configuration;
import android.media.AudioAttributes;
import android.net.Uri;
import android.os.BatteryManager;
import android.os.Build;
import android.os.PowerManager;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.os.storage.StorageManager;
import android.os.storage.StorageVolume;
import android.util.Log;
import android.view.InputDevice;
import android.view.Surface;
import android.view.accessibility.AccessibilityManager;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** JNI entry points used by frontend/drivers/platform_unix.c in RetroArch v1.22.2. */
@SuppressWarnings("deprecation")
public class RetroActivityCommon extends NativeActivity {
    protected static final String TAG = "RetroActivity";
    private static final int OPEN_TREE = 1;
    protected volatile boolean sustainedPerformanceMode = true;

    // The library exports three JNI methods with this exact declaring class.
    static {
        System.loadLibrary("retroarch-activity");
    }

    public native void coreInstallInitiated(String name, boolean successful);
    public native void coreInstallStatusChanged(String[] names, int status, long downloaded, long total);
    public native void safTreeAdded(String tree);

    // The native frontend resolves even the callbacks for disabled features.
    // All cores ship in nativeLibraryDir. Never install, unlink or replace a core.
    public boolean isPlayStoreBuild() { return false; }
    public String[] getAvailableCores() { return new String[0]; }
    public String[] getInstalledCores() { return new String[0]; }
    public void downloadCore(String name) { }
    public void deleteCore(String name) { }

    public void onRetroArchExit() {
        // The native shutdown path handles the :game process. Leave the menu task intact.
        finish();
    }

    public boolean isAndroidTV() {
        UiModeManager manager = (UiModeManager) getSystemService(UI_MODE_SERVICE);
        return (manager != null ? manager.getCurrentModeType() :
                getResources().getConfiguration().uiMode & Configuration.UI_MODE_TYPE_MASK)
                == Configuration.UI_MODE_TYPE_TELEVISION;
    }

    public String getUserLanguageString() {
        Locale locale = Locale.getDefault();
        String language = locale.getLanguage();
        if (language.isEmpty()) return "en";
        String country = locale.getCountry();
        return country.isEmpty() ? language : language + "_" + country;
    }

    public void setSustainedPerformanceMode(boolean on) {
        sustainedPerformanceMode = on;
        PowerManager pm = (PowerManager) getSystemService(POWER_SERVICE);
        if (pm == null || !pm.isSustainedPerformanceModeSupported()) return;
        // Waiting for the main thread here can deadlock a NativeActivity lifecycle callback.
        runOnUiThread(() -> {
            if (!isFinishing() && !isDestroyed())
                getWindow().setSustainedPerformanceMode(sustainedPerformanceMode);
        });
    }

    public void setScreenOrientation(int orientation) {
        runOnUiThread(() -> {
            if (isFinishing() || isDestroyed()) return;
            int requested = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE;
            if (!isAndroidTV() && orientation >= 0 && orientation <= 3) {
                int rotation = getWindowManager().getDefaultDisplay().getRotation();
                boolean upright = rotation == Surface.ROTATION_0 || rotation == Surface.ROTATION_180;
                boolean landscape = getResources().getConfiguration().orientation
                        == Configuration.ORIENTATION_LANDSCAPE;
                int[] order = { ActivityInfo.SCREEN_ORIENTATION_PORTRAIT,
                        ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE,
                        ActivityInfo.SCREEN_ORIENTATION_REVERSE_PORTRAIT,
                        ActivityInfo.SCREEN_ORIENTATION_REVERSE_LANDSCAPE };
                requested = order[(orientation + (upright == landscape ? 1 : 0)) % 4];
            }
            if (getRequestedOrientation() != requested) setRequestedOrientation(requested);
        });
    }

    private Intent batteryStatus() {
        return registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
    }

    public int getBatteryLevel() {
        Intent status = batteryStatus();
        if (status == null) return 0;
        int level = status.getIntExtra(BatteryManager.EXTRA_LEVEL, 0);
        int scale = status.getIntExtra(BatteryManager.EXTRA_SCALE, 100);
        return scale > 0 ? Math.max(0, Math.min(100, level * 100 / scale)) : 0;
    }

    public int getPowerstate() {
        Intent status = batteryStatus();
        // RetroArch FRONTEND_POWERSTATE_NO_SOURCE, CHARGING, CHARGED, ON_POWER_SOURCE.
        if (status == null) return 1;
        switch (status.getIntExtra(BatteryManager.EXTRA_STATUS, -1)) {
            case BatteryManager.BATTERY_STATUS_CHARGING: return 2;
            case BatteryManager.BATTERY_STATUS_FULL: return 3;
            default: return status.getBooleanExtra(BatteryManager.EXTRA_PRESENT, false) ? 4 : 1;
        }
    }

    public void doVibrate(int id, int effect, int strength, int oneShot) {
        try {
            InputDevice device = id < 0 ? null : InputDevice.getDevice(id);
            Vibrator vibrator = id == -1 ? (Vibrator) getSystemService(Context.VIBRATOR_SERVICE)
                    : (device == null ? null : device.getVibrator());
            if (vibrator == null || !vibrator.hasVibrator()) return;
            if (strength <= 0) {
                vibrator.cancel();
                return;
            }
            boolean pulse = oneShot > 0;
            vibrator.vibrate(VibrationEffect.createWaveform(
                    new long[] {0, pulse ? 16 : 1000}, new int[] {0, Math.min(strength, 255)},
                    pulse ? -1 : 0), new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build());
        } catch (SecurityException | IllegalArgumentException unavailable) {
            Log.w(TAG, "Gamepad vibration unavailable", unavailable);
        }
    }

    public void doHapticFeedback(int effect) {
        runOnUiThread(() -> getWindow().getDecorView().performHapticFeedback(effect));
    }

    public boolean isScreenReaderEnabled() {
        AccessibilityManager am = (AccessibilityManager) getSystemService(ACCESSIBILITY_SERVICE);
        return am != null && am.isEnabled() && am.isTouchExplorationEnabled();
    }

    public void accessibilitySpeak(String message) {
        runOnUiThread(() -> getWindow().getDecorView().announceForAccessibility(message));
    }

    public int getVolumeCount() {
        StorageManager sm = getSystemService(StorageManager.class);
        return Build.VERSION.SDK_INT >= 30 && sm != null ? sm.getStorageVolumes().size() : 0;
    }

    public String getVolumePath(String input) {
        if (Build.VERSION.SDK_INT < 30) return "";
        StorageManager sm = getSystemService(StorageManager.class);
        if (sm == null) return "";
        int index;
        try { index = Integer.parseInt(input); }
        catch (NumberFormatException badIndex) { return ""; }
        List<StorageVolume> volumes = sm.getStorageVolumes();
        if (index < 0 || index >= volumes.size()) return "";
        File dir = volumes.get(index).getDirectory();
        return dir == null ? "" : dir.getAbsolutePath();
    }

    // Only a user-initiated directory selection in RetroArch can open a system picker.
    public void requestOpenDocumentTree() {
        runOnUiThread(() -> {
            try {
                startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE), OPEN_TREE);
            } catch (ActivityNotFoundException | SecurityException unavailable) {
                Log.w(TAG, "This device has no accessible directory picker", unavailable);
            }
        });
    }

    @Override
    protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (request != OPEN_TREE || result != RESULT_OK || data == null) return;
        Uri tree = data.getData();
        if (tree == null) return;
        int flags = data.getFlags() & (Intent.FLAG_GRANT_READ_URI_PERMISSION
                | Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
        try {
            getContentResolver().takePersistableUriPermission(tree, flags);
            safTreeAdded(tree.toString());
        } catch (SecurityException denied) {
            Log.w(TAG, "Cannot retain access to this directory", denied);
        }
    }

    public String[] getPersistedSafTrees() {
        List<String> trees = new ArrayList<>();
        for (UriPermission p : getContentResolver().getPersistedUriPermissions()) {
            if (p.isReadPermission() && p.getUri() != null) trees.add(p.getUri().toString());
        }
        return trees.toArray(new String[0]);
    }

    // This build does not request CAMERA or location permissions.
    public void onCameraInit() { }
    public void onCameraStart() { }
    public void onCameraStop() { }
    public void onCameraFree() { }
    public void onCameraSetTexture(int id) { }
    public boolean onCameraPoll() { return false; }
    public void onLocationInit() { }
    public void onLocationFree() { }
    public void onLocationStart() { }
    public void onLocationStop() { }
    public void onLocationSetInterval(int milliseconds, int meters) { }
    public double onLocationGetLatitude() { return 0; }
    public double onLocationGetLongitude() { return 0; }
    public double onLocationGetHorizontalAccuracy() { return 0; }
    public boolean onLocationHasChanged() { return false; }
}
