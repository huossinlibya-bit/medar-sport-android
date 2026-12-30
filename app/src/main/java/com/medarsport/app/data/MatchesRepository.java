package com.medarsport.app.data;

import android.content.Context;
import android.content.SharedPreferences;

import com.medarsport.app.config.AppConfig;
import com.medarsport.app.model.MatchModel;
import com.medarsport.app.model.MatchStatus;
import com.medarsport.app.model.MatchesResponse;
import com.medarsport.app.model.StreamSource;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TimeZone;

public class MatchesRepository {

    private static final String PREFS = "medar_matches_cache_v2";
    private static final Map<String, String> ARABIC_MAP = new HashMap<>();

    static {
        // Major Leagues
        ARABIC_MAP.put("English Premier League", "الدوري الإنجليزي الممتاز");
        ARABIC_MAP.put("Premier League", "الدوري الإنجليزي الممتاز");
        ARABIC_MAP.put("Spanish La Liga", "الدوري الإسباني");
        ARABIC_MAP.put("Primera Division", "الدوري الإسباني");
        ARABIC_MAP.put("Italian Serie A", "الدوري الإيطالي");
        ARABIC_MAP.put("Serie A", "الدوري الإيطالي");
        ARABIC_MAP.put("German Bundesliga", "الدوري الألماني");
        ARABIC_MAP.put("Bundesliga", "الدوري الألماني");
        ARABIC_MAP.put("French Ligue 1", "الدوري الفرنسي");
        ARABIC_MAP.put("Ligue 1", "الدوري الفرنسي");
        ARABIC_MAP.put("UEFA Champions League", "دوري أبطال أوروبا");
        ARABIC_MAP.put("UEFA Europa League", "الدوري الأوروبي");
        ARABIC_MAP.put("Saudi Pro League", "دوري روشن السعودي");
        ARABIC_MAP.put("Egyptian Premier League", "الدوري المصري الممتاز");
        ARABIC_MAP.put("Libyan Premier League", "الدوري الليبي الممتاز");
        ARABIC_MAP.put("CAF Champions League", "دوري أبطال أفريقيا");

        // Major Clubs
        ARABIC_MAP.put("Real Madrid", "ريال مدريد");
        ARABIC_MAP.put("Barcelona", "برشلونة");
        ARABIC_MAP.put("FC Barcelona", "برشلونة");
        ARABIC_MAP.put("Atletico Madrid", "أتلتيكو مدريد");
        ARABIC_MAP.put("Manchester City", "مانشستر سيتي");
        ARABIC_MAP.put("Manchester United", "مانشستر يونايتد");
        ARABIC_MAP.put("Liverpool", "ليفربول");
        ARABIC_MAP.put("Arsenal", "أرسنال");
        ARABIC_MAP.put("Chelsea", "تشيلسي");
        ARABIC_MAP.put("Tottenham", "توتنهام");
        ARABIC_MAP.put("Bayern Munich", "بايرن ميونخ");
        ARABIC_MAP.put("Borussia Dortmund", "بوروسيا دورتموند");
        ARABIC_MAP.put("Paris Saint-Germain", "باريس سان جيرمان");
        ARABIC_MAP.put("Paris SG", "باريس سان جيرمان");
        ARABIC_MAP.put("Juventus", "يوفنتوس");
        ARABIC_MAP.put("AC Milan", "إيه سي ميلان");
        ARABIC_MAP.put("Inter Milan", "إنتر ميلان");
        ARABIC_MAP.put("Inter", "إنتر ميلان");
        ARABIC_MAP.put("Napoli", "نابولي");
        ARABIC_MAP.put("AS Roma", "روما");
        ARABIC_MAP.put("Al-Ahly", "الأهلي");
        ARABIC_MAP.put("Al Ahly", "الأهلي");
        ARABIC_MAP.put("Al-Hilal", "الهلال");
        ARABIC_MAP.put("Al-Nassr", "النصر");
        ARABIC_MAP.put("Al-Ittihad", "الاتحاد");
        ARABIC_MAP.put("Al-Ahli Tripoli", "الأهلي طرابلس");
        ARABIC_MAP.put("Al-Ittihad Tripoli", "الاتحاد طرابلس");
    }

    private final Context context;
    private final SharedPreferences prefs;
    private final StreamsConfigRepository streamsRepo;

