package com.medarsport.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.SharedPreferences;
import android.content.pm.ActivityInfo;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.OptIn;
import androidx.media3.common.MediaItem;
import androidx.media3.common.PlaybackException;
import androidx.media3.common.Player;
import androidx.media3.common.util.UnstableApi;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.ui.AspectRatioFrameLayout;
import androidx.media3.ui.PlayerView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

public class MainActivity extends Activity {

    private static final String PREFS_NAME = "medar_sport_prefs";
    private static final String KEY_CHANNELS = "channels_json";
    private static final String KEY_MATCHES = "matches_json";
    private static final String DEMO_HLS_URL = "https://test-streams.mux.dev/x36xhzz/x36xhzz.m3u8";

    private static final int BG_DARK = 0xFF0D1522;
    private static final int CARD_BG = 0xFF162235;
    private static final int CARD_BORDER = 0xFF263854;
    private static final int GOLD = 0xFFFFC857;
    private static final int TEXT_MUTED = 0xFF94A3B8;
    private static final int ACCENT_GREEN = 0xFF10B981;
    private static final int ACCENT_RED = 0xFFEF4444;

    private ExoPlayer player;
    private boolean isPlayerScreen = false;
    private boolean showFavoritesOnly = false;
    private int currentTab = 0; // 0: Home, 1: Channels, 2: Matches
    private int resizeModeIndex = 0;

    static class ChannelItem {
        String name;
        String url;
        String category;
        boolean favorite;

        ChannelItem(String name, String url, String category, boolean favorite) {
            this.name = name;
            this.url = url;
            this.category = category;
            this.favorite = favorite;
        }
    }

    static class MatchItem {
        String title;
        String time;
        String channel;

        MatchItem(String title, String time, String channel) {
            this.title = title;
            this.time = time;
            this.channel = channel;
        }
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().getDecorView().setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        seedInitialDemoIfEmpty();
        renderMainScreen();
    }

    private SharedPreferences prefs() {
        return getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
    }

    private void seedInitialDemoIfEmpty() {
        if (!prefs().contains(KEY_CHANNELS)) {
            List<ChannelItem> initial = new ArrayList<>();
            initial.add(new ChannelItem("بث تجريبي عالي الدقة (Mux HLS)", DEMO_HLS_URL, "تجريبي", true));
            saveChannels(initial);
        }
        if (!prefs().contains(KEY_MATCHES)) {
            List<MatchItem> initialMatches = new ArrayList<>();
            initialMatches.add(new MatchItem("أضف مباراتك القادمة هنا", "21:00", "بث مرخص"));
            saveMatches(initialMatches);
        }
    }

