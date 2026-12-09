package com.zunotech.app.utils.advertising;
import android.content.Context;
import android.os.SystemClock;
import androidx.annotation.NonNull;
import com.google.android.gms.ads.AdRequest;
import com.google.android.gms.ads.LoadAdError;
import com.google.android.gms.ads.rewarded.RewardedAd;
import com.google.android.gms.ads.rewarded.RewardedAdLoadCallback;
import com.zunotech.app.callback.Callback;
public class RewardAdAdmob {
    private static final long AD_EXPIRY_MS = 55 * 60 * 1000L;
    private static RewardedAd rewardedAd;
    private static long loadedAt = 0;
    private final Context ctx;
    public RewardAdAdmob(Context ctx) { this.ctx = ctx; }
    public void createAd() {
        if (hasValidAd()) return;
        String unitId = Callback.getAdmobRewardAdID();
        if (unitId == null || unitId.isEmpty()) return;
        RewardedAd.load(ctx, unitId, new AdRequest.Builder().build(), new RewardedAdLoadCallback() {
            @Override public void onAdFailedToLoad(@NonNull LoadAdError e) { RewardAdAdmob.setAd(null); }
            @Override public void onAdLoaded(@NonNull RewardedAd ad) { RewardAdAdmob.setAd(ad); }
        });
    }
    private static boolean hasValidAd() {
        return rewardedAd != null && SystemClock.elapsedRealtime() - loadedAt < AD_EXPIRY_MS;
    }
    public RewardedAd getAd() { if (!hasValidAd()) { rewardedAd = null; } return rewardedAd; }
    public static void setAd(RewardedAd ad) { rewardedAd = ad; loadedAt = ad != null ? SystemClock.elapsedRealtime() : 0; }
}