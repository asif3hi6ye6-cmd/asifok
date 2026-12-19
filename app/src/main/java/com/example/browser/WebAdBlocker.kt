package com.example.browser

import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
import android.webkit.WebResourceResponse
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.io.ByteArrayInputStream
import java.util.Locale

/**
 * Built-in Web Ad, Popunder & Tracker Blocker for NEXTA Browser.
 *
 * Inspects third-party sub-resource requests, ad/popunder navigation redirects,
 * and empty leftover ad containers in WebView without injecting replacement ads.
 */
class WebAdBlocker(context: Context? = null) {

    private val prefs: SharedPreferences? = context?.applicationContext
        ?.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _totalBlockedCount = MutableStateFlow(prefs?.getLong(KEY_TOTAL_BLOCKED, 0L) ?: 0L)
    val totalBlockedCount: StateFlow<Long> = _totalBlockedCount.asStateFlow()

    fun shouldBlock(
        requestUrl: String?,
        pageHost: String?,
        isMainFrame: Boolean,
        adBlockerEnabled: Boolean
    ): Boolean {
        if (!adBlockerEnabled || isMainFrame || requestUrl.isNullOrBlank()) return false

        val uri = try {
            Uri.parse(requestUrl)
        } catch (_: Exception) {
            return false
        }

        val scheme = uri.scheme?.lowercase(Locale.US) ?: return false
        if (scheme != "http" && scheme != "https") return false

        val requestHost = uri.host?.lowercase(Locale.US)?.trimEnd('.') ?: return false
        val cleanPageHost = pageHost?.lowercase(Locale.US)?.trimEnd('.')

        // Never block first-party resources or core media/CDN hosts
        if (cleanPageHost != null && isSameOrParentDomain(requestHost, cleanPageHost)) {
            return false
        }
        if (matchesDomainSet(requestHost, SAFE_CDN_AND_MEDIA_HOSTS)) {
            return false
        }

        if (matchesDomainSet(requestHost, BLOCKED_AD_AND_TRACKER_DOMAINS)) {
            return true
        }

        // Check high-confidence third-party ad/tracker path & subdomain markers
        val path = uri.encodedPath?.lowercase(Locale.US).orEmpty()
        val query = uri.encodedQuery?.lowercase(Locale.US).orEmpty()
        return BLOCKED_THIRD_PARTY_PATH_MARKERS.any { path.contains(it) } ||
            hasAdSubdomainPrefix(requestHost) ||
            (query.contains("ad_type=") && path.contains("ad")) ||
            (query.contains("vast=") || query.contains("adunit="))
    }

    /**
     * Blocks unwanted main-frame popunder/ad-network redirect navigations opened from another site.
     */
    fun shouldBlockNavigation(
        targetUrl: String?,
        pageHost: String?,
        adBlockerEnabled: Boolean
    ): Boolean {
        if (!adBlockerEnabled || targetUrl.isNullOrBlank()) return false
        val uri = runCatching { Uri.parse(targetUrl) }.getOrNull() ?: return false
        val scheme = uri.scheme?.lowercase(Locale.US) ?: return false
        if (scheme != "http" && scheme != "https") return false

        val targetHost = uri.host?.lowercase(Locale.US)?.trimEnd('.') ?: return false
        val cleanPageHost = pageHost?.lowercase(Locale.US)?.trimEnd('.')

        if (cleanPageHost != null && isSameOrParentDomain(targetHost, cleanPageHost)) {
            return false
        }
        if (matchesDomainSet(targetHost, SAFE_CDN_AND_MEDIA_HOSTS)) {
            return false
        }
        if (matchesDomainSet(targetHost, BLOCKED_AD_AND_TRACKER_DOMAINS)) {
            return true
        }
        val path = uri.encodedPath?.lowercase(Locale.US).orEmpty()
        return hasAdSubdomainPrefix(targetHost) ||
            path.contains("/popunder") ||
            path.contains("/afu.php")
    }

    private fun hasAdSubdomainPrefix(host: String): Boolean {
        return host.startsWith("ads.") ||
            host.startsWith("ad.") ||
            host.startsWith("adservice.") ||
            host.startsWith("adserver.") ||
            host.startsWith("pop.") ||
            host.startsWith("popunder.")
    }

    fun recordBlockedRequest(): Long {
        var updated = 0L
        _totalBlockedCount.update { current ->
            updated = current + 1L
            updated
        }
        prefs?.edit()?.putLong(KEY_TOTAL_BLOCKED, updated)?.apply()
        return updated
    }

