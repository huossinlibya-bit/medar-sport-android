package com.medarsport.app;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import com.medarsport.app.config.AppConfig;
import com.medarsport.app.data.ChannelRepository;
import com.medarsport.app.data.ImageCacheManager;
import com.medarsport.app.data.LinkCheckerService;
import com.medarsport.app.data.M3uPlaylistService;
import com.medarsport.app.data.MatchReminderReceiver;
import com.medarsport.app.data.MatchesRepository;
import com.medarsport.app.data.StreamsConfigRepository;
import com.medarsport.app.model.AppSettings;
import com.medarsport.app.model.ChannelModel;
import com.medarsport.app.model.LinkCheckResult;
import com.medarsport.app.model.MatchModel;
import com.medarsport.app.model.MatchStatus;
import com.medarsport.app.model.MatchesResponse;
import com.medarsport.app.model.QualityOption;
import com.medarsport.app.model.StreamSource;
import com.medarsport.app.player.PlayerActivity;

import java.text.SimpleDateFormat;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends Activity {

    private static final int BG_PRIMARY = 0xFF101927;
    private static final int CARD_NAVY = 0xFF152F45;
    private static final int CARD_INNER = 0xFF0E2030;
    private static final int BORDER_NAVY = 0xFF234766;
    private static final int GOLD = 0xFFFFC857;
    private static final int WHITE = 0xFFFFFFFF;
    private static final int MUTED = 0xFF94A3B8;
    private static final int LIVE_RED = 0xFFEF4444;
    private static final int GREEN = 0xFF10B981;

    private final ExecutorService executor = Executors.newFixedThreadPool(3);
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    private ChannelRepository channelRepo;
    private MatchesRepository matchesRepo;
    private M3uPlaylistService m3uService;
    private AppSettings settings;

    private int currentTab = 0; // 0: Home, 1: Channels, 2: Matches, 3: LinkTest, 4: Settings
    private int selectedDayOffset = 0; // -1: Yesterday, 0: Today, 1: Tomorrow
    private boolean showFavoritesOnly = false;
    private boolean showLiveMatchesOnly = false;
    private int channelSourceMode = 0; // 0: My Channels, 1: Sports M3U, 2: Arabic M3U
    private String channelSearchQuery = "";
    private int m3uDisplayLimit = 60;
    private List<ChannelModel> m3uChannels = new java.util.ArrayList<>();
    private boolean isM3uLoading = false;
    private LinearLayout m3uListContainer;
    private TextView m3uStatusTv;

    private MatchesResponse todayMatchesState = new MatchesResponse();
    private MatchesResponse viewedMatchesState = new MatchesResponse();
    private boolean isMatchesLoading = false;

    // Dynamic in-place containers to avoid full page reloads
    private LinearLayout bodyContainer;
    private LinearLayout navBarContainer;
    private LinearLayout matchesListContainer;
    private TextView matchesBannerTv;
    private ProgressBar matchesProgress;

    private final Runnable autoRefreshRunnable = new Runnable() {
        @Override
        public void run() {
            if (currentTab == 2 && settings.autoRefreshMatches) {
                loadMatches(selectedDayOffset, false);
                mainHandler.postDelayed(this, AppConfig.AUTO_REFRESH_INTERVAL_MS);
            }
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        channelRepo = new ChannelRepository(this);
        matchesRepo = new MatchesRepository(this);
        m3uService = new M3uPlaylistService(this);
        settings = AppConfig.loadSettings(this);

        buildRootLayout();
        switchTab(0);
        // Fetch today's matches in background for Home stats + Matches tab
        loadMatches(0, true);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (currentTab == 2 && settings.autoRefreshMatches) {
            mainHandler.removeCallbacks(autoRefreshRunnable);
            mainHandler.postDelayed(autoRefreshRunnable, AppConfig.AUTO_REFRESH_INTERVAL_MS);
        }
        if (currentTab == 0) {
            refreshCurrentTabContent();
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        mainHandler.removeCallbacks(autoRefreshRunnable);
    }

    @Override
    protected void onDestroy() {
        mainHandler.removeCallbacksAndMessages(null);
        executor.shutdownNow();
        super.onDestroy();
    }

    private boolean isAr() {
        return !"en".equals(settings.language);
    }

    private String t(String ar, String en) {
        return isAr() ? ar : en;
    }

    private void buildRootLayout() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(BG_PRIMARY);
        root.setLayoutDirection(isAr() ? View.LAYOUT_DIRECTION_RTL : View.LAYOUT_DIRECTION_LTR);

        // Header
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.VERTICAL);
        header.setPadding(dp(16), dp(18), dp(16), dp(12));
        header.setBackgroundColor(0xFF0C1420);

        TextView titleTv = new TextView(this);
        titleTv.setText("◉ " + AppConfig.APP_TITLE);
        titleTv.setTextColor(GOLD);
        titleTv.setTextSize(19);
        titleTv.setTypeface(null, Typeface.BOLD);
        titleTv.setGravity(Gravity.CENTER);
        header.addView(titleTv);

        TextView sloganTv = new TextView(this);
        sloganTv.setText(t(AppConfig.APP_SLOGAN_AR, AppConfig.APP_SLOGAN_EN) + " • v" + AppConfig.APP_VERSION);
        sloganTv.setTextColor(MUTED);
        sloganTv.setTextSize(12);
        sloganTv.setGravity(Gravity.CENTER);
        sloganTv.setPadding(0, dp(2), 0, 0);
        header.addView(sloganTv);
        root.addView(header);

        ScrollView scroll = new ScrollView(this);
        scroll.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        bodyContainer = new LinearLayout(this);
        bodyContainer.setOrientation(LinearLayout.VERTICAL);
        bodyContainer.setPadding(dp(14), dp(12), dp(14), dp(18));
        scroll.addView(bodyContainer);
        root.addView(scroll);

        navBarContainer = new LinearLayout(this);
        navBarContainer.setOrientation(LinearLayout.HORIZONTAL);
        navBarContainer.setBackgroundColor(0xFF0C1420);
        navBarContainer.setPadding(dp(6), dp(8), dp(6), dp(10));
        root.addView(navBarContainer);

        setContentView(root);
    }

    private void renderBottomNav() {
        navBarContainer.removeAllViews();
        String[] labels = isAr()
                ? new String[]{"الرئيسية", "القنوات", "المباريات", "فحص", "الإعدادات"}
                : new String[]{"Home", "Channels", "Matches", "Check", "Settings"};
        for (int i = 0; i < labels.length; i++) {
            final int idx = i;
            boolean active = currentTab == idx;
            Button b = new Button(this);
            b.setText(labels[i]);
            b.setTextSize(11);
            b.setSingleLine(true);
            b.setTypeface(null, active ? Typeface.BOLD : Typeface.NORMAL);
            b.setTextColor(active ? BG_PRIMARY : WHITE);
            b.setBackground(makeRoundedBg(active ? GOLD : CARD_NAVY, 12));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(42), 1f);
            lp.setMargins(dp(3), 0, dp(3), 0);
            b.setLayoutParams(lp);
            b.setPadding(dp(2), 0, dp(2), 0);
            b.setOnClickListener(v -> switchTab(idx));
            navBarContainer.addView(b);
        }
    }

    private void switchTab(int tab) {
        currentTab = tab;
        mainHandler.removeCallbacks(autoRefreshRunnable);
        if (tab == 2) {
            if (viewedMatchesState.matches.isEmpty() && !isMatchesLoading) {
                loadMatches(selectedDayOffset, false);
            }
            if (settings.autoRefreshMatches) {
                mainHandler.postDelayed(autoRefreshRunnable, AppConfig.AUTO_REFRESH_INTERVAL_MS);
            }
        }
        renderBottomNav();
        refreshCurrentTabContent();
    }

    private void refreshCurrentTabContent() {
        bodyContainer.removeAllViews();
        matchesListContainer = null;
        matchesBannerTv = null;
        matchesProgress = null;

        switch (currentTab) {
            case 0:
                buildHomeTab();
                break;
            case 1:
                buildChannelsTab();
                break;
            case 2:
                buildMatchesTab();
                break;
            case 3:
                buildLinkTesterTab();
                break;
            case 4:
                buildSettingsTab();
                break;
        }
    }

    // ==================== 1. HOME TAB ====================
    private void buildHomeTab() {
        List<ChannelModel> channels = channelRepo.getAll();
        int favCount = 0;
        for (ChannelModel c : channels) {
            if (c.favorite) favCount++;
        }

        int todayCount = todayMatchesState.matches.size();
        int liveCount = 0;
        MatchModel nextUpcoming = null;
        for (MatchModel m : todayMatchesState.matches) {
            if (m.status == MatchStatus.LIVE || m.status == MatchStatus.HALFTIME) {
                liveCount++;
            } else if (m.status == MatchStatus.UPCOMING && nextUpcoming == null) {
                nextUpcoming = m;
            }
        }

        LinearLayout statsCard = makeCard();
        statsCard.addView(sectionTitle(t("الإحصائيات المباشرة", "Live Overview")));

        LinearLayout row1 = new LinearLayout(this);
        row1.setOrientation(LinearLayout.HORIZONTAL);
        row1.setPadding(0, dp(10), 0, 0);
        row1.addView(makeStatPill(t("مباريات اليوم", "Today"), String.valueOf(todayCount), GOLD));
        row1.addView(makeStatPill(t("مباشرة الآن", "Live Now"), String.valueOf(liveCount), liveCount > 0 ? LIVE_RED : GOLD));
        statsCard.addView(row1);

        LinearLayout row2 = new LinearLayout(this);
        row2.setOrientation(LinearLayout.HORIZONTAL);
        row2.setPadding(0, dp(8), 0, 0);
        row2.addView(makeStatPill(t("القنوات المحفوظة", "Channels"), String.valueOf(channels.size()), WHITE));
        row2.addView(makeStatPill(t("المفضلة", "Favorites"), String.valueOf(favCount), GOLD));
        statsCard.addView(row2);

        TextView updatedTv = new TextView(this);
        String timeStr = todayMatchesState.lastUpdatedMillis > 0
                ? formatTimeTripoli(todayMatchesState.lastUpdatedMillis)
                : t("لم يتم التحديث بعد", "Not updated yet");
        updatedTv.setText(t("آخر تحديث للمباريات: ", "Last update: ") + timeStr);
        updatedTv.setTextColor(MUTED);
        updatedTv.setTextSize(12);
        updatedTv.setPadding(0, dp(10), 0, 0);
        statsCard.addView(updatedTv);
        bodyContainer.addView(statsCard);

        // Next Upcoming Match Card
        LinearLayout nextCard = makeCard();
        nextCard.addView(sectionTitle(t("المباراة القادمة", "Next Upcoming Match")));
        if (nextUpcoming != null) {
            nextCard.addView(buildMatchCardInner(nextUpcoming));
        } else {
            TextView noNext = new TextView(this);
            noNext.setText(todayMatchesState.matches.isEmpty()
                    ? t("اضغط «تحديث المباريات» لجلب جدول اليوم.", "Tap Refresh Matches to load today's schedule.")
                    : t("لا توجد مباريات قادمة متبقية لليوم.", "No upcoming matches left today."));
            noNext.setTextColor(MUTED);
            noNext.setTextSize(13);
            noNext.setPadding(0, dp(8), 0, 0);
            nextCard.addView(noNext);
        }
        bodyContainer.addView(nextCard);

        // Quick Actions Card
        LinearLayout actionsCard = makeCard();
        actionsCard.addView(sectionTitle(t("الوصول السريع", "Quick Actions")));

        Button playBtn = makePrimaryButton(t("▶ تشغيل رابط بث مباشر (HTTPS)", "▶ Play Live Stream (HTTPS)"));
        playBtn.setOnClickListener(v -> showQuickPlayDialog());
        actionsCard.addView(playBtn);

        Button addChBtn = makeSecondaryButton(t("＋ إضافة قناة جديدة لقائمتي", "＋ Add New Channel"));
        addChBtn.setOnClickListener(v -> showChannelFormDialog(null));
        actionsCard.addView(addChBtn);

        Button checkBtn = makeSecondaryButton(t("🔍 فحص الرابط", "🔍 Test Stream Link"));
        checkBtn.setOnClickListener(v -> switchTab(3));
        actionsCard.addView(checkBtn);

        Button refreshMatchesBtn = makeSecondaryButton(t("🔄 تحديث المباريات", "🔄 Refresh Matches"));
        refreshMatchesBtn.setOnClickListener(v -> {
            loadMatches(0, true);
            Toast.makeText(this, t("جاري تحديث مباريات اليوم...", "Refreshing today's matches..."), Toast.LENGTH_SHORT).show();
        });
        actionsCard.addView(refreshMatchesBtn);

        bodyContainer.addView(actionsCard);
    }

    // ==================== 2. CHANNELS TAB ====================
    private void buildChannelsTab() {
        LinearLayout topCard = makeCard();
        topCard.addView(sectionTitle(t("القنوات ومصادر البث المباشر", "Channels & Live Streams")));

        // Source Mode Switcher: My Channels | Sports M3U | Arabic M3U
        LinearLayout modeRow = new LinearLayout(this);
        modeRow.setOrientation(LinearLayout.HORIZONTAL);
        modeRow.setPadding(0, dp(10), 0, 0);
        String[] modeLabels = isAr()
                ? new String[]{"قنواتي", "رياضة M3U", "عربية M3U"}
                : new String[]{"My List", "Sports M3U", "Arabic M3U"};
        for (int i = 0; i < 3; i++) {
            final int mIdx = i;
            boolean sel = channelSourceMode == mIdx;
            Button mb = new Button(this);
            mb.setText(modeLabels[i]);
            mb.setTextSize(12);
            mb.setSingleLine(true);
            mb.setTypeface(null, sel ? Typeface.BOLD : Typeface.NORMAL);
            mb.setTextColor(sel ? BG_PRIMARY : WHITE);
            mb.setBackground(makeRoundedBg(sel ? GOLD : CARD_INNER, 10));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(38), 1f);
            lp.setMargins(dp(3), 0, dp(3), 0);
            mb.setLayoutParams(lp);
            mb.setOnClickListener(v -> {
                channelSourceMode = mIdx;
                refreshCurrentTabContent();
                if (mIdx == 1) {
                    loadM3uPlaylist(M3uPlaylistService.URL_SPORTS_M3U, t("رياضة", "Sports"));
                } else if (mIdx == 2) {
                    loadM3uPlaylist(M3uPlaylistService.URL_ARABIC_M3U, t("عربية", "Arabic"));
                }
            });
            modeRow.addView(mb);
        }
        topCard.addView(modeRow);

        if (channelSourceMode == 0) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setPadding(0, dp(10), 0, 0);

            Button addBtn = makePrimaryButton(t("＋ إضافة قناة", "＋ Add Channel"));
            LinearLayout.LayoutParams lp1 = new LinearLayout.LayoutParams(0, dp(44), 1f);
            lp1.setMargins(0, 0, dp(6), 0);
            addBtn.setLayoutParams(lp1);
            addBtn.setOnClickListener(v -> showChannelFormDialog(null));
            row.addView(addBtn);

            Button favBtn = makeSecondaryButton(showFavoritesOnly ? t("عرض الكل", "Show All") : t("★ المفضلة", "★ Favorites"));
            LinearLayout.LayoutParams lp2 = new LinearLayout.LayoutParams(0, dp(44), 1f);
            favBtn.setLayoutParams(lp2);
            favBtn.setOnClickListener(v -> {
                showFavoritesOnly = !showFavoritesOnly;
                refreshCurrentTabContent();
            });
            row.addView(favBtn);
            topCard.addView(row);
        } else {
            EditText searchEt = new EditText(this);
            searchEt.setHint(t("ابحث عن اسم القناة...", "Search channel name..."));
            searchEt.setText(channelSearchQuery);
            searchEt.setTextColor(WHITE);
            searchEt.setHintTextColor(MUTED);
            searchEt.setSingleLine(true);
            searchEt.setBackground(makeRoundedBg(CARD_INNER, 10));
            searchEt.setPadding(dp(12), dp(8), dp(12), dp(8));
            LinearLayout.LayoutParams sLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            sLp.setMargins(0, dp(10), 0, 0);
            searchEt.setLayoutParams(sLp);
            searchEt.addTextChangedListener(new TextWatcher() {
                @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
                @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
                @Override
                public void afterTextChanged(Editable s) {
                    channelSearchQuery = s.toString().trim();
                    renderM3uListInPlace();
                }
            });
            topCard.addView(searchEt);

            LinearLayout m3uCtrlRow = new LinearLayout(this);
            m3uCtrlRow.setOrientation(LinearLayout.HORIZONTAL);
            m3uCtrlRow.setGravity(Gravity.CENTER_VERTICAL);
            m3uCtrlRow.setPadding(0, dp(8), 0, 0);

            m3uStatusTv = new TextView(this);
            m3uStatusTv.setTextColor(MUTED);
            m3uStatusTv.setTextSize(12);
            m3uStatusTv.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            m3uCtrlRow.addView(m3uStatusTv);

            Button reloadM3uBtn = makeSmallBtn(t("🔄 تحديث القائمة", "🔄 Reload"), GOLD, BG_PRIMARY);
            reloadM3uBtn.setOnClickListener(v -> {
                if (channelSourceMode == 1) {
                    loadM3uPlaylist(M3uPlaylistService.URL_SPORTS_M3U, t("رياضة", "Sports"));
                } else {
                    loadM3uPlaylist(M3uPlaylistService.URL_ARABIC_M3U, t("عربية", "Arabic"));
                }
            });
            m3uCtrlRow.addView(reloadM3uBtn);
            topCard.addView(m3uCtrlRow);
        }

        bodyContainer.addView(topCard);

        if (channelSourceMode == 0) {
            renderSavedChannelsList();
        } else {
            m3uListContainer = new LinearLayout(this);
            m3uListContainer.setOrientation(LinearLayout.VERTICAL);
            bodyContainer.addView(m3uListContainer);
            renderM3uListInPlace();
        }
    }

    private void renderSavedChannelsList() {
        List<ChannelModel> channels = channelRepo.getAll();
        boolean any = false;
        for (ChannelModel ch : channels) {
            if (showFavoritesOnly && !ch.favorite) continue;
            any = true;
            bodyContainer.addView(buildChannelCard(ch, false));
        }
        if (!any) {
            LinearLayout empty = makeCard();
            TextView tv = new TextView(this);
            tv.setText(t("لا توجد قنوات محفوظة حالياً.", "No channels saved yet."));
            tv.setTextColor(MUTED);
            tv.setGravity(Gravity.CENTER);
            empty.addView(tv);
            bodyContainer.addView(empty);
        }
    }

    private void loadM3uPlaylist(String url, String defaultCategory) {
        isM3uLoading = true;
        if (m3uStatusTv != null) {
            m3uStatusTv.setText(t("جاري تحميل قائمة القنوات المحدثة...", "Loading updated playlist..."));
        }
        executor.execute(() -> {
            List<ChannelModel> loaded = m3uService.fetchPlaylist(url, defaultCategory);
            mainHandler.post(() -> {
                m3uChannels = loaded;
                isM3uLoading = false;
                if (currentTab == 1 && channelSourceMode != 0) {
                    renderM3uListInPlace();
                }
            });
        });
    }

    private void renderM3uListInPlace() {
        if (m3uListContainer == null) return;
        m3uListContainer.removeAllViews();

        if (m3uStatusTv != null) {
            if (isM3uLoading) {
                m3uStatusTv.setText(t("جاري تحميل قائمة القنوات المحدثة...", "Loading updated playlist..."));
            } else if (m3uChannels.isEmpty()) {
                m3uStatusTv.setText(t("تعذر تحميل القائمة. تأكد من الاتصال بالإنترنت.", "Could not load playlist. Check internet."));
            } else {
                m3uStatusTv.setText(t("تم تحديث القائمة: " + m3uChannels.size() + " قناة جاهزة.",
                        "Playlist updated: " + m3uChannels.size() + " channels ready."));
            }
        }

        String q = channelSearchQuery.toLowerCase(Locale.US);
        List<ChannelModel> filtered = new java.util.ArrayList<>();
        for (ChannelModel ch : m3uChannels) {
            if (q.isEmpty() || ch.name.toLowerCase(Locale.US).contains(q)) {
                filtered.add(ch);
            }
        }

        int shown = Math.min(filtered.size(), m3uDisplayLimit);
        for (int i = 0; i < shown; i++) {
            m3uListContainer.addView(buildChannelCard(filtered.get(i), true));
        }

        if (filtered.size() > shown) {
            int remaining = filtered.size() - shown;
            Button loadMoreBtn = makeSecondaryButton(
                    t("عرض المزيد (متبقي " + remaining + " قناة)", "Load More (" + remaining + " left)"));
            loadMoreBtn.setOnClickListener(v -> {
                m3uDisplayLimit += 60;
                renderM3uListInPlace();
            });
            m3uListContainer.addView(loadMoreBtn);
        }

        if (shown == 0 && !isM3uLoading) {
            LinearLayout empty = makeCard();
            TextView tv = new TextView(this);
            tv.setText(t("لم يتم العثور على قنوات مطابقة.", "No matching channels found."));
            tv.setTextColor(MUTED);
            tv.setGravity(Gravity.CENTER);
            empty.addView(tv);
            m3uListContainer.addView(empty);
        }
    }

    private View buildChannelCard(ChannelModel ch, boolean isM3uItem) {
        LinearLayout card = makeCard();
        LinearLayout topRow = new LinearLayout(this);
        topRow.setOrientation(LinearLayout.HORIZONTAL);
        topRow.setGravity(Gravity.CENTER_VERTICAL);

        ImageView logoIv = new ImageView(this);
        logoIv.setLayoutParams(new LinearLayout.LayoutParams(dp(44), dp(44)));
        ImageCacheManager.loadLogo(this, ch.logoUrl, logoIv, android.R.drawable.ic_media_play);
        topRow.addView(logoIv);

        LinearLayout infoCol = new LinearLayout(this);
        infoCol.setOrientation(LinearLayout.VERTICAL);
        infoCol.setPadding(dp(10), 0, dp(10), 0);
        infoCol.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView nameTv = new TextView(this);
        nameTv.setText((ch.favorite ? "★ " : "") + ch.name);
        nameTv.setTextColor(WHITE);
        nameTv.setTextSize(15);
        nameTv.setTypeface(null, Typeface.BOLD);
        infoCol.addView(nameTv);

        int backupCount = (ch.backupUrl1 != null && !ch.backupUrl1.isEmpty() ? 1 : 0)
                + (ch.backupUrl2 != null && !ch.backupUrl2.isEmpty() ? 1 : 0);
        TextView metaTv = new TextView(this);
        metaTv.setText(isM3uItem ? ch.category : (ch.category + " • " + (1 + backupCount) + " " + t("مصدر", "source(s)")));
        metaTv.setTextColor(GOLD);
        metaTv.setTextSize(12);
        infoCol.addView(metaTv);

        if (ch.notes != null && !ch.notes.isEmpty()) {
            TextView noteTv = new TextView(this);
            noteTv.setText(ch.notes);
            noteTv.setTextColor(MUTED);
            noteTv.setTextSize(11);
            noteTv.setSingleLine(true);
            noteTv.setEllipsize(TextUtils.TruncateAt.END);
            infoCol.addView(noteTv);
        }
        topRow.addView(infoCol);
        card.addView(topRow);

        LinearLayout btnRow = new LinearLayout(this);
        btnRow.setOrientation(LinearLayout.HORIZONTAL);
        btnRow.setPadding(0, dp(10), 0, 0);

        Button playBtn = makeSmallBtn(t("▶ تشغيل", "▶ Play"), GREEN, WHITE);
        playBtn.setOnClickListener(v -> PlayerActivity.launch(this, ch.name, ch.toStreamSources()));
        btnRow.addView(playBtn);

        if (isM3uItem) {
            Button saveBtn = makeSmallBtn(t("☆ حفظ في قنواتي", "☆ Save"), BORDER_NAVY, GOLD);
            saveBtn.setOnClickListener(v -> {
                ChannelModel copy = new ChannelModel();
                copy.name = ch.name;
                copy.logoUrl = ch.logoUrl;
                copy.category = ch.category;
                copy.primaryUrl = ch.primaryUrl;
                copy.rightsConfirmed = true;
                copy.favorite = true;
                channelRepo.saveOrUpdate(copy);
                Toast.makeText(this, t("تم حفظ القناة في قنواتي", "Saved to My Channels"), Toast.LENGTH_SHORT).show();
            });
            btnRow.addView(saveBtn);
        } else {
            Button editBtn = makeSmallBtn(t("تعديل", "Edit"), BORDER_NAVY, WHITE);
            editBtn.setOnClickListener(v -> showChannelFormDialog(ch));
            btnRow.addView(editBtn);

            Button favToggle = makeSmallBtn(ch.favorite ? "★" : "☆", BORDER_NAVY, GOLD);
            favToggle.setOnClickListener(v -> {
                channelRepo.toggleFavorite(ch.id);
                refreshCurrentTabContent();
            });
            btnRow.addView(favToggle);

            Button delBtn = makeSmallBtn(t("حذف", "Delete"), 0xFF3F1D24, LIVE_RED);
            delBtn.setOnClickListener(v -> {
                channelRepo.delete(ch.id);
                refreshCurrentTabContent();
            });
            btnRow.addView(delBtn);
        }

        card.addView(btnRow);
        return card;
    }

    private void showChannelFormDialog(ChannelModel existing) {
        ScrollView sv = new ScrollView(this);
        LinearLayout form = new LinearLayout(this);
        form.setOrientation(LinearLayout.VERTICAL);
        form.setPadding(dp(18), dp(12), dp(18), dp(8));
        sv.addView(form);

        EditText nameEt = makeDialogInput(form, t("اسم القناة *", "Channel Name *"));
        EditText logoEt = makeDialogInput(form, t("رابط شعار القناة HTTPS (اختياري)", "Channel Logo HTTPS URL (optional)"));
        EditText catEt = makeDialogInput(form, t("تصنيف القناة (مثال: كرة قدم)", "Category (e.g. Football)"));
        EditText primaryEt = makeDialogInput(form, t("رابط البث الرئيسي HTTPS *", "Primary Stream HTTPS URL *"));
        EditText backup1Et = makeDialogInput(form, t("رابط البث الاحتياطي الأول HTTPS (اختياري)", "Backup Stream 1 HTTPS (optional)"));
        EditText backup2Et = makeDialogInput(form, t("رابط البث الاحتياطي الثاني HTTPS (اختياري)", "Backup Stream 2 HTTPS (optional)"));
        EditText notesEt = makeDialogInput(form, t("ملاحظات (اختياري)", "Notes (optional)"));

        CheckBox rightsCb = new CheckBox(this);
        rightsCb.setText(t("أؤكد أنني أملك حق استخدام مصدر البث المصرح به", "I confirm I have rights to use this stream source"));
        form.addView(rightsCb);

        if (existing != null) {
            nameEt.setText(existing.name);
            logoEt.setText(existing.logoUrl);
            catEt.setText(existing.category);
            primaryEt.setText(existing.primaryUrl);
            backup1Et.setText(existing.backupUrl1);
            backup2Et.setText(existing.backupUrl2);
            notesEt.setText(existing.notes);
            rightsCb.setChecked(existing.rightsConfirmed);
        }

        Button testUrlBtn = makeSecondaryButton(t("🔍 اختبار الرابط الرئيسي", "🔍 Test Primary Link"));
        testUrlBtn.setOnClickListener(v -> {
            String u = primaryEt.getText().toString().trim();
            Toast.makeText(this, t("جاري فحص الرابط...", "Testing link..."), Toast.LENGTH_SHORT).show();
            executor.execute(() -> {
                LinkCheckResult res = LinkCheckerService.checkStreamUrl(u);
                mainHandler.post(() -> new AlertDialog.Builder(this)
                        .setTitle(res.status.arabicLabel)
                        .setMessage(res.details)
                        .setPositiveButton(t("حسناً", "OK"), null)
                        .show());
            });
        });
        form.addView(testUrlBtn);

        new AlertDialog.Builder(this)
                .setTitle(existing == null ? t("إضافة قناة جديدة لقائمتي", "Add New Channel") : t("تعديل القناة", "Edit Channel"))
                .setView(sv)
                .setPositiveButton(t("حفظ القناة", "Save"), (d, w) -> {
                    String name = nameEt.getText().toString().trim();
                    String primary = primaryEt.getText().toString().trim();
                    String b1 = backup1Et.getText().toString().trim();
                    String b2 = backup2Et.getText().toString().trim();

                    if (name.isEmpty()) {
                        Toast.makeText(this, t("يرجى إدخال اسم القناة", "Enter channel name"), Toast.LENGTH_SHORT).show();
                        return;
                    }
                    if (!primary.startsWith("https://")) {
                        Toast.makeText(this, t("رابط البث الرئيسي يجب أن يبدأ بـ https://", "Primary URL must start with https://"), Toast.LENGTH_LONG).show();
                        return;
                    }
                    if ((!b1.isEmpty() && !b1.startsWith("https://")) || (!b2.isEmpty() && !b2.startsWith("https://"))) {
                        Toast.makeText(this, t("الروابط الاحتياطية يجب أن تبدأ بـ https://", "Backup URLs must start with https://"), Toast.LENGTH_LONG).show();
                        return;
                    }
                    if (!rightsCb.isChecked()) {
                        Toast.makeText(this, t("يرجى تأكيد حق استخدام مصدر البث", "Please confirm stream usage rights"), Toast.LENGTH_LONG).show();
                        return;
                    }

                    ChannelModel model = existing != null ? existing : new ChannelModel();
                    model.name = name;
                    model.logoUrl = logoEt.getText().toString().trim();
                    model.category = catEt.getText().toString().trim().isEmpty() ? t("رياضة", "Sports") : catEt.getText().toString().trim();
                    model.primaryUrl = primary;
                    model.backupUrl1 = b1;
                    model.backupUrl2 = b2;
                    model.notes = notesEt.getText().toString().trim();
                    model.rightsConfirmed = true;

                    channelRepo.saveOrUpdate(model);
                    currentTab = 1;
                    renderBottomNav();
                    refreshCurrentTabContent();
                })
                .setNegativeButton(t("إلغاء", "Cancel"), null)
                .show();
    }

    // ==================== 3. MATCHES TAB ====================
    private void buildMatchesTab() {
        LinearLayout topCard = makeCard();
        LinearLayout titleRow = new LinearLayout(this);
        titleRow.setOrientation(LinearLayout.HORIZONTAL);
        titleRow.setGravity(Gravity.CENTER_VERTICAL);

        TextView titleTv = sectionTitle(t("المباريات (توقيت طرابلس 24س)", "Matches (Tripoli 24h)"));
        titleTv.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        titleRow.addView(titleTv);

        Button refreshBtn = makeSmallBtn(t("🔄 تحديث", "🔄 Refresh"), GOLD, BG_PRIMARY);
        refreshBtn.setOnClickListener(v -> loadMatches(selectedDayOffset, false));
        titleRow.addView(refreshBtn);
        topCard.addView(titleRow);

        // Day Switcher: Yesterday | Today | Tomorrow
        LinearLayout dayRow = new LinearLayout(this);
        dayRow.setOrientation(LinearLayout.HORIZONTAL);
        dayRow.setPadding(0, dp(10), 0, 0);
        int[] offsets = new int[]{-1, 0, 1};
        String[] dayLabels = isAr()
                ? new String[]{"الأمس", "اليوم", "غداً"}
                : new String[]{"Yesterday", "Today", "Tomorrow"};
        for (int i = 0; i < 3; i++) {
            final int offset = offsets[i];
            boolean sel = selectedDayOffset == offset;
            Button db = new Button(this);
            db.setText(dayLabels[i]);
            db.setTextSize(13);
            db.setTypeface(null, sel ? Typeface.BOLD : Typeface.NORMAL);
            db.setTextColor(sel ? BG_PRIMARY : WHITE);
            db.setBackground(makeRoundedBg(sel ? GOLD : CARD_INNER, 10));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(38), 1f);
            lp.setMargins(dp(3), 0, dp(3), 0);
            db.setLayoutParams(lp);
            db.setOnClickListener(v -> {
                selectedDayOffset = offset;
                refreshCurrentTabContent();
                loadMatches(offset, false);
            });
            dayRow.addView(db);
        }
        topCard.addView(dayRow);

        Button liveFilterBtn = makeSecondaryButton(showLiveMatchesOnly
                ? t("عرض كل المباريات", "Show All Matches")
                : t("● المباشرة فقط", "● Live Only"));
        liveFilterBtn.setOnClickListener(v -> {
            showLiveMatchesOnly = !showLiveMatchesOnly;
            refreshCurrentTabContent();
        });
        topCard.addView(liveFilterBtn);

        matchesBannerTv = new TextView(this);
        matchesBannerTv.setTextSize(12);
        matchesBannerTv.setPadding(0, dp(8), 0, 0);
        topCard.addView(matchesBannerTv);

        matchesProgress = new ProgressBar(this);
        matchesProgress.setVisibility(isMatchesLoading ? View.VISIBLE : View.GONE);
        topCard.addView(matchesProgress);

        bodyContainer.addView(topCard);

        matchesListContainer = new LinearLayout(this);
        matchesListContainer.setOrientation(LinearLayout.VERTICAL);
        bodyContainer.addView(matchesListContainer);

        renderMatchesInPlace();
    }

    private void loadMatches(int dayOffset, boolean isTodayBackgroundRefresh) {
        if (!isTodayBackgroundRefresh && matchesProgress != null) {
            isMatchesLoading = true;
            matchesProgress.setVisibility(View.VISIBLE);
        }
        executor.execute(() -> {
            MatchesResponse res = matchesRepo.fetchMatches(dayOffset, isAr());
            mainHandler.post(() -> {
                if (dayOffset == 0) {
                    todayMatchesState = res;
                }
                if (dayOffset == selectedDayOffset) {
                    viewedMatchesState = res;
                }
                isMatchesLoading = false;
                if (currentTab == 2 && matchesListContainer != null) {
                    if (matchesProgress != null) matchesProgress.setVisibility(View.GONE);
                    renderMatchesInPlace();
                } else if (currentTab == 0 && isTodayBackgroundRefresh) {
                    refreshCurrentTabContent();
                }
            });
        });
    }

    private void renderMatchesInPlace() {
        if (matchesListContainer == null) return;
        matchesListContainer.removeAllViews();

        if (matchesBannerTv != null) {
            if (viewedMatchesState.errorMessage != null) {
                matchesBannerTv.setText("⚠ " + viewedMatchesState.errorMessage);
                matchesBannerTv.setTextColor(viewedMatchesState.fromCache ? GOLD : LIVE_RED);
                matchesBannerTv.setVisibility(View.VISIBLE);
            } else if (viewedMatchesState.lastUpdatedMillis > 0) {
                matchesBannerTv.setText(t("آخر تحديث: ", "Updated: ")
                        + formatTimeTripoli(viewedMatchesState.lastUpdatedMillis)
                        + " (" + MatchesRepository.getDateStringForOffset(selectedDayOffset) + ")");
                matchesBannerTv.setTextColor(MUTED);
                matchesBannerTv.setVisibility(View.VISIBLE);
            } else {
                matchesBannerTv.setVisibility(View.GONE);
            }
        }

        int shown = 0;
        for (MatchModel m : viewedMatchesState.matches) {
            if (showLiveMatchesOnly && m.status != MatchStatus.LIVE && m.status != MatchStatus.HALFTIME) {
                continue;
            }
            LinearLayout card = makeCard();
            card.addView(buildMatchCardInner(m));
            matchesListContainer.addView(card);
            shown++;
        }

        if (shown == 0) {
            LinearLayout empty = makeCard();
            TextView tv = new TextView(this);
            tv.setText(isMatchesLoading
                    ? t("جاري جلب المباريات...", "Loading matches...")
                    : (showLiveMatchesOnly
                    ? t("لا توجد مباريات مباشرة حالياً.", "No live matches right now.")
                    : t("لا توجد مباريات مسجلة لهذا اليوم.", "No matches found for this day.")));
            tv.setTextColor(MUTED);
            tv.setGravity(Gravity.CENTER);
            empty.addView(tv);
            matchesListContainer.addView(empty);
        }
    }

    private View buildMatchCardInner(MatchModel m) {
        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.VERTICAL);

        // Top League Bar + LIVE Badge
        LinearLayout topRow = new LinearLayout(this);
        topRow.setOrientation(LinearLayout.HORIZONTAL);
        topRow.setGravity(Gravity.CENTER_VERTICAL);

        ImageView leagueIv = new ImageView(this);
        leagueIv.setLayoutParams(new LinearLayout.LayoutParams(dp(20), dp(20)));
        ImageCacheManager.loadLogo(this, m.leagueBadgeUrl, leagueIv, android.R.drawable.ic_menu_compass);
        topRow.addView(leagueIv);

        TextView leagueTv = new TextView(this);
        leagueTv.setText(m.leagueName);
        leagueTv.setTextColor(MUTED);
        leagueTv.setTextSize(12);
        leagueTv.setSingleLine(true);
        leagueTv.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams lLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        lLp.setMargins(dp(6), 0, dp(6), 0);
        leagueTv.setLayoutParams(lLp);
        topRow.addView(leagueTv);

        if (m.status == MatchStatus.LIVE) {
            TextView liveBadge = new TextView(this);
            liveBadge.setText("● LIVE");
            liveBadge.setTextColor(WHITE);
            liveBadge.setTextSize(11);
            liveBadge.setTypeface(null, Typeface.BOLD);
            liveBadge.setBackground(makeRoundedBg(LIVE_RED, 8));
            liveBadge.setPadding(dp(8), dp(2), dp(8), dp(2));
            topRow.addView(liveBadge);
        } else {
            TextView stTv = new TextView(this);
            stTv.setText(m.status.getLabel(isAr()));
            stTv.setTextColor(m.status == MatchStatus.HALFTIME ? GOLD : MUTED);
            stTv.setTextSize(11);
            topRow.addView(stTv);
        }
        wrap.addView(topRow);

        // Teams Row: Force LTR inside so Home Logo is strictly LEFT and Away Logo is strictly RIGHT
        LinearLayout teamsRow = new LinearLayout(this);
        teamsRow.setOrientation(LinearLayout.HORIZONTAL);
        teamsRow.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        teamsRow.setGravity(Gravity.CENTER_VERTICAL);
        teamsRow.setPadding(0, dp(12), 0, dp(10));

        // Left: Home Team
        teamsRow.addView(buildTeamColumn(m.homeTeam, m.homeBadgeUrl));

        // Center: Score or Kickoff Time
        LinearLayout centerCol = new LinearLayout(this);
        centerCol.setOrientation(LinearLayout.VERTICAL);
        centerCol.setGravity(Gravity.CENTER);
        centerCol.setPadding(dp(6), 0, dp(6), 0);

        TextView scoreOrTimeTv = new TextView(this);
        if (m.homeScore != null && m.awayScore != null && m.status != MatchStatus.UPCOMING) {
            scoreOrTimeTv.setText(m.homeScore + " - " + m.awayScore);
            scoreOrTimeTv.setTextColor(m.status == MatchStatus.LIVE ? GOLD : WHITE);
            scoreOrTimeTv.setTextSize(20);
        } else {
            scoreOrTimeTv.setText(m.formattedTime24h);
            scoreOrTimeTv.setTextColor(GOLD);
            scoreOrTimeTv.setTextSize(18);
        }
        scoreOrTimeTv.setTypeface(null, Typeface.BOLD);
        scoreOrTimeTv.setGravity(Gravity.CENTER);
        centerCol.addView(scoreOrTimeTv);

        TextView subTimeTv = new TextView(this);
        subTimeTv.setText(m.status == MatchStatus.UPCOMING ? "Africa/Tripoli" : m.formattedTime24h);
        subTimeTv.setTextColor(MUTED);
        subTimeTv.setTextSize(10);
        subTimeTv.setGravity(Gravity.CENTER);
        centerCol.addView(subTimeTv);
        teamsRow.addView(centerCol);

        // Right: Away Team
        teamsRow.addView(buildTeamColumn(m.awayTeam, m.awayBadgeUrl));
        wrap.addView(teamsRow);

        // Watch button or "البث غير متوفر حالياً" + Reminder for upcoming matches
        if (m.linkedStreams != null && !m.linkedStreams.isEmpty()) {
            Button watchBtn = makePrimaryButton(t("▶ مشاهدة البث المرخص", "▶ Watch Licensed Stream"));
            watchBtn.setOnClickListener(v -> PlayerActivity.launch(this, m.homeTeam + " × " + m.awayTeam, m.linkedStreams));
            wrap.addView(watchBtn);
        } else {
            TextView noStreamTv = new TextView(this);
            noStreamTv.setText(t("البث غير متوفر حالياً", "Stream currently unavailable"));
            noStreamTv.setTextColor(MUTED);
            noStreamTv.setTextSize(12);
            noStreamTv.setGravity(Gravity.CENTER);
            noStreamTv.setBackground(makeRoundedBg(CARD_INNER, 8));
            noStreamTv.setPadding(dp(8), dp(6), dp(8), dp(6));
            wrap.addView(noStreamTv);
        }

        if (m.status == MatchStatus.UPCOMING && m.kickoffMillis > System.currentTimeMillis() + 15 * 60 * 1000L) {
            Button remindBtn = makeSecondaryButton(t("🔔 ذكّرني قبل المباراة بـ 15 دقيقة", "🔔 Remind me 15m before"));
            remindBtn.setOnClickListener(v -> scheduleMatchReminder(m));
            wrap.addView(remindBtn);
        }

        return wrap;
    }

    private void scheduleMatchReminder(MatchModel m) {
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 101);
        }
        boolean ok = MatchReminderReceiver.schedule15MinReminder(
                this,
                m.id != null ? m.id : m.homeTeam,
                m.homeTeam + " × " + m.awayTeam,
                m.formattedTime24h,
                m.kickoffMillis
        );
        Toast.makeText(this,
                ok ? t("تم ضبط التذكير قبل المباراة بـ 15 دقيقة", "Reminder set 15m before kickoff")
                   : t("المباراة ستبدأ خلال أقل من 15 دقيقة", "Match starts in less than 15m"),
                Toast.LENGTH_SHORT).show();
    }

    private LinearLayout buildTeamColumn(String teamName, String badgeUrl) {
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setGravity(Gravity.CENTER);
        col.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        ImageView iv = new ImageView(this);
        iv.setLayoutParams(new LinearLayout.LayoutParams(dp(42), dp(42)));
        ImageCacheManager.loadLogo(this, badgeUrl, iv, android.R.drawable.ic_menu_gallery);
        col.addView(iv);

        TextView tv = new TextView(this);
        tv.setText(teamName);
        tv.setTextColor(WHITE);
        tv.setTextSize(12);
        tv.setTypeface(null, Typeface.BOLD);
        tv.setGravity(Gravity.CENTER);
        tv.setMaxLines(2);
        tv.setEllipsize(TextUtils.TruncateAt.END);
        tv.setPadding(dp(4), dp(4), dp(4), 0);
        col.addView(tv);
        return col;
    }

    // ==================== 4. LINK TESTER TAB ====================
    private void buildLinkTesterTab() {
        LinearLayout card = makeCard();
        card.addView(sectionTitle(t("أداة فحص روابط البث (HTTPS)", "Stream Link Checker")));

        TextView hint = new TextView(this);
        hint.setText(t("تتحقق الأداة من صيغة الرابط، استجابة الخادم، زمن الاستجابة، ونوع البث الفعلي (HLS / MP4 / DASH).",
                "Checks URL format, server response, latency in ms, and actual media manifest (HLS / MP4 / DASH)."));
        hint.setTextColor(MUTED);
        hint.setTextSize(12);
        hint.setPadding(0, dp(4), 0, dp(10));
        card.addView(hint);

        EditText urlEt = new EditText(this);
        urlEt.setHint("https://example.com/master.m3u8");
        urlEt.setTextColor(WHITE);
        urlEt.setHintTextColor(MUTED);
        urlEt.setSingleLine(true);
        urlEt.setBackground(makeRoundedBg(CARD_INNER, 10));
        urlEt.setPadding(dp(12), dp(10), dp(12), dp(10));
        card.addView(urlEt);

        LinearLayout resultBox = new LinearLayout(this);
        resultBox.setOrientation(LinearLayout.VERTICAL);
        resultBox.setBackground(makeRoundedBg(CARD_INNER, 12));
        resultBox.setPadding(dp(12), dp(12), dp(12), dp(12));
        resultBox.setVisibility(View.GONE);
        LinearLayout.LayoutParams rLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rLp.setMargins(0, dp(12), 0, 0);
        resultBox.setLayoutParams(rLp);

        Button testBtn = makePrimaryButton(t("🔍 فحص الرابط الآن", "🔍 Check Link Now"));
        testBtn.setOnClickListener(v -> {
            String url = urlEt.getText().toString().trim();
            testBtn.setEnabled(false);
            testBtn.setText(t("جاري الفحص...", "Checking..."));
            executor.execute(() -> {
                LinkCheckResult res = LinkCheckerService.checkStreamUrl(url);
                mainHandler.post(() -> {
                    testBtn.setEnabled(true);
                    testBtn.setText(t("🔍 فحص الرابط الآن", "🔍 Check Link Now"));
                    resultBox.removeAllViews();
                    resultBox.setVisibility(View.VISIBLE);

                    TextView stTv = new TextView(this);
                    stTv.setText(res.status.arabicLabel + " • " + res.contentType + " (" + res.latencyMs + " ms)");
                    stTv.setTextColor(res.status.color);
                    stTv.setTextSize(15);
                    stTv.setTypeface(null, Typeface.BOLD);
                    resultBox.addView(stTv);

                    TextView detTv = new TextView(this);
                    detTv.setText(res.details);
                    detTv.setTextColor(WHITE);
                    detTv.setTextSize(13);
                    detTv.setPadding(0, dp(6), 0, dp(8));
                    resultBox.addView(detTv);

                    if (res.url.startsWith("https://")) {
                        Button playTested = makeSmallBtn(t("▶ تشغيل في المشغل", "▶ Open in Player"), GREEN, WHITE);
                        playTested.setOnClickListener(pv -> PlayerActivity.launch(this, t("رابط مفحوص", "Tested Stream"),
                                Collections.singletonList(new StreamSource(t("المصدر المفحوص", "Tested"), res.url))));
                        resultBox.addView(playTested);
                    }
                });
            });
        });
        card.addView(testBtn);

        Button demoFillBtn = makeSecondaryButton(t("تجربة رابط HLS تجريبي مرخص", "Fill Demo HLS URL"));
        demoFillBtn.setOnClickListener(v -> urlEt.setText(AppConfig.DEMO_HLS_STREAM_URL));
        card.addView(demoFillBtn);

        card.addView(resultBox);
        bodyContainer.addView(card);
    }

    // ==================== 5. SETTINGS TAB ====================
    private void buildSettingsTab() {
        LinearLayout card = makeCard();
        card.addView(sectionTitle(t("إعدادات التطبيق", "App Settings")));

        // Language
        Button langBtn = makeSecondaryButton(t("اللغة الحالية: العربية (تبديل إلى English)", "Language: English (Switch to العربية)"));
        langBtn.setOnClickListener(v -> {
            settings.language = isAr() ? "en" : "ar";
            AppConfig.saveSettings(this, settings);
            buildRootLayout();
            renderBottomNav();
            refreshCurrentTabContent();
        });
        card.addView(langBtn);

        // Default Quality
        Button qualBtn = makeSecondaryButton(t("الجودة الافتراضية: ", "Default Quality: ") + settings.defaultQuality.label);
        qualBtn.setOnClickListener(v -> {
            QualityOption[] opts = QualityOption.values();
            String[] labels = new String[opts.length];
            for (int i = 0; i < opts.length; i++) labels[i] = opts[i].label;
            new AlertDialog.Builder(this)
                    .setTitle(t("اختر الجودة الافتراضية", "Default Quality"))
                    .setItems(labels, (d, which) -> {
                        settings.defaultQuality = opts[which];
                        AppConfig.saveSettings(this, settings);
                        refreshCurrentTabContent();
                    })
                    .show();
        });
        card.addView(qualBtn);

        // Toggles
        card.addView(makeSwitchRow(t("التشغيل التلقائي عند فتح القناة", "Auto-play on open"), settings.autoPlay, (btn, checked) -> {
            settings.autoPlay = checked;
            AppConfig.saveSettings(this, settings);
        }));
        card.addView(makeSwitchRow(t("ملء الشاشة افتراضياً", "Default fullscreen"), settings.defaultFullscreen, (btn, checked) -> {
            settings.defaultFullscreen = checked;
            AppConfig.saveSettings(this, settings);
        }));
        card.addView(makeSwitchRow(t("تحديث المباريات تلقائياً كل 60 ثانية", "Auto-refresh matches (60s)"), settings.autoRefreshMatches, (btn, checked) -> {
            settings.autoRefreshMatches = checked;
            AppConfig.saveSettings(this, settings);
        }));

        bodyContainer.addView(card);

        // Data & Management Card
        LinearLayout dataCard = makeCard();
        dataCard.addView(sectionTitle(t("إدارة القنوات ومصادر البيانات", "Channels & Data Sources")));

        Button manageChBtn = makeSecondaryButton(t("📺 إدارة القنوات المحفوظة", "📺 Manage Saved Channels"));
        manageChBtn.setOnClickListener(v -> switchTab(1));
        dataCard.addView(manageChBtn);

        Button dataSourceBtn = makeSecondaryButton(t("⚙ إعدادات API المباريات و streams.json", "⚙ Matches API & streams.json"));
        dataSourceBtn.setOnClickListener(v -> showDataSourcesDialog());
        dataCard.addView(dataSourceBtn);

        Button clearCacheBtn = makeSecondaryButton(t("🗑 مسح البيانات المؤقتة (الشعارات والمباريات)", "🗑 Clear Cached Data"));
        clearCacheBtn.setOnClickListener(v -> {
            ImageCacheManager.clearCache(this);
            matchesRepo.clearCache();
            m3uService.clearCache();
            new StreamsConfigRepository(this).clearCache();
            Toast.makeText(this, t("تم مسح جميع البيانات المؤقتة", "Cache cleared"), Toast.LENGTH_SHORT).show();
        });
        dataCard.addView(clearCacheBtn);

        bodyContainer.addView(dataCard);

        // App Info Card
        LinearLayout infoCard = makeCard();
        infoCard.addView(sectionTitle(t("معلومات التطبيق", "App Info")));
        TextView infoTv = new TextView(this);
        infoTv.setText(AppConfig.APP_TITLE + "\n"
                + t("الإصدار: ", "Version: ") + AppConfig.APP_VERSION + "\n"
                + t("المنطقة الزمنية للمباريات: ", "Matches Timezone: ") + AppConfig.TIMEZONE_ID + " (24h)");
        infoTv.setTextColor(MUTED);
        infoTv.setTextSize(13);
        infoTv.setPadding(0, dp(6), 0, 0);
        infoCard.addView(infoTv);
        bodyContainer.addView(infoCard);
    }

    private void showDataSourcesDialog() {
        ScrollView sv = new ScrollView(this);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(18), dp(12), dp(18), dp(8));
        sv.addView(box);

        String currentProvider = AppConfig.getApiProvider(this);
        CheckBox useFootballDataCb = new CheckBox(this);
        useFootballDataCb.setText(t("استخدام football-data.org / خادم وسيط (بدلاً من ESPN المباشر)", "Use football-data.org / Proxy (instead of ESPN)"));
        useFootballDataCb.setChecked(AppConfig.PROVIDER_FOOTBALL_DATA.equals(currentProvider));
        box.addView(useFootballDataCb);

        EditText apiUrlEt = makeDialogInput(box, t("رابط API المباريات (HTTPS)", "Matches API Base URL"));
        apiUrlEt.setText(AppConfig.getMatchesApiBaseUrl(this));

        EditText tokenEt = makeDialogInput(box, t("مفتاح API (اختياري — X-Auth-Token)", "API Token (optional)"));
        tokenEt.setText(AppConfig.getMatchesApiToken(this));

        EditText streamsUrlEt = makeDialogInput(box, t("رابط ملف streams.json الخارجي", "External streams.json URL"));
        streamsUrlEt.setText(AppConfig.getStreamsJsonUrl(this));

        useFootballDataCb.setOnCheckedChangeListener((btn, isChecked) -> {
            apiUrlEt.setText(isChecked ? AppConfig.DEFAULT_FOOTBALL_DATA_URL : AppConfig.DEFAULT_ESPN_URL);
        });

        new AlertDialog.Builder(this)
                .setTitle(t("إدارة مصادر البيانات", "Data Sources Config"))
                .setView(sv)
                .setPositiveButton(t("حفظ", "Save"), (d, w) -> {
                    String provider = useFootballDataCb.isChecked()
                            ? AppConfig.PROVIDER_FOOTBALL_DATA
                            : AppConfig.PROVIDER_ESPN;
                    AppConfig.saveApiConfig(
                            this,
                            provider,
                            apiUrlEt.getText().toString(),
                            tokenEt.getText().toString(),
                            streamsUrlEt.getText().toString()
                    );
                    matchesRepo.clearCache();
                    Toast.makeText(this, t("تم حفظ إعدادات المصادر", "Sources saved"), Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton(t("إلغاء", "Cancel"), null)
                .show();
    }

    private void showQuickPlayDialog() {
        EditText et = new EditText(this);
        et.setSingleLine(true);
        et.setHint("https://example.com/live.m3u8");
        new AlertDialog.Builder(this)
                .setTitle(t("تشغيل رابط بث مباشر (HTTPS)", "Play Live Stream (HTTPS)"))
                .setView(et)
                .setPositiveButton(t("تشغيل", "Play"), (d, w) -> {
                    String u = et.getText().toString().trim();
                    if (u.startsWith("https://")) {
                        PlayerActivity.launch(this, t("بث مباشر", "Live Stream"),
                                Collections.singletonList(new StreamSource(t("رابط مباشر", "Direct URL"), u)));
                    } else {
                        Toast.makeText(this, t("أدخل رابط HTTPS صحيح", "Enter valid HTTPS URL"), Toast.LENGTH_LONG).show();
                    }
                })
                .setNegativeButton(t("إلغاء", "Cancel"), null)
                .show();
    }

    // ==================== UI HELPERS ====================
    private LinearLayout makeCard() {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(14), dp(14), dp(14), dp(14));
        GradientDrawable d = new GradientDrawable();
        d.setColor(CARD_NAVY);
        d.setCornerRadius(dp(16));
        d.setStroke(dp(1), BORDER_NAVY);
        card.setBackground(d);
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
        tv.setTextSize(15);
        tv.setTypeface(null, Typeface.BOLD);
        return tv;
    }

    private View makeStatPill(String label, String value, int valColor) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER);
        box.setPadding(dp(8), dp(10), dp(8), dp(10));
        box.setBackground(makeRoundedBg(CARD_INNER, 12));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        lp.setMargins(dp(4), 0, dp(4), 0);
        box.setLayoutParams(lp);

        TextView v = new TextView(this);
        v.setText(value);
        v.setTextColor(valColor);
        v.setTextSize(22);
        v.setTypeface(null, Typeface.BOLD);
        box.addView(v);

        TextView l = new TextView(this);
        l.setText(label);
        l.setTextColor(MUTED);
        l.setTextSize(11);
        box.addView(l);
        return box;
    }

    private View makeSwitchRow(String label, boolean initial, android.widget.CompoundButton.OnCheckedChangeListener listener) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(10), 0, dp(4));

        TextView tv = new TextView(this);
        tv.setText(label);
        tv.setTextColor(WHITE);
        tv.setTextSize(13);
        tv.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        row.addView(tv);

        Switch sw = new Switch(this);
        sw.setChecked(initial);
        sw.setOnCheckedChangeListener(listener);
        row.addView(sw);
        return row;
    }

    private EditText makeDialogInput(LinearLayout parent, String hint) {
        EditText et = new EditText(this);
        et.setHint(hint);
        et.setSingleLine(true);
        parent.addView(et);
        return et;
    }

    private Button makePrimaryButton(String text) {
        Button b = new Button(this);
        b.setText(text);
        b.setTextColor(BG_PRIMARY);
        b.setTextSize(13);
        b.setTypeface(null, Typeface.BOLD);
        b.setBackground(makeRoundedBg(GOLD, 12));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(46));
        lp.setMargins(0, dp(8), 0, 0);
        b.setLayoutParams(lp);
        return b;
    }

    private Button makeSecondaryButton(String text) {
        Button b = new Button(this);
        b.setText(text);
        b.setTextColor(WHITE);
        b.setTextSize(13);
        b.setBackground(makeRoundedBg(CARD_INNER, 12));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(44));
        lp.setMargins(0, dp(8), 0, 0);
        b.setLayoutParams(lp);
        return b;
    }

    private Button makeSmallBtn(String text, int bg, int fg) {
        Button b = new Button(this);
        b.setText(text);
        b.setTextColor(fg);
        b.setTextSize(12);
        b.setBackground(makeRoundedBg(bg, 10));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, dp(36));
        lp.setMargins(0, 0, dp(6), 0);
        b.setLayoutParams(lp);
        b.setPadding(dp(10), 0, dp(10), 0);
        return b;
    }

    private GradientDrawable makeRoundedBg(int color, int radiusDp) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(dp(radiusDp));
        return d;
    }

    private String formatTimeTripoli(long millis) {
        SimpleDateFormat sdf = new SimpleDateFormat("HH:mm:ss", Locale.US);
        sdf.setTimeZone(TimeZone.getTimeZone(AppConfig.TIMEZONE_ID));
        return sdf.format(new Date(millis));
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }
}