package com.example.ads

import android.app.Activity
import android.content.Context
import android.util.Log
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Campaign
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.R
import com.google.android.gms.ads.AdError
import com.google.android.gms.ads.AdListener
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.AdSize
import com.google.android.gms.ads.AdView
import com.google.android.gms.ads.FullScreenContentCallback
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.MobileAds
import com.google.android.gms.ads.interstitial.InterstitialAd
import com.google.android.gms.ads.interstitial.InterstitialAdLoadCallback
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Manages official Google AdMob SDK initialization, banner slots, and timed interstitials
 * strictly for NEXTA Browser-owned surfaces (Home, New Tab, Downloads, Bookmarks, History, Tabs).
 *
 * Never injects ads into third-party websites and never interrupts active browsing,
 * video playback, or active downloads.
 */
class NextaAdManager(
    private val timeProvider: () -> Long = { System.currentTimeMillis() }
) {
    @Volatile
    private var isInitialized = false

    @Volatile
    private var isLoadingInterstitial = false

    @Volatile
    private var interstitialAd: InterstitialAd? = null

    @Volatile
    var lastInterstitialShownAtMillis: Long = timeProvider()
        private set

    private val _isAdReady = MutableStateFlow(false)
    val isAdReady: StateFlow<Boolean> = _isAdReady.asStateFlow()

    fun initialize(context: Context) {
        if (isInitialized) return
        isInitialized = true
        runCatching {
            MobileAds.initialize(context.applicationContext) {
                Log.d(TAG, "Google Mobile Ads SDK initialized with test IDs.")
            }
        }.onFailure { err ->
            Log.w(TAG, "MobileAds.initialize skipped in this environment: ${err.message}")
        }
    }

    fun preloadInterstitialIfEligible(
        context: Context,
        nextaAdsEnabled: Boolean,
        adIntervalMinutes: Long
    ) {
        if (!nextaAdsEnabled || (adIntervalMinutes != 5L && adIntervalMinutes != 10L)) {
            interstitialAd = null
            _isAdReady.value = false
            return
        }
        if (interstitialAd != null || isLoadingInterstitial) return

        initialize(context)
        isLoadingInterstitial = true
        runCatching {
            val request = AdRequest.Builder().build()
            InterstitialAd.load(
                context.applicationContext,
                TEST_INTERSTITIAL_AD_UNIT_ID,
                request,
                object : InterstitialAdLoadCallback() {
                    override fun onAdLoaded(ad: InterstitialAd) {
                        isLoadingInterstitial = false
                        interstitialAd = ad
                        _isAdReady.value = true
                    }

                    override fun onAdFailedToLoad(error: LoadAdError) {
                        isLoadingInterstitial = false
                        interstitialAd = null
                        _isAdReady.value = false
                        Log.d(TAG, "Interstitial preload failed: ${error.message}")
                    }
                }
            )
        }.onFailure {
            isLoadingInterstitial = false
            _isAdReady.value = false
        }
    }

    fun maybeShowTimedAd(
        activity: Activity?,
        context: Context,
        nextaAdsEnabled: Boolean,
        adIntervalMinutes: Long,
        isOnBrowserOwnedPage: Boolean,
        isVideoPlaybackActive: Boolean,
        hasActiveDownload: Boolean
    ): Boolean {
        if (!shouldShowTimedAd(
                nextaAdsEnabled = nextaAdsEnabled,
                adIntervalMinutes = adIntervalMinutes,
                lastShownAtMillis = lastInterstitialShownAtMillis,
                nowMillis = timeProvider(),
                isOnBrowserOwnedPage = isOnBrowserOwnedPage,
                isVideoPlaybackActive = isVideoPlaybackActive,
                hasActiveDownload = hasActiveDownload
            )
        ) {
            preloadInterstitialIfEligible(context, nextaAdsEnabled, adIntervalMinutes)
            return false
        }

        val ad = interstitialAd
        if (activity == null || activity.isFinishing || activity.isDestroyed || ad == null) {
            preloadInterstitialIfEligible(context, nextaAdsEnabled, adIntervalMinutes)
            return false
        }

        ad.fullScreenContentCallback = object : FullScreenContentCallback() {
            override fun onAdShowedFullScreenContent() {
                lastInterstitialShownAtMillis = timeProvider()
            }

            override fun onAdDismissedFullScreenContent() {
                interstitialAd = null
                _isAdReady.value = false
                preloadInterstitialIfEligible(context, nextaAdsEnabled, adIntervalMinutes)
            }

            override fun onAdFailedToShowFullScreenContent(error: AdError) {
                interstitialAd = null
                _isAdReady.value = false
            }
        }

        return runCatching {
            ad.show(activity)
            lastInterstitialShownAtMillis = timeProvider()
            interstitialAd = null
            _isAdReady.value = false
            true
        }.getOrElse { false }
    }

    companion object {
        private const val TAG = "NextaAdManager"

        // Official Google AdMob Development Test IDs
        const val TEST_APP_ID = "ca-app-pub-3940256099942544~3347511713"
        const val TEST_BANNER_AD_UNIT_ID = "ca-app-pub-3940256099942544/6300978111"
        const val TEST_INTERSTITIAL_AD_UNIT_ID = "ca-app-pub-3940256099942544/1033173712"

        fun shouldShowTimedAd(
            nextaAdsEnabled: Boolean,
            adIntervalMinutes: Long,
            lastShownAtMillis: Long,
            nowMillis: Long,
            isOnBrowserOwnedPage: Boolean,
            isVideoPlaybackActive: Boolean,
            hasActiveDownload: Boolean
        ): Boolean {
            if (!nextaAdsEnabled) return false
            if (adIntervalMinutes != 5L && adIntervalMinutes != 10L) return false
            if (!isOnBrowserOwnedPage) return false
            if (isVideoPlaybackActive || hasActiveDownload) return false
            val elapsed = nowMillis - lastShownAtMillis
            return elapsed >= adIntervalMinutes * 60_000L
        }
    }
}