    fun resetStats() {
        _totalBlockedCount.value = 0L
        prefs?.edit()?.putLong(KEY_TOTAL_BLOCKED, 0L)?.apply()
    }

    fun emptyBlockedResponse(): WebResourceResponse = WebResourceResponse(
        "text/plain",
        "utf-8",
        204,
        "No Content",
        mapOf("X-Nexta-Shield" to "blocked"),
        ByteArrayInputStream(ByteArray(0))
    )

    private fun isSameOrParentDomain(hostA: String, hostB: String?): Boolean {
        if (hostB.isNullOrBlank()) return false
        if (hostA == hostB) return true
        val rootA = registrableDomain(hostA)
        val rootB = registrableDomain(hostB)
        return rootA == rootB
    }

    private fun registrableDomain(host: String): String {
        val parts = host.split('.').filter { it.isNotBlank() }
        if (parts.size < 2) return host
        val secondLevel = parts[parts.size - 2]
        val topLevel = parts.last()
        return if (parts.size >= 3 && topLevel.length == 2 && secondLevel in SECOND_LEVEL_PUBLIC_SUFFIXES) {
            "${parts[parts.size - 3]}.$secondLevel.$topLevel"
        } else {
            "$secondLevel.$topLevel"
        }
    }

    private fun matchesDomainSet(host: String, domainSet: Set<String>): Boolean {
        var candidate = host
        while (candidate.isNotEmpty()) {
            if (domainSet.contains(candidate)) return true
            val dotIndex = candidate.indexOf('.')
            if (dotIndex == -1) break
            candidate = candidate.substring(dotIndex + 1)
        }
        return false
    }

