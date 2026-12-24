package dev.skrez.cacheclear;

import android.app.Activity;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.net.Uri;
import android.os.Bundle;
import android.os.Environment;
import android.os.StatFs;
import android.os.storage.StorageManager;
import android.provider.Settings;
import android.system.OsConstants;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/**
 * Cache Clear - one tap, clears the cache of every app on the device.
 *
 * HOW THIS ACTUALLY WORKS, because almost every "cleaner" app lies about it:
 *
 * The permission that lets an app wipe other apps' caches directly,
 * android.permission.CLEAR_APP_CACHE, is protection level signature|privileged.
 * No app installed from a store or a GitHub release can ever hold it. Any app
 * claiming to silently clear all caches is either doing nothing, or driving the
 * Settings UI through an accessibility service.
 *
 * The one legitimate public route is StorageManager.ACTION_CLEAR_APP_CACHE
 * (API 30+). It asks the system to clear app cache directories across the
 * device. The system shows its own confirmation dialog naming the app that
 * asked - that dialog is deliberate and cannot be bypassed - and returns
 * RESULT_OK if the cache was cleared, EIO on failure, RESULT_CANCELED if the
 * user declined.
 *
 * So: one tap plus one system confirmation. That is as close to one click as
 * Android permits, and this app does not pretend otherwise.
 */
public class MainActivity extends Activity {

    private static final int REQ_CLEAR = 1;

    private TextView storageLine;
    private TextView resultLine;
    private Button clearBtn;
    private Button grantBtn;

