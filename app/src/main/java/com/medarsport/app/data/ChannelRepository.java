package com.medarsport.app.data;

import android.content.Context;
import android.content.SharedPreferences;

import com.medarsport.app.config.AppConfig;
import com.medarsport.app.model.ChannelModel;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public class ChannelRepository {

    private static final String PREFS = "medar_channels_v2";
    private static final String KEY_LIST = "channels_json";

    private final SharedPreferences prefs;

    public ChannelRepository(Context context) {
        this.prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        seedDemoIfEmpty();
    }

    private void seedDemoIfEmpty() {
        if (!prefs.contains(KEY_LIST)) {
            ChannelModel demo = new ChannelModel();
            demo.id = "demo_hls_01";
            demo.name = "بث تجريبي عالي الدقة (Mux HLS)";
            demo.logoUrl = "";
            demo.category = "تجريبي";
            demo.primaryUrl = AppConfig.DEMO_HLS_STREAM_URL;
            demo.backupUrl1 = "";
            demo.backupUrl2 = "";
            demo.notes = "رابط بث تجريبي مرخص لاختبار المشغل والجودات";
            demo.rightsConfirmed = true;
            demo.favorite = true;
            List<ChannelModel> list = new ArrayList<>();
            list.add(demo);
            saveAll(list);
        }
    }

    public List<ChannelModel> getAll() {
        List<ChannelModel> result = new ArrayList<>();
        try {
            JSONArray arr = new JSONArray(prefs.getString(KEY_LIST, "[]"));
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.getJSONObject(i);
                ChannelModel c = new ChannelModel();
                c.id = o.optString("id", UUID.randomUUID().toString());
                c.name = o.optString("name", "قناة");
                c.logoUrl = o.optString("logoUrl", "");
                c.category = o.optString("category", "رياضة");
                c.primaryUrl = o.optString("primaryUrl", "");
                c.backupUrl1 = o.optString("backupUrl1", "");
                c.backupUrl2 = o.optString("backupUrl2", "");
                c.notes = o.optString("notes", "");
                c.rightsConfirmed = o.optBoolean("rightsConfirmed", true);
                c.favorite = o.optBoolean("favorite", false);
                result.add(c);
            }
        } catch (Exception ignored) {
        }
        return result;
    }

    public void saveOrUpdate(ChannelModel channel) {
        List<ChannelModel> list = getAll();
        if (channel.id == null || channel.id.trim().isEmpty()) {
            channel.id = UUID.randomUUID().toString();
        }
        int idx = -1;
        for (int i = 0; i < list.size(); i++) {
            if (channel.id.equals(list.get(i).id)) {
                idx = i;
                break;
            }
        }
        if (idx >= 0) {
            list.set(idx, channel);
        } else {
            list.add(0, channel);
        }
        saveAll(list);
    }

    public void delete(String channelId) {
        List<ChannelModel> list = getAll();
        List<ChannelModel> filtered = new ArrayList<>();
        for (ChannelModel c : list) {
            if (!channelId.equals(c.id)) {
                filtered.add(c);
            }
        }
        saveAll(filtered);
    }

    public void toggleFavorite(String channelId) {
        List<ChannelModel> list = getAll();
        for (ChannelModel c : list) {
            if (channelId.equals(c.id)) {
                c.favorite = !c.favorite;
                break;
            }
        }
        saveAll(list);
    }

    public void saveAll(List<ChannelModel> list) {
        JSONArray arr = new JSONArray();
        for (ChannelModel c : list) {
            try {
                JSONObject o = new JSONObject();
                o.put("id", c.id);
                o.put("name", c.name);
                o.put("logoUrl", c.logoUrl);
                o.put("category", c.category);
                o.put("primaryUrl", c.primaryUrl);
                o.put("backupUrl1", c.backupUrl1);
                o.put("backupUrl2", c.backupUrl2);
                o.put("notes", c.notes);
                o.put("rightsConfirmed", c.rightsConfirmed);
                o.put("favorite", c.favorite);
                arr.put(o);
            } catch (Exception ignored) {
            }
        }
        prefs.edit().putString(KEY_LIST, arr.toString()).apply();
    }
}