    private List<ChannelItem> loadChannels() {
        List<ChannelItem> list = new ArrayList<>();
        try {
            String raw = prefs().getString(KEY_CHANNELS, "[]");
            JSONArray arr = new JSONArray(raw);
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.getJSONObject(i);
                list.add(new ChannelItem(
                        o.optString("name", "قناة"),
                        o.optString("url", ""),
                        o.optString("category", "رياضة"),
                        o.optBoolean("favorite", false)
                ));
            }
        } catch (Exception ignored) {
        }
        return list;
    }

    private void saveChannels(List<ChannelItem> list) {
        JSONArray arr = new JSONArray();
        for (ChannelItem c : list) {
            try {
                JSONObject o = new JSONObject();
                o.put("name", c.name);
                o.put("url", c.url);
                o.put("category", c.category);
                o.put("favorite", c.favorite);
                arr.put(o);
            } catch (Exception ignored) {
            }
        }
        prefs().edit().putString(KEY_CHANNELS, arr.toString()).apply();
    }

    private List<MatchItem> loadMatches() {
        List<MatchItem> list = new ArrayList<>();
        try {
            String raw = prefs().getString(KEY_MATCHES, "[]");
            JSONArray arr = new JSONArray(raw);
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.getJSONObject(i);
                list.add(new MatchItem(
                        o.optString("title", "مباراة"),
                        o.optString("time", ""),
                        o.optString("channel", "")
                ));
            }
        } catch (Exception ignored) {
        }
        return list;
    }

    private void saveMatches(List<MatchItem> list) {
        JSONArray arr = new JSONArray();
        for (MatchItem m : list) {
            try {
                JSONObject o = new JSONObject();
                o.put("title", m.title);
                o.put("time", m.time);
                o.put("channel", m.channel);
                arr.put(o);
            } catch (Exception ignored) {
            }
        }
        prefs().edit().putString(KEY_MATCHES, arr.toString()).apply();
    }

    private void releasePlayer() {
        if (player != null) {
            player.release();
            player = null;
        }
        getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED);
    }

    private void renderMainScreen() {
        isPlayerScreen = false;
        releasePlayer();

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(BG_DARK);
        root.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);

        // Top Header
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.VERTICAL);
        header.setPadding(dp(20), dp(22), dp(20), dp(14));
        header.setBackground(makeGradientCard(0xFF142238, 0xFF0D1522, 0));

        TextView brand = new TextView(this);
        brand.setText("◉ مدار سبورت | MEDAR SPORT");
        brand.setTextColor(GOLD);
        brand.setTextSize(22);
        brand.setTypeface(null, Typeface.BOLD);
        brand.setGravity(Gravity.CENTER);
        header.addView(brand);

        TextView sub = new TextView(this);
        sub.setText("مشغل البث الرياضي المرخص وجدول المباريات");
        sub.setTextColor(TEXT_MUTED);
        sub.setTextSize(13);
        sub.setGravity(Gravity.CENTER);
        sub.setPadding(0, dp(4), 0, 0);
        header.addView(sub);
        root.addView(header);

        // Scrollable Body
        ScrollView scroll = new ScrollView(this);
        LinearLayout.LayoutParams scrollLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        scroll.setLayoutParams(scrollLp);

        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(dp(16), dp(12), dp(16), dp(20));
        scroll.addView(body);
        root.addView(scroll);

        if (currentTab == 0) {
            buildHomeTab(body);
        } else if (currentTab == 1) {
            buildChannelsTab(body);
        } else {
            buildMatchesTab(body);
        }

        // Bottom Navigation Bar
        LinearLayout navBar = new LinearLayout(this);
        navBar.setOrientation(LinearLayout.HORIZONTAL);
        navBar.setBackgroundColor(0xFF111C2E);
        navBar.setPadding(dp(8), dp(8), dp(8), dp(10));

        navBar.addView(makeNavItem("الرئيسية", 0));
        navBar.addView(makeNavItem("القنوات", 1));
        navBar.addView(makeNavItem("المباريات", 2));
        root.addView(navBar);

        setContentView(root);
    }

    private View makeNavItem(String label, int tabIndex) {
        boolean active = currentTab == tabIndex;
        Button b = new Button(this);
        b.setText(label);
        b.setTextSize(14);
        b.setTypeface(null, active ? Typeface.BOLD : Typeface.NORMAL);
        b.setTextColor(active ? BG_DARK : Color.WHITE);
        b.setBackground(makeRoundedBg(active ? GOLD : 0xFF1A2840, 14));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                0, dp(44), 1f);
        lp.setMargins(dp(4), 0, dp(4), 0);
        b.setLayoutParams(lp);
        b.setOnClickListener(v -> {
            currentTab = tabIndex;
            renderMainScreen();
        });
        return b;
    }

    private void buildHomeTab(LinearLayout body) {
        List<ChannelItem> channels = loadChannels();
        List<MatchItem> matches = loadMatches();
        int favCount = 0;
        for (ChannelItem c : channels) {
            if (c.favorite) favCount++;
        }

        // Stats Card
        LinearLayout statsCard = makeCard();
        TextView statsTitle = sectionTitle("نظرة سريعة");
        statsCard.addView(statsTitle);

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(0, dp(10), 0, 0);
        row.addView(makeStatPill("القنوات المحفوظة", String.valueOf(channels.size())));
        row.addView(makeStatPill("المفضلة", String.valueOf(favCount)));
        row.addView(makeStatPill("المباريات", String.valueOf(matches.size())));
        statsCard.addView(row);
        body.addView(statsCard);

        // Quick Actions Card
        LinearLayout actionsCard = makeCard();
        actionsCard.addView(sectionTitle("التشغيل السريع"));

        Button playUrlBtn = makePrimaryButton("▶ تشغيل رابط بث مباشر (HTTPS)");
        playUrlBtn.setOnClickListener(v -> showPlayUrlDialog());
        actionsCard.addView(playUrlBtn);

        Button addChannelBtn = makeSecondaryButton("＋ إضافة قناة جديدة لقائمتي");
        addChannelBtn.setOnClickListener(v -> showAddChannelDialog());
        actionsCard.addView(addChannelBtn);

        Button demoBtn = makeSecondaryButton("🎬 تجربة المشغل ببث تجريبي (HLS Demo)");
        demoBtn.setOnClickListener(v -> playStream("بث تجريبي (Mux HLS)", DEMO_HLS_URL));
        actionsCard.addView(demoBtn);

        body.addView(actionsCard);

        // Info Card
        LinearLayout infoCard = makeCard();
        infoCard.addView(sectionTitle("حول مدار سبورت"));
        TextView note = new TextView(this);
        note.setText("• يدعم روابط البث المرخصة بصيغ HLS (.m3u8) و MP4 عبر HTTPS.\n"
                + "• يمكنك حفظ قنواتك ومبارياتك محلياً على جهازك والوصول إليها بضغطة واحدة.");
        note.setTextColor(TEXT_MUTED);
        note.setTextSize(13);
        note.setPadding(0, dp(8), 0, 0);
        infoCard.addView(note);
        body.addView(infoCard);
    }

    private void buildChannelsTab(LinearLayout body) {
        LinearLayout topCard = makeCard();
        topCard.addView(sectionTitle("القنوات ومصادر البث المرخصة"));

        LinearLayout btnRow = new LinearLayout(this);
        btnRow.setOrientation(LinearLayout.HORIZONTAL);
        btnRow.setPadding(0, dp(10), 0, 0);

        Button addBtn = makePrimaryButton("＋ إضافة قناة");
        LinearLayout.LayoutParams lp1 = new LinearLayout.LayoutParams(0, dp(46), 1f);
        lp1.setMargins(0, 0, dp(6), 0);
        addBtn.setLayoutParams(lp1);
        addBtn.setOnClickListener(v -> showAddChannelDialog());
        btnRow.addView(addBtn);

        Button favBtn = makeSecondaryButton(showFavoritesOnly ? "عرض الكل" : "★ المفضلة فقط");
        LinearLayout.LayoutParams lp2 = new LinearLayout.LayoutParams(0, dp(46), 1f);
        favBtn.setLayoutParams(lp2);
        favBtn.setOnClickListener(v -> {
            showFavoritesOnly = !showFavoritesOnly;
            renderMainScreen();
        });
        btnRow.addView(favBtn);

        topCard.addView(btnRow);
        body.addView(topCard);

        List<ChannelItem> channels = loadChannels();
        boolean anyShown = false;
        for (int i = 0; i < channels.size(); i++) {
            ChannelItem ch = channels.get(i);
            if (showFavoritesOnly && !ch.favorite) continue;
            anyShown = true;

            final int index = i;
            LinearLayout itemCard = makeCard();

            TextView nameView = new TextView(this);
            nameView.setText((ch.favorite ? "★ " : "") + ch.name);
            nameView.setTextColor(Color.WHITE);
            nameView.setTextSize(16);
            nameView.setTypeface(null, Typeface.BOLD);
            itemCard.addView(nameView);

            TextView metaView = new TextView(this);
            metaView.setText(ch.category + " • " + ch.url);
            metaView.setTextColor(TEXT_MUTED);
            metaView.setTextSize(12);
            metaView.setSingleLine(true);
            metaView.setEllipsize(TextUtils.TruncateAt.END);
            metaView.setPadding(0, dp(4), 0, dp(10));
            itemCard.addView(metaView);

            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);

            Button playBtn = makeSmallButton("▶ تشغيل", ACCENT_GREEN, Color.WHITE);
            playBtn.setOnClickListener(v -> playStream(ch.name, ch.url));
            row.addView(playBtn);

            Button starBtn = makeSmallButton(ch.favorite ? "إلغاء ★" : "مفضلة ★", 0xFF263854, GOLD);
            starBtn.setOnClickListener(v -> {
                List<ChannelItem> updated = loadChannels();
                if (index < updated.size()) {
                    updated.get(index).favorite = !updated.get(index).favorite;
                    saveChannels(updated);
                    renderMainScreen();
                }
            });
            row.addView(starBtn);

            Button delBtn = makeSmallButton("حذف", 0xFF3A1D24, ACCENT_RED);
            delBtn.setOnClickListener(v -> {
                List<ChannelItem> updated = loadChannels();
                if (index < updated.size()) {
                    updated.remove(index);
                    saveChannels(updated);
                    renderMainScreen();
                }
            });
            row.addView(delBtn);

            itemCard.addView(row);
            body.addView(itemCard);
        }

        if (!anyShown) {
            LinearLayout empty = makeCard();
            TextView t = new TextView(this);
            t.setText("لا توجد قنوات مطابقة حالياً. اضغط \"إضافة قناة\" لإضافة رابط بث مرخص.");
            t.setTextColor(TEXT_MUTED);
            t.setGravity(Gravity.CENTER);
            empty.addView(t);
            body.addView(empty);
        }
    }

    private void buildMatchesTab(LinearLayout body) {
        LinearLayout topCard = makeCard();
        topCard.addView(sectionTitle("جدول المباريات والتذكيرات"));
        Button addMatchBtn = makePrimaryButton("＋ إضافة مباراة جديدة");
        addMatchBtn.setOnClickListener(v -> showAddMatchDialog());
        topCard.addView(addMatchBtn);
        body.addView(topCard);

        List<MatchItem> matches = loadMatches();
        for (int i = 0; i < matches.size(); i++) {
            MatchItem m = matches.get(i);
            final int index = i;
            LinearLayout card = makeCard();

            TextView title = new TextView(this);
            title.setText("⚽ " + m.title);
            title.setTextColor(Color.WHITE);
            title.setTextSize(16);
            title.setTypeface(null, Typeface.BOLD);
            card.addView(title);

            TextView info = new TextView(this);
            info.setText("الوقت: " + m.time + "  •  القناة: " + m.channel);
            info.setTextColor(GOLD);
            info.setTextSize(13);
            info.setPadding(0, dp(4), 0, dp(8));
            card.addView(info);

            Button del = makeSmallButton("حذف التذكير", 0xFF3A1D24, ACCENT_RED);
            del.setOnClickListener(v -> {
                List<MatchItem> updated = loadMatches();
                if (index < updated.size()) {
                    updated.remove(index);
                    saveMatches(updated);
                    renderMainScreen();
                }
            });
            card.addView(del);
            body.addView(card);
        }
    }

    private void showPlayUrlDialog() {
        EditText input = new EditText(this);
        input.setSingleLine(true);
        input.setHint("https://example.com/stream.m3u8");

        new AlertDialog.Builder(this)
                .setTitle("تشغيل رابط بث مرخص (HTTPS)")
                .setView(input)
                .setPositiveButton("تشغيل", (d, w) -> {
                    String u = input.getText().toString().trim();
                    if (u.startsWith("https://")) {
                        playStream("بث مباشر", u);
                    } else {
                        Toast.makeText(this, "يرجى إدخال رابط HTTPS صحيح", Toast.LENGTH_LONG).show();
                    }
                })
                .setNegativeButton("إلغاء", null)
                .show();
    }

    private void showAddChannelDialog() {
        LinearLayout form = new LinearLayout(this);
        form.setOrientation(LinearLayout.VERTICAL);
        form.setPadding(dp(18), dp(10), dp(18), dp(4));

        EditText nameEt = new EditText(this);
        nameEt.setHint("اسم القناة (مثال: قناة الدوري)");
        form.addView(nameEt);

        EditText urlEt = new EditText(this);
        urlEt.setHint("رابط البث (https://...m3u8)");
        urlEt.setSingleLine(true);
        form.addView(urlEt);

        EditText catEt = new EditText(this);
        catEt.setHint("التصنيف (مثال: كرة قدم)");
        form.addView(catEt);

        new AlertDialog.Builder(this)
                .setTitle("إضافة قناة جديدة")
                .setView(form)
                .setPositiveButton("حفظ", (d, w) -> {
                    String name = nameEt.getText().toString().trim();
                    String url = urlEt.getText().toString().trim();
                    String cat = catEt.getText().toString().trim();
                    if (name.isEmpty()) name = "قناة رياضية";
                    if (cat.isEmpty()) cat = "رياضة";
                    if (!url.startsWith("https://")) {
                        Toast.makeText(this, "يجب أن يبدأ الرابط بـ https://", Toast.LENGTH_LONG).show();
                        return;
                    }
                    List<ChannelItem> list = loadChannels();
                    list.add(0, new ChannelItem(name, url, cat, false));
                    saveChannels(list);
                    currentTab = 1;
                    renderMainScreen();
                })
                .setNegativeButton("إلغاء", null)
                .show();
    }

    private void showAddMatchDialog() {
        LinearLayout form = new LinearLayout(this);
        form.setOrientation(LinearLayout.VERTICAL);
        form.setPadding(dp(18), dp(10), dp(18), dp(4));

        EditText titleEt = new EditText(this);
        titleEt.setHint("المباراة (مثال: الأهلي × الاتحاد)");
        form.addView(titleEt);

        EditText timeEt = new EditText(this);
        timeEt.setHint("الوقت (مثال: 20:30)");
        form.addView(timeEt);

        EditText chEt = new EditText(this);
        chEt.setHint("القناة الناقلة");
        form.addView(chEt);

        new AlertDialog.Builder(this)
                .setTitle("إضافة مباراة للجدول")
                .setView(form)
                .setPositiveButton("إضافة", (d, w) -> {
                    String t = titleEt.getText().toString().trim();
                    String time = timeEt.getText().toString().trim();
                    String ch = chEt.getText().toString().trim();
                    if (t.isEmpty()) {
                        Toast.makeText(this, "أدخل اسم المباراة", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    List<MatchItem> list = loadMatches();
                    list.add(0, new MatchItem(t, time.isEmpty() ? "--:--" : time, ch.isEmpty() ? "غير محدد" : ch));
                    saveMatches(list);
                    currentTab = 2;
                    renderMainScreen();
                })
                .setNegativeButton("إلغاء", null)
                .show();
    }

    @OptIn(markerClass = UnstableApi.class)
    private void playStream(String title, String url) {
        releasePlayer();
        isPlayerScreen = true;
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);

        FrameLayout container = new FrameLayout(this);
        container.setBackgroundColor(Color.BLACK);

        PlayerView playerView = new PlayerView(this);
        playerView.setLayoutParams(new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        container.addView(playerView);

        ProgressBar loader = new ProgressBar(this);
        FrameLayout.LayoutParams loaderLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER);
        container.addView(loader, loaderLp);

        // Top Overlay Bar
        LinearLayout topBar = new LinearLayout(this);
        topBar.setOrientation(LinearLayout.HORIZONTAL);
        topBar.setGravity(Gravity.CENTER_VERTICAL);
        topBar.setBackgroundColor(0xAA0D1522);
        topBar.setPadding(dp(12), dp(10), dp(12), dp(10));
        topBar.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);

        Button backBtn = makeSmallButton("رجوع", 0xFF263854, Color.WHITE);
        backBtn.setOnClickListener(v -> renderMainScreen());
        topBar.addView(backBtn);

        TextView titleTv = new TextView(this);
        titleTv.setText(title);
        titleTv.setTextColor(GOLD);
        titleTv.setTextSize(15);
        titleTv.setTypeface(null, Typeface.BOLD);
        titleTv.setSingleLine(true);
        titleTv.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams tLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        tLp.setMargins(dp(8), 0, dp(8), 0);
        titleTv.setLayoutParams(tLp);
        topBar.addView(titleTv);

        Button aspectBtn = makeSmallButton("الأبعاد", 0xFF263854, Color.WHITE);
        aspectBtn.setOnClickListener(v -> {
            resizeModeIndex = (resizeModeIndex + 1) % 3;
            int mode = resizeModeIndex == 0 ? AspectRatioFrameLayout.RESIZE_MODE_FIT
                    : (resizeModeIndex == 1 ? AspectRatioFrameLayout.RESIZE_MODE_FILL
                    : AspectRatioFrameLayout.RESIZE_MODE_ZOOM);
            playerView.setResizeMode(mode);
            String msg = resizeModeIndex == 0 ? "احتواء" : (resizeModeIndex == 1 ? "ملء الشاشة" : "تكبير");
            Toast.makeText(this, "وضع العرض: " + msg, Toast.LENGTH_SHORT).show();
        });
        topBar.addView(aspectBtn);

        Button rotateBtn = makeSmallButton("تدوير", 0xFF263854, GOLD);
        rotateBtn.setOnClickListener(v -> {
            int current = getResources().getConfiguration().orientation;
            if (current == android.content.res.Configuration.ORIENTATION_LANDSCAPE) {
                setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_PORTRAIT);
            } else {
                setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE);
            }
        });
        topBar.addView(rotateBtn);

        container.addView(topBar, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP));

        player = new ExoPlayer.Builder(this).build();
        playerView.setPlayer(player);
        player.addListener(new Player.Listener() {
            @Override
            public void onPlaybackStateChanged(int playbackState) {
                loader.setVisibility(playbackState == Player.STATE_BUFFERING ? View.VISIBLE : View.GONE);
            }

            @Override
            public void onPlayerError(PlaybackException error) {
                loader.setVisibility(View.GONE);
                Toast.makeText(MainActivity.this,
                        "تعذر تشغيل البث: تأكد من صحة الرابط أو الاتصال بالإنترنت",
                        Toast.LENGTH_LONG).show();
            }
        });
        player.setMediaItem(MediaItem.fromUri(url));
        player.prepare();
        player.play();

        setContentView(container);
    }

    @Override
    public void onBackPressed() {
        if (isPlayerScreen) {
            renderMainScreen();
        } else {
            super.onBackPressed();
        }
    }

    @Override
    protected void onDestroy() {
        releasePlayer();
        super.onDestroy();
    }

    private LinearLayout makeCard() {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(16), dp(14), dp(16), dp(14));
        card.setBackground(makeCardBg());
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, 0, 0, dp(12));
        card.setLayoutParams(lp);
        return card;
    }

    private TextView sectionTitle(String text) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextColor(GOLD);
        tv.setTextSize(16);
        tv.setTypeface(null, Typeface.BOLD);
        return tv;
    }

    private View makeStatPill(String label, String value) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER);
        box.setPadding(dp(8), dp(10), dp(8), dp(10));
        box.setBackground(makeRoundedBg(0xFF0D1522, 12));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        lp.setMargins(dp(4), 0, dp(4), 0);
        box.setLayoutParams(lp);

        TextView v = new TextView(this);
        v.setText(value);
        v.setTextColor(GOLD);
        v.setTextSize(20);
        v.setTypeface(null, Typeface.BOLD);
        box.addView(v);

        TextView l = new TextView(this);
        l.setText(label);
        l.setTextColor(TEXT_MUTED);
        l.setTextSize(11);
        box.addView(l);

        return box;
    }

    private Button makePrimaryButton(String text) {
        Button b = new Button(this);
        b.setText(text);
        b.setTextColor(BG_DARK);
        b.setTextSize(14);
        b.setTypeface(null, Typeface.BOLD);
        b.setBackground(makeRoundedBg(GOLD, 12));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(48));
        lp.setMargins(0, dp(10), 0, 0);
        b.setLayoutParams(lp);
        return b;
    }

    private Button makeSecondaryButton(String text) {
        Button b = new Button(this);
        b.setText(text);
        b.setTextColor(Color.WHITE);
        b.setTextSize(14);
        b.setBackground(makeRoundedBg(0xFF22334D, 12));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(46));
        lp.setMargins(0, dp(8), 0, 0);
        b.setLayoutParams(lp);
        return b;
    }

    private Button makeSmallButton(String text, int bg, int fg) {
        Button b = new Button(this);
        b.setText(text);
        b.setTextColor(fg);
        b.setTextSize(12);
        b.setBackground(makeRoundedBg(bg, 10));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, dp(36));
        lp.setMargins(0, 0, dp(6), 0);
        b.setLayoutParams(lp);
        b.setPadding(dp(12), 0, dp(12), 0);
        return b;
    }

    private GradientDrawable makeCardBg() {
        GradientDrawable d = new GradientDrawable();
        d.setColor(CARD_BG);
        d.setCornerRadius(dp(16));
        d.setStroke(dp(1), CARD_BORDER);
        return d;
    }

    private GradientDrawable makeRoundedBg(int color, int radiusDp) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(dp(radiusDp));
        return d;
    }

    private GradientDrawable makeGradientCard(int topColor, int bottomColor, int radiusDp) {
        GradientDrawable d = new GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM, new int[]{topColor, bottomColor});
        d.setCornerRadius(dp(radiusDp));
        return d;
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }
}