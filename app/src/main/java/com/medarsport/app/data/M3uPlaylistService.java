package com.medarsport.app.data;

import android.content.Context;
import android.content.SharedPreferences;

import com.medarsport.app.model.ChannelModel;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class M3uPlaylistService {

    public static final String URL_SPORTS_M3U = "https://iptv-org.github.io/iptv/categories/sports.m3u";
    public static final String URL_ARABIC_M3U = "https://iptv-org.github.io/iptv/languages/ara.m3u";

    private static final String PREFS = "medar_m3u_cache_v2";
    private static final Pattern LOGO_PATTERN = Pattern.compile("tvg-logo=\"([^\"]*)\"");
    private static final Pattern GROUP_PATTERN = Pattern.compile("group-title=\"([^\"]*)\"");

    private final SharedPreferences prefs;

    public M3uPlaylistService(Context context) {
        this.prefs = context.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public List<ChannelModel> fetchPlaylist(String m3uUrl, String defaultCategory) {
        if (m3uUrl != null && m3uUrl.startsWith("https://")) {
            HttpURLConnection conn = null;
            try {
                conn = (HttpURLConnection) new URL(m3uUrl).openConnection();
                conn.setConnectTimeout(9000);
                conn.setReadTimeout(9000);
                conn.setRequestMethod("GET");
                conn.setRequestProperty("User-Agent", "MedarSport/2.0");
                if (conn.getResponseCode() == 200) {
                    StringBuilder sb = new StringBuilder();
                    try (BufferedReader br = new BufferedReader(new InputStreamReader(conn.getInputStream()))) {
                        String line;
                        while ((line = br.readLine()) != null) {
                            sb.append(line).append('\n');
                        }
                    }
                    String raw = sb.toString();
                    List<ChannelModel> parsed = parseM3u(raw, defaultCategory);
                    if (!parsed.isEmpty()) {
                        prefs.edit().putString("cache_" + m3uUrl.hashCode(), raw).apply();
                    }
                    return parsed;
                }
            } catch (Exception ignored) {
            } finally {
                if (conn != null) conn.disconnect();
            }
        }

        String cached = m3uUrl != null ? prefs.getString("cache_" + m3uUrl.hashCode(), "") : "";
        if (!cached.isEmpty()) {
            return parseM3u(cached, defaultCategory);
        }
        return new ArrayList<>();
    }

    public static List<ChannelModel> parseM3u(String text, String defaultCategory) {
        List<ChannelModel> result = new ArrayList<>();
        if (text == null || text.trim().isEmpty()) return result;

        String[] lines = text.split("\n");
        String currentName = "";
        String currentLogo = "";
        String currentGroup = defaultCategory;
        int idx = 0;

        for (String rawLine : lines) {
            String line = rawLine.trim();
            if (line.startsWith("#EXTINF")) {
                int commaIdx = line.lastIndexOf(',');
                currentName = (commaIdx >= 0 && commaIdx + 1 < line.length())
                        ? line.substring(commaIdx + 1).trim()
                        : "قناة";

                Matcher logoMatcher = LOGO_PATTERN.matcher(line);
                currentLogo = logoMatcher.find() ? logoMatcher.group(1).trim() : "";

                Matcher groupMatcher = GROUP_PATTERN.matcher(line);
                String grp = groupMatcher.find() ? groupMatcher.group(1).trim() : "";
                currentGroup = grp.isEmpty() ? defaultCategory : grp;
            } else if (line.startsWith("https://")) {
                ChannelModel c = new ChannelModel();
                c.id = "m3u_" + idx++;
                c.name = currentName.isEmpty() ? "قناة" : currentName;
                c.logoUrl = currentLogo.startsWith("https://") ? currentLogo : "";
                c.category = currentGroup;
                c.primaryUrl = line;
                c.rightsConfirmed = true;
                result.add(c);

                currentName = "";
                currentLogo = "";
                currentGroup = defaultCategory;
            }
        }
        return result;
    }

    public void clearCache() {
        prefs.edit().clear().apply();
    }
}
