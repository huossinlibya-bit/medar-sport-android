package com.medarsport.app.config;

import android.content.Context;
import android.content.SharedPreferences;

import com.medarsport.app.model.AppSettings;
import com.medarsport.app.model.QualityOption;

public final class AppConfig {

    public static final String APP_TITLE = "MEDAR SPORT – مدار سبورت";
    public static final String APP_SLOGAN_AR = "كل الرياضة في مدار واحد";
    public static final String APP_SLOGAN_EN = "All Sports in One Orbit";
    public static final String APP_VERSION = "2.0";

    public static final String TIMEZONE_ID = "Africa/Tripoli";
    public static final long AUTO_REFRESH_INTERVAL_MS = 60_000L;

    public static final String PROVIDER_ESPN = "ESPN_SOCCER";
    public static final String PROVIDER_THESPORTSDB = "THESPORTSDB";
    public static final String PROVIDER_FOOTBALL_DATA = "FOOTBALL_DATA";

    // Default public sports API (no secret key required) and external streams.json
    public static final String DEFAULT_ESPN_URL =
            "https://site.api.espn.com/apis/site/v2/sports/soccer/all/scoreboard";
    public static final String DEFAULT_THESPORTSDB_URL =
            "https://www.thesportsdb.com/api/v1/json/123/eventsday.php";
    public static final String DEFAULT_FOOTBALL_DATA_URL =
            "https://api.football-data.org/v4/matches";
    public static final String DEFAULT_STREAMS_JSON_URL =
            "https://raw.githubusercontent.com/huossinlibya-bit/medar-sport-android/main/streams.json";

    public static final String DEMO_HLS_STREAM_URL =
            "https://test-streams.mux.dev/x36xhzz/x36xhzz.m3u8";

    private static final String PREFS_CONFIG = "medar_sport_config_v2";
    private static final String KEY_PROVIDER = "api_provider";
    private static final String KEY_API_URL = "api_base_url";
    private static final String KEY_API_TOKEN = "api_auth_token";
    private static final String KEY_STREAMS_URL = "streams_json_url";

    private static final String KEY_LANG = "settings_lang";
    private static final String KEY_DEFAULT_QUALITY = "settings_default_quality";
    private static final String KEY_AUTO_PLAY = "settings_auto_play";
    private static final String KEY_FULLSCREEN = "settings_fullscreen";
    private static final String KEY_AUTO_REFRESH = "settings_auto_refresh";

    private AppConfig() {}

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences(PREFS_CONFIG, Context.MODE_PRIVATE);
    }

    public static String getApiProvider(Context context) {
        return prefs(context).getString(KEY_PROVIDER, PROVIDER_ESPN);
    }

    public static String getMatchesApiBaseUrl(Context context) {
        String provider = getApiProvider(context);
        String fallback = PROVIDER_FOOTBALL_DATA.equals(provider)
                ? DEFAULT_FOOTBALL_DATA_URL
                : (PROVIDER_THESPORTSDB.equals(provider) ? DEFAULT_THESPORTSDB_URL : DEFAULT_ESPN_URL);
        return prefs(context).getString(KEY_API_URL, fallback);
    }

    public static String getMatchesApiToken(Context context) {
        return prefs(context).getString(KEY_API_TOKEN, "");
    }

    public static String getStreamsJsonUrl(Context context) {
        return prefs(context).getString(KEY_STREAMS_URL, DEFAULT_STREAMS_JSON_URL);
    }

    public static void saveApiConfig(Context context, String provider, String baseUrl, String token, String streamsUrl) {
        prefs(context).edit()
                .putString(KEY_PROVIDER, provider)
                .putString(KEY_API_URL, baseUrl.trim())
                .putString(KEY_API_TOKEN, token.trim())
                .putString(KEY_STREAMS_URL, streamsUrl.trim())
                .apply();
    }

    public static AppSettings loadSettings(Context context) {
        SharedPreferences p = prefs(context);
        AppSettings s = new AppSettings();
        s.language = p.getString(KEY_LANG, "ar");
        String qName = p.getString(KEY_DEFAULT_QUALITY, QualityOption.AUTO.name());
        try {
            s.defaultQuality = QualityOption.valueOf(qName);
        } catch (Exception e) {
            s.defaultQuality = QualityOption.AUTO;
        }
        s.autoPlay = p.getBoolean(KEY_AUTO_PLAY, true);
        s.defaultFullscreen = p.getBoolean(KEY_FULLSCREEN, false);
        s.autoRefreshMatches = p.getBoolean(KEY_AUTO_REFRESH, true);
        return s;
    }

    public static void saveSettings(Context context, AppSettings s) {
        prefs(context).edit()
                .putString(KEY_LANG, s.language)
                .putString(KEY_DEFAULT_QUALITY, s.defaultQuality.name())
                .putBoolean(KEY_AUTO_PLAY, s.autoPlay)
                .putBoolean(KEY_FULLSCREEN, s.defaultFullscreen)
                .putBoolean(KEY_AUTO_REFRESH, s.autoRefreshMatches)
                .apply();
    }
}