    /** Free bytes measured just before the clear, so we can report the delta. */
    private long freeBefore = -1;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(buildUi());
    }

    @Override
    protected void onResume() {
        super.onResume();
        refresh();
    }

    private View buildUi() {
        int pad = dp(20);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(getColor(R.color.bg));
        root.setPadding(pad, dp(36), pad, pad);
        root.setFitsSystemWindows(true);

        TextView title = new TextView(this);
        title.setText("Arch Cleaner");
        title.setTextColor(getColor(R.color.accent));
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 26);
        root.addView(title);

        storageLine = new TextView(this);
        storageLine.setTextColor(getColor(R.color.dim));
        storageLine.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        storageLine.setPadding(0, dp(10), 0, dp(24));
        root.addView(storageLine);

        clearBtn = new Button(this);
        clearBtn.setText("Clear all app caches");
        clearBtn.setAllCaps(false);
        clearBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17);
        clearBtn.setPadding(pad, pad, pad, pad);
        clearBtn.setBackgroundTintList(tint(getColor(R.color.accent)));
        clearBtn.setTextColor(tint(getColor(R.color.on_accent)));
        clearBtn.setOnClickListener(v -> clearCaches());
        root.addView(clearBtn, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        grantBtn = new Button(this);
        grantBtn.setText("Grant All files access");
        grantBtn.setAllCaps(false);
        grantBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        grantBtn.setBackgroundTintList(tint(getColor(R.color.accent_dim)));
        grantBtn.setTextColor(tint(getColor(R.color.on_accent)));
        grantBtn.setOnClickListener(v -> openAllFilesSettings());
        root.addView(grantBtn, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        resultLine = new TextView(this);
        resultLine.setTextColor(getColor(R.color.text));
        resultLine.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        resultLine.setPadding(0, dp(22), 0, 0);
        resultLine.setGravity(Gravity.START);
        root.addView(resultLine);

        TextView note = new TextView(this);
        note.setText("Android does not let any ordinary app wipe other apps' caches "
                + "directly \u2014 that permission is reserved for the system. This app uses "
                + "the one public route Android provides, so the system shows its own "
                + "confirmation before anything is deleted.\n\n"
                + "Clearing caches frees storage. It does not free RAM and does not make "
                + "the phone faster \u2014 apps rebuild their caches afterwards, which costs "
                + "some CPU, battery and sometimes mobile data. Worth doing when you need "
                + "the space, not as routine maintenance.");
        note.setTextColor(getColor(R.color.dim));
        note.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        note.setPadding(0, dp(28), 0, 0);
        note.setLineSpacing(dp(3), 1f);
        root.addView(note);

        ScrollView sv = new ScrollView(this);
        sv.setBackgroundColor(getColor(R.color.bg));
        sv.addView(root);
        return sv;
    }

    /**
     * Colour that fades when the view is disabled. A flat ColorStateList
     * paints a disabled button exactly like an enabled one, which makes the
     * clear button look tappable while it is not.
     */
    private static ColorStateList tint(int c) {
        return new ColorStateList(
                new int[][] { new int[] { -android.R.attr.state_enabled }, new int[0] },
                new int[] { (c & 0x00FFFFFF) | 0x3D000000, c });
    }

    private int dp(int v) {
        return (int) TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, v, getResources().getDisplayMetrics());
    }

    /** Free/total bytes on the data partition. */
    private long freeBytes() {
        StatFs fs = new StatFs(Environment.getDataDirectory().getPath());
        return fs.getAvailableBytes();
    }

    private long totalBytes() {
        StatFs fs = new StatFs(Environment.getDataDirectory().getPath());
        return fs.getTotalBytes();
    }

    /**
     * Whether this device actually ships the system cache-clearing screen.
     * ACTION_CLEAR_APP_CACHE is API 30+, but it is handled by a system app
     * (MediaProvider on stock Android) that a given build is free not to
     * include, so resolving it is the only honest way to know.
     */
    private boolean clearScreenExists() {
        return new Intent(StorageManager.ACTION_CLEAR_APP_CACHE)
                .resolveActivity(getPackageManager()) != null;
    }

    private void refresh() {
        long free = freeBytes();
        long total = totalBytes();
        storageLine.setText(fmt(free) + " free of " + fmt(total));

        if (!clearScreenExists()) {
            grantBtn.setVisibility(View.GONE);
            clearBtn.setEnabled(false);
            resultLine.setText("This phone does not provide Android's cache-clearing "
                    + "screen, so no app can clear other apps' caches on it. Clear them "
                    + "one app at a time in Settings \u203a Apps \u203a Storage.");
            return;
        }

        boolean granted = Environment.isExternalStorageManager();
        grantBtn.setVisibility(granted ? View.GONE : View.VISIBLE);
        clearBtn.setEnabled(granted);
        if (!granted) {
            resultLine.setText("Needs \u201cAll files access\u201d before it can ask the "
                    + "system to clear caches. Tap the button below, turn Arch Cleaner on, "
                    + "then come back.");
        }
    }

    /**
     * Opens the All-files-access screen. Tried in order of how pleasant they
     * are, resolving each before launching rather than relying on exceptions.
     *
     * Measured on a Galaxy A03s (One UI 5.1): the per-app screen,
     * MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, does not exist on this phone,
     * so the device-wide list is the one that actually gets used here.
     */
    private void openAllFilesSettings() {
        Intent perApp = new Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION);
        perApp.setData(Uri.parse("package:" + getPackageName()));

        Intent appDetails = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS);
        appDetails.setData(Uri.parse("package:" + getPackageName()));

        Intent[] tries = {
                perApp,
                new Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION),
                appDetails
        };

        for (Intent i : tries) {
            if (i.resolveActivity(getPackageManager()) == null) continue;
            try {
                startActivity(i);
                return;
            } catch (Throwable ignored) {
                // Resolved but refused to start; fall through to the next one.
            }
        }
        resultLine.setText("Could not open the All files access screen on this phone. "
                + "Settings \u203a Apps \u203a Arch Cleaner \u203a Permissions \u203a "
                + "All files access.");
    }

    private void clearCaches() {
        freeBefore = freeBytes();
        resultLine.setText("Asking the system to clear caches\u2026");
        try {
            Intent i = new Intent(StorageManager.ACTION_CLEAR_APP_CACHE);
            startActivityForResult(i, REQ_CLEAR);
        } catch (Throwable t) {
            resultLine.setText("This phone does not provide the cache-clearing screen. "
                    + "Nothing was changed.");
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != REQ_CLEAR) return;

        long freed = freeBefore < 0 ? -1 : freeBytes() - freeBefore;

        if (resultCode == RESULT_OK) {
            if (freed > 0) {
                resultLine.setText("Cleared. Freed " + fmt(freed) + ".");
            } else {
                // The system reported success but the partition did not grow.
                // Say so rather than invent a number.
                resultLine.setText("System reported the cache was cleared, but free "
                        + "space did not change measurably. There may have been little "
                        + "cache to clear.");
            }
        } else if (resultCode == OsConstants.EIO) {
            resultLine.setText("The system hit an error while clearing the cache. "
                    + "Nothing may have been freed.");
        } else {
            resultLine.setText("Cancelled \u2014 nothing was cleared.");
        }
        refresh();
    }

    /** Bytes as a short human string. Uses GB/MB in the 1000-based sense. */
    private static String fmt(long b) {
        if (b < 0) return "unknown";
        if (b >= 1000L * 1000L * 1000L) {
            return String.format(java.util.Locale.US, "%.2f GB", b / 1e9);
        }
        if (b >= 1000L * 1000L) {
            return String.format(java.util.Locale.US, "%.0f MB", b / 1e6);
        }
        return String.format(java.util.Locale.US, "%.0f KB", b / 1e3);
    }
}
