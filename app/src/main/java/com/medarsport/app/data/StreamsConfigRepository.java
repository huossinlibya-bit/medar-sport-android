package com.medarsport.app.data;

import android.content.Context;
import android.content.SharedPreferences;

import com.medarsport.app.config.AppConfig;
import com.medarsport.app.model.StreamSource;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class StreamsConfigRepository {

    private static final String PREFS = "medar_streams_cfg_v2";
    private static final String KEY_CACHE = "streams_json_cache";

    private final Context context;
    private final SharedPreferences prefs;

    public StreamsConfigRepository(Context context) {
        this.context = context.getApplicationContext();
        this.prefs = this.context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public Map<String, List<StreamSource>> fetchAndParseMatchStreams() {
        String urlStr = AppConfig.getStreamsJsonUrl(context);
        if (urlStr != null && urlStr.startsWith("https://")) {
            try {
                HttpURLConnection conn = (HttpURLConnection) new URL(urlStr).openConnection();
                conn.setConnectTimeout(6000);
                conn.setReadTimeout(6000);
                conn.setRequestMethod("GET");
                if (conn.getResponseCode() == 200) {
                    StringBuilder sb = new StringBuilder();
                    try (BufferedReader br = new BufferedReader(new InputStreamReader(conn.getInputStream()))) {
                        String line;
                        while ((line = br.readLine()) != null) {
                            sb.append(line).append('\n');
                        }
                    }
                    String raw = sb.toString();
                    Map<String, List<StreamSource>> parsed = parseStreamsJson(raw);
                    prefs.edit().putString(KEY_CACHE, raw).apply();
                    return parsed;
                }
            } catch (Exception ignored) {
            }
        }
        String cached = prefs.getString(KEY_CACHE, "");
        if (!cached.isEmpty()) {
            return parseStreamsJson(cached);
        }
        return new HashMap<>();
    }

    public static Map<String, List<StreamSource>> parseStreamsJson(String rawJson) {
        Map<String, List<StreamSource>> matchStreams = new HashMap<>();
        if (rawJson == null || rawJson.trim().isEmpty()) return matchStreams;
        try {
            JSONObject root = new JSONObject(rawJson);
            Map<String, List<StreamSource>> channelsById = new HashMap<>();
            JSONArray channelsArr = root.optJSONArray("channels");
            if (channelsArr != null) {
                for (int i = 0; i < channelsArr.length(); i++) {
                    JSONObject ch = channelsArr.getJSONObject(i);
                    String id = ch.optString("id", "");
                    String chName = ch.optString("name", "قناة");
                    JSONArray streamsArr = ch.optJSONArray("streams");
                    List<StreamSource> sources = new ArrayList<>();
                    if (streamsArr != null) {
                        for (int j = 0; j < streamsArr.length(); j++) {
                            JSONObject s = streamsArr.getJSONObject(j);
                            String sUrl = s.optString("url", "").trim();
                            if (sUrl.startsWith("https://")) {
                                String sName = s.optString("name", chName);
                                sources.add(new StreamSource(chName + " - " + sName, sUrl));
                            }
                        }
                    }
                    if (!id.isEmpty() && !sources.isEmpty()) {
                        channelsById.put(id, sources);
                    }
                }
            }

            JSONArray matchesArr = root.optJSONArray("matches");
            if (matchesArr != null) {
                for (int i = 0; i < matchesArr.length(); i++) {
                    JSONObject m = matchesArr.getJSONObject(i);
                    String matchId = m.optString("matchId", "");
                    JSONArray chIds = m.optJSONArray("channelIds");
                    List<StreamSource> linked = new ArrayList<>();
                    if (chIds != null) {
                        for (int j = 0; j < chIds.length(); j++) {
                            String cid = chIds.optString(j, "");
                            List<StreamSource> chSources = channelsById.get(cid);
                            if (chSources != null) {
                                linked.addAll(chSources);
                            }
                        }
                    }
                    if (!matchId.isEmpty() && !linked.isEmpty()) {
                        matchStreams.put(matchId, linked);
                    }
                }
            }
        } catch (Exception ignored) {
        }
        return matchStreams;
    }

    public void clearCache() {
        prefs.edit().remove(KEY_CACHE).apply();
    }
}
