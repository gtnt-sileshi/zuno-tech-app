package com.zunotech.app.activity;

import android.app.Activity;
import android.app.ActivityManager;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.content.Context;
import android.content.res.Configuration;
import android.os.Build;
import android.os.Bundle;
import android.os.StrictMode;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.DefaultLifecycleObserver;
import androidx.lifecycle.LifecycleOwner;
import androidx.lifecycle.ProcessLifecycleOwner;
import androidx.multidex.MultiDex;

import com.google.firebase.analytics.FirebaseAnalytics;

import com.zunotech.app.BuildConfig;
import com.zunotech.app.R;
import com.zunotech.app.callback.Callback;
import com.zunotech.app.executor.LoadAbout;
import com.zunotech.app.utils.ThemeManager;
import com.zunotech.app.utils.advertising.AppOpenAdManager;
import com.zunotech.app.utils.helper.DBHelper;
import com.zunotech.app.utils.helper.Helper;
import com.zunotech.app.utils.helper.SPHelper;

public class MyApplication extends android.app.Application implements android.app.Application.ActivityLifecycleCallbacks, DefaultLifecycleObserver {

    private static final java.util.concurrent.Executor BACKGROUND =
            java.util.concurrent.Executors.newSingleThreadExecutor();
    DBHelper dbHelper;
    private SPHelper spHelper;
    private AppOpenAdManager appOpenAdManager;
    private Activity currentActivity;

    @Override
    public void onCreate() {
        super.onCreate();

        this.registerActivityLifecycleCallbacks(this);
        ProcessLifecycleOwner.get().getLifecycle().addObserver(this);
        appOpenAdManager = new AppOpenAdManager(getApplicationContext());

        spHelper = new SPHelper(getApplicationContext());


        // Enable StrictMode in debug builds to catch file URI exposure and other VM violations.
        if (BuildConfig.DEBUG) {
            StrictMode.setVmPolicy(new StrictMode.VmPolicy.Builder()
                    .detectFileUriExposure()
                    .detectLeakedClosableObjects()
                    .detectLeakedRegistrationObjects()
                    .penaltyLog()
                    .build());
        }

        try {
            dbHelper = new DBHelper(getApplicationContext());
            dbHelper.getAbout();
        } catch (Exception e) {
            Log.e("MyApplication", "Error db", e);
        }


        // Ad initialisation creates a WebView and must only run in the main process.
        // Secondary processes (e.g. the :AppMetrica background process) share this
        // Application class but cannot share WebView's data directory — doing so
        // crashes with "Using WebView from more than one process at once".
        if (isMainProcess()) {
            // Restore ad IDs, placement flags and update/maintenance state from the last
            // successful fetch, so the first screen can show ads without waiting for the network.
            LoadAbout.applyCached(getApplicationContext());
            new Helper(getApplicationContext()).initializeAds();
            Callback.setAdCount(0);
            Callback.setLastInterAdTime(0);
        }
        // Work that does not need to block the first frame.
        BACKGROUND.execute(() -> {
            FirebaseAnalytics.getInstance(getApplicationContext());
            createNotificationChannel();
        });

        setThemeEngine();
    }

    private boolean isMainProcess() {
        String processName = null;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            processName = android.app.Application.getProcessName();
        } else {
            ActivityManager am = (ActivityManager) getSystemService(Context.ACTIVITY_SERVICE);
            if (am != null) {
                int pid = android.os.Process.myPid();
                for (ActivityManager.RunningAppProcessInfo info : am.getRunningAppProcesses()) {
                    if (info.pid == pid) {
                        processName = info.processName;
                        break;
                    }
                }
            }
        }
        return processName == null || processName.equals(getPackageName());
    }

    @Override
    protected void attachBaseContext(Context base) {
        super.attachBaseContext(base);
        MultiDex.install(this);
    }

    @Override
    public void onStart(@NonNull LifecycleOwner owner) {
        DefaultLifecycleObserver.super.onStart(owner);
        // Show the app open ad only when:
        //   1. The open ad feature is enabled AND it hasn't been shown yet this session
        //   2. The user is NOT subscribed (subscribers are ad-free)
        //   3. The "ads on" toggle is enabled
        if (Boolean.TRUE.equals(Callback.getIsOpenAd())
                && !Callback.getIsAppOpenAdShown()
                && spHelper.getIsAdOn()) {
            appOpenAdManager.showAdIfAvailable(currentActivity);
        }
    }

    @Override
    public void onActivityCreated(@NonNull Activity activity, @Nullable Bundle savedInstanceState) {
        // this method is empty
    }

    @Override
    public void onActivityStarted(@NonNull Activity activity) {
        if (Boolean.FALSE.equals(appOpenAdManager.getIsShowingAd())) {
            currentActivity = activity;
        }
    }

    @Override
    public void onActivityResumed(@NonNull Activity activity) {
        // this method is empty
    }

    @Override
    public void onActivityPaused(@NonNull Activity activity) {
        // this method is empty
    }

    @Override
    public void onActivityStopped(@NonNull Activity activity) {
        // this method is empty
    }

    @Override
    public void onActivitySaveInstanceState(@NonNull Activity activity, @NonNull Bundle outState) {
        // this method is empty
    }

    @Override
    public void onActivityDestroyed(@NonNull Activity activity) {
        // this method is empty
    }

    public void loadAd(Activity activity) {
        if (Boolean.TRUE.equals(Callback.getIsOpenAd())
                && spHelper != null
                && spHelper.getIsAdOn()) {
            Context ctx = activity != null ? activity : getApplicationContext();
            appOpenAdManager.loadAd(ctx);
        }
    }

    public AppOpenAdManager getAppOpenAdManager() {
        return appOpenAdManager;
    }

    private void setThemeEngine() {
        try {
            // Restore saved night mode on startup
            ThemeManager.applyTheme(getApplicationContext());
            // On first launch, auto-detect system dark mode
            if (Boolean.TRUE.equals(new SPHelper(getApplicationContext()).getIsFirst())) {
                ThemeManager tm = new ThemeManager(getApplicationContext());
                int nightModeFlags = getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK;
                if (nightModeFlags == Configuration.UI_MODE_NIGHT_YES) {
                    if (tm.getThemePage() != ThemeManager.THEME_DARK_GREY) {
                        tm.setThemeMode(true);
                        tm.setThemePage(ThemeManager.THEME_DARK_GREY);
                    }
                } else if (nightModeFlags == Configuration.UI_MODE_NIGHT_NO
                        && tm.getThemePage() != ThemeManager.THEME_CLASSIC) {
                    tm.setThemeMode(false);
                    tm.setThemePage(ThemeManager.THEME_CLASSIC);
                }
            }
        } catch (Exception e) {
            Log.e("MyApplication", "Error set theme engine", e);
        }
    }

    /**
     * Creates the default FCM notification channel for Android 8.0+ (API 26+).
     * Without this, notifications are silently dropped on Oreo and above.
     */
    private void createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationManager manager = getSystemService(NotificationManager.class);
            if (manager == null) return;

            // FCM push notifications
            NotificationChannel fcmChannel = new NotificationChannel(
                    "fcm_default_channel",
                    "Push Notifications",
                    NotificationManager.IMPORTANCE_HIGH
            );
            fcmChannel.setDescription("Push notifications from Zuno Tech");
            manager.createNotificationChannel(fcmChannel);
        }
    }
}