    public MatchesRepository(Context context) {
        this.context = context.getApplicationContext();
        this.prefs = this.context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        this.streamsRepo = new StreamsConfigRepository(this.context);
    }

    public static String getDateStringForOffset(int dayOffset) {
        TimeZone tz = TimeZone.getTimeZone(AppConfig.TIMEZONE_ID);
        Calendar cal = Calendar.getInstance(tz);
        cal.add(Calendar.DAY_OF_YEAR, dayOffset);
        SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
        sdf.setTimeZone(tz);
        return sdf.format(cal.getTime());
    }

    public MatchesResponse fetchMatches(int dayOffset, boolean useArabicNames) {
        String dateStr = getDateStringForOffset(dayOffset);
        String provider = AppConfig.getApiProvider(context);
        String baseUrl = AppConfig.getMatchesApiBaseUrl(context);
        String token = AppConfig.getMatchesApiToken(context);

        Map<String, List<StreamSource>> streamMap = streamsRepo.fetchAndParseMatchStreams();

        MatchesResponse response = new MatchesResponse();
        HttpURLConnection conn = null;
        try {
            String fullUrl;
            if (AppConfig.PROVIDER_FOOTBALL_DATA.equals(provider)) {
                fullUrl = baseUrl + (baseUrl.contains("?") ? "&" : "?")
                        + "dateFrom=" + dateStr + "&dateTo=" + dateStr;
            } else if (AppConfig.PROVIDER_THESPORTSDB.equals(provider)) {
                fullUrl = baseUrl + (baseUrl.contains("?") ? "&" : "?")
                        + "d=" + dateStr + "&s=Soccer";
            } else {
                String compactDate = dateStr.replace("-", "");
                fullUrl = baseUrl + (baseUrl.contains("?") ? "&" : "?")
                        + "dates=" + compactDate;
            }

            conn = (HttpURLConnection) new URL(fullUrl).openConnection();
            conn.setConnectTimeout(8000);
            conn.setReadTimeout(8000);
            conn.setRequestMethod("GET");
            conn.setRequestProperty("User-Agent", "MedarSport/2.0");
            if (!token.isEmpty()) {
                conn.setRequestProperty("X-Auth-Token", token);
            }

            int code = conn.getResponseCode();
            if (code == 401 || code == 403) {
                return fallbackToCache(dateStr, provider, useArabicNames, streamMap,
                        "مفتاح API غير صالح أو منتهي الصلاحية (HTTP " + code + ").");
            }
            if (code == 429) {
                return fallbackToCache(dateStr, provider, useArabicNames, streamMap,
                        "تم تجاوز الحد المسموح من طلبات API. يرجى المحاولة بعد قليل.");
            }
            if (code != 200) {
                return fallbackToCache(dateStr, provider, useArabicNames, streamMap,
                        "خطأ في خادم المباريات (HTTP " + code + ").");
            }

            StringBuilder sb = new StringBuilder();
            try (BufferedReader br = new BufferedReader(new InputStreamReader(conn.getInputStream()))) {
                String line;
                while ((line = br.readLine()) != null) {
                    sb.append(line).append('\n');
                }
            }
            String rawJson = sb.toString();

            List<MatchModel> parsed = parseMatchesJson(rawJson, provider, useArabicNames, streamMap);
            long now = System.currentTimeMillis();
            prefs.edit()
                    .putString("cache_" + provider + "_" + dateStr, rawJson)
                    .putLong("time_" + provider + "_" + dateStr, now)
                    .apply();

            response.matches = parsed;
            response.fromCache = false;
            response.lastUpdatedMillis = now;
            return response;
        } catch (Exception e) {
            return fallbackToCache(dateStr, provider, useArabicNames, streamMap,
                    "لا يوجد اتصال بالإنترنت أو تعذر الوصول لخادم المباريات.");
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    private MatchesResponse fallbackToCache(
            String dateStr,
            String provider,
            boolean useArabicNames,
            Map<String, List<StreamSource>> streamMap,
            String errorMsg
    ) {
        MatchesResponse res = new MatchesResponse();
        String cached = prefs.getString("cache_" + provider + "_" + dateStr, "");
        long cachedTime = prefs.getLong("time_" + provider + "_" + dateStr, 0L);
        if (!cached.isEmpty()) {
            res.matches = parseMatchesJson(cached, provider, useArabicNames, streamMap);
            res.fromCache = true;
            res.lastUpdatedMillis = cachedTime;
            res.errorMessage = errorMsg + " يتم عرض آخر بيانات محفوظة (بيانات قديمة).";
        } else {
            res.fromCache = false;
            res.errorMessage = errorMsg;
        }
        return res;
    }

    public static List<MatchModel> parseMatchesJson(
            String rawJson,
            String provider,
            boolean useArabicNames,
            Map<String, List<StreamSource>> streamMap
    ) {
        List<MatchModel> list = new ArrayList<>();
        if (rawJson == null || rawJson.trim().isEmpty()) return list;

        try {
            JSONObject root = new JSONObject(rawJson);
            if (AppConfig.PROVIDER_FOOTBALL_DATA.equals(provider)) {
                JSONArray arr = root.optJSONArray("matches");
                if (arr != null) {
                    for (int i = 0; i < arr.length(); i++) {
                        JSONObject o = arr.getJSONObject(i);
                        MatchModel m = new MatchModel();
                        m.id = String.valueOf(o.optLong("id", i));
                        JSONObject comp = o.optJSONObject("competition");
                        String leagueRaw = comp != null ? comp.optString("name", "بطولة") : "بطولة";
                        m.leagueName = translateIfNeeded(leagueRaw, useArabicNames);
                        m.leagueBadgeUrl = comp != null ? comp.optString("emblem", "") : "";

                        JSONObject home = o.optJSONObject("homeTeam");
                        JSONObject away = o.optJSONObject("awayTeam");
                        m.homeTeam = translateIfNeeded(home != null ? home.optString("name", "Home") : "Home", useArabicNames);
                        m.awayTeam = translateIfNeeded(away != null ? away.optString("name", "Away") : "Away", useArabicNames);
                        m.homeBadgeUrl = home != null ? home.optString("crest", "") : "";
                        m.awayBadgeUrl = away != null ? away.optString("crest", "") : "";

                        JSONObject score = o.optJSONObject("score");
                        JSONObject fullTime = score != null ? score.optJSONObject("fullTime") : null;
                        if (fullTime != null && !fullTime.isNull("home") && !fullTime.isNull("away")) {
                            m.homeScore = fullTime.optInt("home");
                            m.awayScore = fullTime.optInt("away");
                        }

                        m.status = mapFootballDataStatus(o.optString("status", "TIMED"));
                        String utcDate = o.optString("utcDate", "");
                        m.kickoffMillis = parseIsoUtcMillis(utcDate);
                        m.formattedTime24h = formatTripoli24h(m.kickoffMillis, "");

                        if (streamMap != null && streamMap.containsKey(m.id)) {
                            m.linkedStreams = streamMap.get(m.id);
                        }
                        list.add(m);
                    }
                }
            } else if (AppConfig.PROVIDER_THESPORTSDB.equals(provider)) {
                JSONArray events = root.optJSONArray("events");
                if (events != null) {
                    for (int i = 0; i < events.length(); i++) {
                        JSONObject o = events.getJSONObject(i);
                        MatchModel m = new MatchModel();
                        m.id = o.optString("idEvent", String.valueOf(i));
                        m.leagueName = translateIfNeeded(o.optString("strLeague", "Soccer"), useArabicNames);
                        m.leagueBadgeUrl = o.optString("strLeagueBadge", "");

                        m.homeTeam = translateIfNeeded(o.optString("strHomeTeam", "Home"), useArabicNames);
                        m.awayTeam = translateIfNeeded(o.optString("strAwayTeam", "Away"), useArabicNames);
                        m.homeBadgeUrl = o.optString("strHomeTeamBadge", "");
                        m.awayBadgeUrl = o.optString("strAwayTeamBadge", "");

                        if (!o.isNull("intHomeScore") && !o.optString("intHomeScore").isEmpty()) {
                            m.homeScore = parseSafeInt(o.optString("intHomeScore"));
                        }
                        if (!o.isNull("intAwayScore") && !o.optString("intAwayScore").isEmpty()) {
                            m.awayScore = parseSafeInt(o.optString("intAwayScore"));
                        }

                        m.status = mapSportsDbStatus(o.optString("strStatus", ""), m.homeScore, m.awayScore);
                        String ts = o.optString("strTimestamp", "");
                        String fallbackTime = o.optString("strTime", "");
                        m.kickoffMillis = parseIsoUtcMillis(ts);
                        m.formattedTime24h = formatTripoli24h(m.kickoffMillis, fallbackTime);

                        if (streamMap != null && streamMap.containsKey(m.id)) {
                            m.linkedStreams = streamMap.get(m.id);
                        }
                        list.add(m);
                    }
                }
            } else {
                JSONArray events = root.optJSONArray("events");
                if (events != null) {
                    for (int i = 0; i < events.length(); i++) {
                        JSONObject o = events.getJSONObject(i);
                        MatchModel m = new MatchModel();
                        m.id = o.optString("id", String.valueOf(i));

                        JSONObject season = o.optJSONObject("season");
                        String slug = season != null ? season.optString("slug", "") : "";
                        m.leagueName = mapEspnLeagueSlug(slug, useArabicNames);
                        m.leagueBadgeUrl = "";

                        JSONArray comps = o.optJSONArray("competitions");
                        if (comps != null && comps.length() > 0) {
                            JSONObject comp = comps.getJSONObject(0);
                            JSONArray competitors = comp.optJSONArray("competitors");
                            if (competitors != null) {
                                for (int j = 0; j < competitors.length(); j++) {
                                    JSONObject c = competitors.getJSONObject(j);
                                    String ha = c.optString("homeAway", "");
                                    JSONObject team = c.optJSONObject("team");
                                    String tName = team != null ? team.optString("displayName", "Team") : "Team";
                                    String tLogo = team != null ? team.optString("logo", "") : "";
                                    Integer sc = parseSafeInt(c.optString("score", ""));
                                    if ("home".equals(ha)) {
                                        m.homeTeam = translateIfNeeded(tName, useArabicNames);
                                        m.homeBadgeUrl = tLogo;
                                        m.homeScore = sc;
                                    } else {
                                        m.awayTeam = translateIfNeeded(tName, useArabicNames);
                                        m.awayBadgeUrl = tLogo;
                                        m.awayScore = sc;
                                    }
                                }
                            }
                        }
                        if (m.homeTeam == null) m.homeTeam = "Home";
                        if (m.awayTeam == null) m.awayTeam = "Away";

                        JSONObject statusObj = o.optJSONObject("status");
                        JSONObject typeObj = statusObj != null ? statusObj.optJSONObject("type") : null;
                        String state = typeObj != null ? typeObj.optString("state", "pre") : "pre";
                        String typeName = typeObj != null ? typeObj.optString("name", "") : "";
                        m.status = mapEspnStatus(state, typeName);

                        m.kickoffMillis = parseIsoUtcMillis(o.optString("date", ""));
                        m.formattedTime24h = formatTripoli24h(m.kickoffMillis, "");

                        if (streamMap != null && streamMap.containsKey(m.id)) {
                            m.linkedStreams = streamMap.get(m.id);
                        }
                        list.add(m);
                    }
                }
            }
        } catch (Exception ignored) {
        }

        // Sort: LIVE/HALFTIME first, then UPCOMING, then FINISHED; within each, by kickoff time
        Collections.sort(list, (a, b) -> {
            int pa = statusPriority(a.status);
            int pb = statusPriority(b.status);
            if (pa != pb) return Integer.compare(pa, pb);
            return Long.compare(a.kickoffMillis, b.kickoffMillis);
        });
        return list;
    }

    private static int statusPriority(MatchStatus s) {
        if (s == MatchStatus.LIVE || s == MatchStatus.HALFTIME) return 0;
        if (s == MatchStatus.UPCOMING) return 1;
        return 2;
    }

    private static MatchStatus mapSportsDbStatus(String raw, Integer homeScore, Integer awayScore) {
        String s = raw == null ? "" : raw.trim().toUpperCase(Locale.US);
        if (s.equals("HT") || s.contains("HALF")) return MatchStatus.HALFTIME;
        if (s.equals("FT") || s.equals("AET") || s.equals("PEN") || s.contains("FINISHED")) {
            return MatchStatus.FINISHED;
        }
        if (s.equals("1H") || s.equals("2H") || s.equals("ET") || s.equals("LIVE")
                || s.equals("IN PLAY") || s.endsWith("'")) {
            return MatchStatus.LIVE;
        }
        if (s.equals("NS") || s.contains("NOT STARTED") || s.isEmpty()) {
            return MatchStatus.UPCOMING;
        }
        if (homeScore != null && awayScore != null) {
            return MatchStatus.FINISHED;
        }
        return MatchStatus.UPCOMING;
    }

    private static MatchStatus mapEspnStatus(String state, String typeName) {
        String st = state == null ? "" : state.toLowerCase(Locale.US);
        String tn = typeName == null ? "" : typeName.toUpperCase(Locale.US);
        if (tn.contains("HALFTIME")) return MatchStatus.HALFTIME;
        if ("in".equals(st)) return MatchStatus.LIVE;
        if ("post".equals(st)) return MatchStatus.FINISHED;
        return MatchStatus.UPCOMING;
    }

    private static String mapEspnLeagueSlug(String slug, boolean useArabic) {
        if (slug == null || slug.isEmpty()) return useArabic ? "كرة القدم" : "Soccer";
        String lower = slug.toLowerCase(Locale.US);
        if (useArabic) {
            if (lower.contains("english-premier")) return "الدوري الإنجليزي الممتاز";
            if (lower.contains("english-league-championship") || lower.contains("efl-championship")) return "دوري البطولة الإنجليزية";
            if (lower.contains("spanish-la-liga")) return "الدوري الإسباني";
            if (lower.contains("italian-serie-a")) return "الدوري الإيطالي";
            if (lower.contains("german-bundesliga")) return "الدوري الألماني";
            if (lower.contains("french-ligue-1")) return "الدوري الفرنسي";
            if (lower.contains("uefa-champions")) return "دوري أبطال أوروبا";
            if (lower.contains("uefa-europa")) return "الدوري الأوروبي";
            if (lower.contains("saudi")) return "دوري روشن السعودي";
            if (lower.contains("egypt")) return "الدوري المصري الممتاز";
            if (lower.contains("scottish")) return "الدوري الاسكتلندي";
            if (lower.contains("portuguese")) return "الدوري البرتغالي";
            if (lower.contains("turkish")) return "الدوري التركي";
        }
        String cleaned = slug.replaceAll("^\\d{4}(-\\d{2})?-", "").replace("-", " ").trim();
        return cleaned.isEmpty() ? "Soccer" : cleaned.toUpperCase(Locale.US);
    }

    private static MatchStatus mapFootballDataStatus(String raw) {
        String s = raw == null ? "" : raw.trim().toUpperCase(Locale.US);
        if (s.equals("IN_PLAY") || s.equals("LIVE")) return MatchStatus.LIVE;
        if (s.equals("PAUSED")) return MatchStatus.HALFTIME;
        if (s.equals("FINISHED")) return MatchStatus.FINISHED;
        return MatchStatus.UPCOMING;
    }

    private static String translateIfNeeded(String name, boolean useArabic) {
        if (!useArabic || name == null) return name;
        String mapped = ARABIC_MAP.get(name.trim());
        return mapped != null ? mapped : name;
    }

    private static Integer parseSafeInt(String v) {
        try {
            return Integer.parseInt(v.trim());
        } catch (Exception e) {
            return null;
        }
    }

    private static long parseIsoUtcMillis(String iso) {
        if (iso == null || iso.trim().isEmpty()) return 0L;
        String clean = iso.trim().replace("Z", "");
        if (clean.length() == 16) {
            clean = clean + ":00";
        } else if (clean.length() > 19) {
            clean = clean.substring(0, 19);
        }
        try {
            SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US);
            sdf.setTimeZone(TimeZone.getTimeZone("UTC"));
            Date d = sdf.parse(clean);
            return d != null ? d.getTime() : 0L;
        } catch (Exception e) {
            return 0L;
        }
    }

    private static String formatTripoli24h(long millis, String fallbackStr) {
        if (millis > 0) {
            SimpleDateFormat out = new SimpleDateFormat("HH:mm", Locale.US);
            out.setTimeZone(TimeZone.getTimeZone(AppConfig.TIMEZONE_ID));
            return out.format(new Date(millis));
        }
        if (fallbackStr != null && fallbackStr.length() >= 5) {
            return fallbackStr.substring(0, 5);
        }
        return "--:--";
    }

    public void clearCache() {
        prefs.edit().clear().apply();
    }
}