    companion object {
        private const val PREFS_NAME = "nexta_ad_blocker_prefs"
        private const val KEY_TOTAL_BLOCKED = "total_blocked_count"

        /**
         * Injects a lightweight cosmetic CSS rule that hides leftover empty ad containers
         * (e.g. Google AdSense, GPT, Taboola, Outbrain, MGID) cleanly without touching normal content.
         */
        val COSMETIC_HIDE_ADS_JS = """
            (function() {
              try {
                if (document.getElementById('nexta-adblock-style')) return;
                var style = document.createElement('style');
                style.id = 'nexta-adblock-style';
                style.type = 'text/css';
                style.textContent = [
                  'ins.adsbygoogle',
                  '[id^="div-gpt-ad"]',
                  '[id^="google_ads_"]',
                  '[id^="google_ads_iframe"]',
                  '[data-google-query-id]',
                  '[data-ad-slot]',
                  '[data-ad-client]',
                  '.OUTBRAIN',
                  '[data-widget-id*="taboola"]',
                  '[id^="taboola-"]',
                  '.trc_rbox_container',
                  '.mgbox',
                  '[id*="ScriptRoot"]',
                  'amp-ad',
                  'amp-embed',
                  'iframe[src*="doubleclick.net"]',
                  'iframe[src*="googlesyndication.com"]',
                  'iframe[src*="adnxs.com"]',
                  'iframe[src*="taboola.com"]',
                  'iframe[src*="outbrain.com"]'
                ].join(',') + ' { display: none !important; height: 0 !important; min-height: 0 !important; visibility: hidden !important; pointer-events: none !important; }';
                var target = document.head || document.documentElement;
                if (target) target.appendChild(style);
              } catch (e) {}
            })();
        """.trimIndent()

        private val SECOND_LEVEL_PUBLIC_SUFFIXES = setOf(
            "co", "com", "org", "net", "edu", "gov", "ac", "mil", "go", "ne"
        )

        private val SAFE_CDN_AND_MEDIA_HOSTS = setOf(
            "googlevideo.com",
            "ytimg.com",
            "ggpht.com",
            "gstatic.com",
            "googleusercontent.com",
            "cloudfront.net",
            "akamaihd.net",
            "fastly.net"
        )

        private val BLOCKED_THIRD_PARTY_PATH_MARKERS = listOf(
            "/pagead/",
            "/gampad/ads",
            "/ads/ga-audiences",
            "/gtag/js",
            "/fbevents.js",
            "/adsid/",
            "/pixel.gif",
            "/adsystem/",
            "/ads.js",
            "/ad.js",
            "/adframe",
            "/popunder",
            "/vast.xml",
            "/prebid",
            "/adsbygoogle",
            "/gpt.js",
            "/pubads_impl",
            "/show_ads.js",
            "/adserver",
            "/ad_vast"
        )

        private val BLOCKED_AD_AND_TRACKER_DOMAINS = setOf(
            // Google Ads & Analytics trackers on third-party sites
            "doubleclick.net",
            "googlesyndication.com",
            "googleadservices.com",
            "googletagservices.com",
            "googletagmanager.com",
            "google-analytics.com",
            "adservice.google.com",
            "adsensecustomsearchads.com",
            "imasdk.googleapis.com",
            // Programmatic ad exchanges, popunders & video ad networks
            "adnxs.com",
            "appnexus.com",
            "amazon-adsystem.com",
            "criteo.com",
            "criteo.net",
            "outbrain.com",
            "taboola.com",
            "pubmatic.com",
            "rubiconproject.com",
            "openx.net",
            "casalemedia.com",
            "adsrvr.org",
            "advertising.com",
            "adform.net",
            "bidswitch.net",
            "sharethrough.com",
            "smartadserver.com",
            "zedo.com",
            "popads.net",
            "popcash.net",
            "propellerads.com",
            "exoclick.com",
            "realsrv.com",
            "adsterra.com",
            "effectivegatecpm.com",
            "monetag.com",
            "onclickalgo.com",
            "clickadu.com",
            "adcash.com",
            "hilltopads.net",
            "admaven.com",
            "bidvertiser.com",
            "buysellads.com",
            "carbonads.com",
            "chitika.net",
            "clicksor.com",
            "conversantmedia.com",
            "exponential.com",
            "flashtalking.com",
            "mgid.com",
            "revcontent.com",
            "adcolony.com",
            "chartboost.com",
            "applovin.com",
            "vungle.com",
            "unityads.unity3d.com",
            "mediavine.com",
            "adthrive.com",
            "raptive.com",
            "ezoic.net",
            "ezodn.com",
            "33across.com",
            "indexww.com",
            "lijit.com",
            "sovrn.com",
            "teads.tv",
            "spotxchange.com",
            "spotx.tv",
            "springserve.com",
            "fwmrm.net",
            "innovid.com",
            "aniview.com",
            "connatix.com",
            "mediamath.com",
            "mathtag.com",
            "yieldlab.net",
            "sonobi.com",
            "gumgum.com",
            "3lift.com",
            "pubnative.net",
            "richaudience.com",
            "smartclip.net",
            "stickyadstv.com",
            "tremorhub.com",
            "videoamp.com",
            "yieldmo.com",
            "kargo.com",
            "triplelift.com",
            "undertone.com",
            "zemanta.com",
            "inmobi.com",
            "smaato.net",
            "tapjoy.com",
            "fyber.com",
            "ironsrc.com",
            "supersonicads.com",
            "contextweb.com",
            "bidtellect.com",
            "adroll.com",
            "quantserve.com",
            "ads.yahoo.com",
            "adtech.de",
            "amoad.com",
            "juicyads.com",
            "trafficjunky.com",
            "trafficstars.com",
            "plugrush.com",
            "zeroredirect.com",
            "pushwhy.com",
            "a-ads.com",
            "coinzilla.com",
            // Social & analytics cross-site trackers
            "connect.facebook.net",
            "scorecardresearch.com",
            "moatads.com",
            "adsafeprotected.com",
            "doubleverify.com",
            "ads-twitter.com",
            "analytics.twitter.com",
            "ads.tiktok.com",
            "analytics.tiktok.com",
            "analytics.tiktokv.com",
            "ads.pinterest.com",
            "tr.snapchat.com",
            "sc-static.net",
            "ads.reddit.com",
            "events.reddit.com",
            "ads.linkedin.com",
            "px.ads.linkedin.com",
            "bat.bing.com",
            "mc.yandex.ru",
            "an.yandex.ru",
            "ad.mail.ru",
            "hotjar.com",
            "getclicky.com",
            "mixpanel.com",
            "amplitude.com",
            "segment.io",
            "segment.com",
            "omtrdc.net",
            "demdex.net",
            "krxd.net",
            "chartbeat.com",
            "chartbeat.net",
            "newrelic.com",
            "nr-data.net",
            "branch.io",
            "appsflyer.com",
            "adjust.com",
            "kochava.com",
            "singular.net",
            "bluekai.com",
            "exelator.com",
            "rlcdn.com",
            "tapad.com",
            "crwdcntrl.net",
            "addthis.com"
        )
    }
}