/**
 * Clean, Material 3 banner placement strictly for NEXTA Browser-owned pages
 * (Home, New Tab, Downloads, Bookmarks, History, Tab Switcher).
 */
@Composable
fun NextaBannerAdSlot(
    enabled: Boolean,
    modifier: Modifier = Modifier
) {
    if (!enabled) return

    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val isInspection = LocalInspectionMode.current

    Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = RoundedCornerShape(14.dp),
        tonalElevation = 1.dp,
        modifier = modifier
            .fillMaxWidth()
            .testTag("nexta_banner_ad_slot")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Outlined.Campaign,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.sponsored_nexta),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Text(
                    text = "AdMob Test Ad",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                )
            }
            Spacer(modifier = Modifier.height(6.dp))

            BoxWithConstraints(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                val widthDp = maxWidth.value.toInt().coerceAtLeast(320)
                var adFailedOrUnavailable by remember { mutableStateOf(false) }

                val adView = remember(context, isInspection, widthDp) {
                    if (isInspection) {
                        null
                    } else {
                        runCatching {
                            AdView(context).apply {
                                setAdSize(AdSize.BANNER)
                                adUnitId = NextaAdManager.TEST_BANNER_AD_UNIT_ID
                                adListener = object : AdListener() {
                                    override fun onAdFailedToLoad(error: LoadAdError) {
                                        adFailedOrUnavailable = true
                                    }

                                    override fun onAdLoaded() {
                                        adFailedOrUnavailable = false
                                    }
                                }
                                loadAd(AdRequest.Builder().build())
                            }
                        }.getOrNull()
                    }
                }

                DisposableEffect(adView, lifecycleOwner) {
                    val observer = LifecycleEventObserver { _, event ->
                        when (event) {
                            Lifecycle.Event.ON_RESUME -> runCatching { adView?.resume() }
                            Lifecycle.Event.ON_PAUSE -> runCatching { adView?.pause() }
                            else -> Unit
                        }
                    }
                    lifecycleOwner.lifecycle.addObserver(observer)
                    onDispose {
                        lifecycleOwner.lifecycle.removeObserver(observer)
                        runCatching { adView?.destroy() }
                    }
                }

                if (adView != null && !adFailedOrUnavailable) {
                    AndroidView(
                        factory = { adView },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 50.dp)
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .background(
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                shape = RoundedCornerShape(10.dp)
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "NEXTA Browser Partner Slot",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}
