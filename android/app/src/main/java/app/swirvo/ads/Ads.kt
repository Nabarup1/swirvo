package app.swirvo.ads

import android.app.Activity
import android.content.Context
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import app.swirvo.BuildConfig
import app.swirvo.core.Prefs
import com.google.android.gms.ads.AdError
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.AdSize
import com.google.android.gms.ads.AdView
import com.google.android.gms.ads.FullScreenContentCallback
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.MobileAds
import com.google.android.gms.ads.interstitial.InterstitialAd
import com.google.android.gms.ads.interstitial.InterstitialAdLoadCallback
import com.google.android.ump.ConsentInformation
import com.google.android.ump.ConsentRequestParameters
import com.google.android.ump.UserMessagingPlatform
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Google's consent message first, then ads. Rules (docs/20-android-app.md §2):
 * a banner on the Files and Tools screens only; a full-screen ad only when the person goes
 * back after a finished task, from their third task on, at most once every four minutes.
 */
object Ads {
    private const val GAP_MS = 4 * 60_000L
    private const val FIRST_AFTER_TASKS = 3

    private val started = AtomicBoolean(false)
    private val asked = AtomicBoolean(false)
    private val _ready = MutableStateFlow(false)
    val ready: StateFlow<Boolean> = _ready.asStateFlow()

    private val _privacyOptions = MutableStateFlow(false)

    /** True where the law asks for a way to change ad choices later (Settings shows it). */
    val privacyOptions: StateFlow<Boolean> = _privacyOptions.asStateFlow()

    private var interstitial: InterstitialAd? = null
    private var loading = false

    /** Ask for consent where needed (once per launch), then start the ads SDK. */
    fun gather(activity: Activity) {
        if (asked.getAndSet(true)) return
        val info = UserMessagingPlatform.getConsentInformation(activity)
        info.requestConsentInfoUpdate(
            activity,
            ConsentRequestParameters.Builder().build(),
            {
                UserMessagingPlatform.loadAndShowConsentFormIfRequired(activity) {
                    update(info)
                    if (info.canRequestAds()) start(activity.applicationContext)
                }
            },
            { update(info) },
        )
        // Consent from an earlier launch: ads can start while the update runs.
        if (info.canRequestAds()) start(activity.applicationContext)
    }

    private fun update(info: ConsentInformation) {
        _privacyOptions.value =
            info.privacyOptionsRequirementStatus == ConsentInformation.PrivacyOptionsRequirementStatus.REQUIRED
    }

    private fun start(context: Context) {
        if (started.getAndSet(true)) return
        // Google asks for this off the main thread; ads load once it reports back.
        Thread { MobileAds.initialize(context) { _ready.value = true } }.start()
    }

    fun showPrivacyOptions(activity: Activity) {
        UserMessagingPlatform.showPrivacyOptionsForm(activity) {
            update(UserMessagingPlatform.getConsentInformation(activity))
        }
    }

    private fun preload(context: Context) {
        if (!_ready.value || interstitial != null || loading) return
        loading = true
        InterstitialAd.load(
            context,
            BuildConfig.AD_INTERSTITIAL,
            AdRequest.Builder().build(),
            object : InterstitialAdLoadCallback() {
                override fun onAdLoaded(ad: InterstitialAd) {
                    interstitial = ad
                    loading = false
                }

                override fun onAdFailedToLoad(error: LoadAdError) {
                    loading = false
                }
            },
        )
    }

    /** A task just finished: get a full-screen ad ready if one may be shown later. */
    fun taskFinished(context: Context, prefs: Prefs) {
        prefs.tasksDone += 1
        if (prefs.tasksDone >= FIRST_AFTER_TASKS) preload(context.applicationContext)
    }

    /** The person is going back from a finished task. */
    fun afterTask(activity: Activity, prefs: Prefs) {
        val now = System.currentTimeMillis()
        if (prefs.tasksDone < FIRST_AFTER_TASKS || now - prefs.lastFullScreenAd < GAP_MS) return
        val ad = interstitial ?: return
        interstitial = null
        ad.fullScreenContentCallback = object : FullScreenContentCallback() {
            override fun onAdFailedToShowFullScreenContent(error: AdError) {
                preload(activity.applicationContext)
            }
        }
        prefs.lastFullScreenAd = now
        ad.show(activity)
    }
}

/** The anchored banner. Nothing at all until consent allows ads. */
@Composable
fun BannerAd(modifier: Modifier = Modifier) {
    val ready by Ads.ready.collectAsState()
    if (!ready || LocalInspectionMode.current) return
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val context = LocalContext.current
        val width = maxWidth.value.toInt()
        val size = remember(width) { AdSize.getLargeAnchoredAdaptiveBannerAdSize(context, width) }
        AndroidView(
            modifier = Modifier.fillMaxWidth().height(size.height.dp),
            factory = {
                AdView(it).apply {
                    adUnitId = BuildConfig.AD_BANNER
                    setAdSize(size)
                    loadAd(AdRequest.Builder().build())
                }
            },
            onRelease = { it.destroy() },
        )
    }
}
