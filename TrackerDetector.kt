package com.versionhunterx.core

/** Ищет следы известных рекламных/аналитических SDK по именам классов внутри dex. */
object TrackerDetector {
    private val sigs = mapOf(
        "com/google/firebase/analytics" to "Firebase Analytics",
        "com/google/firebase/crashlytics" to "Crashlytics",
        "com/google/android/gms/ads" to "Google AdMob",
        "com/facebook/ads" to "Facebook Ads",
        "com/facebook/appevents" to "Facebook Analytics",
        "com/appsflyer" to "AppsFlyer",
        "com/adjust/sdk" to "Adjust",
        "com/flurry" to "Flurry",
        "com/mixpanel" to "Mixpanel",
        "com/unity3d/ads" to "Unity Ads",
        "com/applovin" to "AppLovin",
        "com/ironsource" to "ironSource",
        "com/vungle" to "Vungle",
        "com/yandex/metrica" to "Яндекс Метрика",
        "com/my/tracker" to "myTracker",
        "io/sentry" to "Sentry"
    )

    fun find(dexAsLatin1: String): List<String> = sigs.filterKeys { dexAsLatin1.contains(it) }.values.distinct()
}
