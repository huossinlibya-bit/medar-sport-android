package com.medarsport.app.player;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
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
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.OptIn;
import androidx.media3.common.C;
import androidx.media3.common.Format;
import androidx.media3.common.MediaItem;
import androidx.media3.common.PlaybackException;
import androidx.media3.common.Player;
import androidx.media3.common.TrackSelectionParameters;
import androidx.media3.common.Tracks;
import androidx.media3.common.util.UnstableApi;
import androidx.media3.exoplayer.DefaultLoadControl;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.ui.AspectRatioFrameLayout;
import androidx.media3.ui.PlayerView;

import com.medarsport.app.config.AppConfig;
import com.medarsport.app.model.AppSettings;
import com.medarsport.app.model.QualityOption;
import com.medarsport.app.model.StreamSource;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

@OptIn(markerClass = UnstableApi.class)
public class PlayerActivity extends Activity {

    public static final String EXTRA_TITLE = "extra_title";
    public static final String EXTRA_STREAM_NAMES = "extra_stream_names";
    public static final String EXTRA_STREAM_URLS = "extra_stream_urls";

    private static final int BG_OVERLAY = 0xCC101927;
    private static final int BTN_DARK = 0xFF152F45;
    private static final int GOLD = 0xFFFFC857;

    private ExoPlayer player;
    private PlayerView playerView;
    private ProgressBar loadingSpinner;
    private LinearLayout errorPanel;
    private TextView errorMessageTv;
    private TextView sourceBadgeTv;
    private Button qualityBtn;
    private Button playPauseBtn;
    private LinearLayout topBar;
    private LinearLayout bottomBar;
    private boolean controlsVisible = true;
    private final Handler uiHandler = new Handler(Looper.getMainLooper());
    private final Runnable hideControlsRunnable = () -> setControlsVisible(false);

    private String channelTitle;
    private final List<StreamSource> sources = new ArrayList<>();
    private int currentSourceIndex = 0;
    private int retryCountForCurrent = 0;
    private boolean userLockedQuality = false;
    private int lockedHeightPx = 0;
    private final List<Integer> availableHeights = new ArrayList<>();
    private int resizeModeIdx = 0;
    private boolean isFullscreen = false;
    private AppSettings settings;

    public static void launch(Context context, String title, List<StreamSource> streamSources) {
        Intent intent = new Intent(context, PlayerActivity.class);
        intent.putExtra(EXTRA_TITLE, title);
        ArrayList<String> names = new ArrayList<>();
        ArrayList<String> urls = new ArrayList<>();
        for (StreamSource s : streamSources) {
            if (s.url != null && s.url.trim().startsWith("https://")) {
                names.add(s.name != null ? s.name : "مصدر");
                urls.add(s.url.trim());
            }
        }
        intent.putStringArrayListExtra(EXTRA_STREAM_NAMES, names);
        intent.putStringArrayListExtra(EXTRA_STREAM_URLS, urls);
        context.startActivity(intent);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        settings = AppConfig.loadSettings(this);

        channelTitle = getIntent().getStringExtra(EXTRA_TITLE);
        if (channelTitle == null || channelTitle.isEmpty()) channelTitle = "البث المباشر";

        ArrayList<String> names = getIntent().getStringArrayListExtra(EXTRA_STREAM_NAMES);
        ArrayList<String> urls = getIntent().getStringArrayListExtra(EXTRA_STREAM_URLS);
        if (urls != null) {
            for (int i = 0; i < urls.size(); i++) {
                String n = (names != null && i < names.size()) ? names.get(i) : ("مصدر " + (i + 1));
                sources.add(new StreamSource(n, urls.get(i)));
            }
        }

        if (settings.defaultQuality != QualityOption.AUTO) {
            userLockedQuality = true;
            lockedHeightPx = settings.defaultQuality.heightPx;
        }
        if (settings.defaultFullscreen) {
            applyFullscreen(true);
        }

        buildUi();
        if (sources.isEmpty()) {
            showErrorState("لا يوجد رابط بث HTTPS صالح للتشغيل.");
        } else {
            initPlayerAndPlay();
        }
    }

    private void buildUi() {
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Color.BLACK);

        playerView = new PlayerView(this);
        playerView.setLayoutParams(new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        playerView.setUseController(false);
        playerView.setOnClickListener(v -> toggleControls());
        root.addView(playerView);

        loadingSpinner = new ProgressBar(this);
        root.addView(loadingSpinner, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER));

        // Top Control Bar
        topBar = new LinearLayout(this);
        topBar.setOrientation(LinearLayout.HORIZONTAL);
        topBar.setGravity(Gravity.CENTER_VERTICAL);
        topBar.setBackgroundColor(BG_OVERLAY);
        topBar.setPadding(dp(10), dp(10), dp(10), dp(10));
        topBar.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);

        Button backBtn = makeControlBtn("رجوع", BTN_DARK, Color.WHITE);
        backBtn.setOnClickListener(v -> finish());
        topBar.addView(backBtn);

        LinearLayout titleCol = new LinearLayout(this);
        titleCol.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams tLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        tLp.setMargins(dp(8), 0, dp(8), 0);
        titleCol.setLayoutParams(tLp);

        TextView titleTv = new TextView(this);
        titleTv.setText(channelTitle);
        titleTv.setTextColor(GOLD);
        titleTv.setTextSize(15);
        titleTv.setTypeface(null, Typeface.BOLD);
        titleTv.setSingleLine(true);
        titleTv.setEllipsize(TextUtils.TruncateAt.END);
        titleCol.addView(titleTv);

        sourceBadgeTv = new TextView(this);
        sourceBadgeTv.setTextColor(0xFFCBD5E1);
        sourceBadgeTv.setTextSize(11);
        sourceBadgeTv.setSingleLine(true);
        titleCol.addView(sourceBadgeTv);
        topBar.addView(titleCol);

        qualityBtn = makeControlBtn(userLockedQuality ? lockedHeightPx + "p" : "AUTO", BTN_DARK, GOLD);
        qualityBtn.setOnClickListener(v -> {
            scheduleAutoHide();
            showQualityDialog();
        });
        topBar.addView(qualityBtn);

        Button sourceBtn = makeControlBtn("المصدر", BTN_DARK, Color.WHITE);
        sourceBtn.setOnClickListener(v -> {
            scheduleAutoHide();
            showSourcePickerDialog();
        });
        topBar.addView(sourceBtn);

        Button rotateBtn = makeControlBtn("تدوير", BTN_DARK, Color.WHITE);
        rotateBtn.setOnClickListener(v -> {
            scheduleAutoHide();
            toggleOrientationAndFullscreen();
        });
        topBar.addView(rotateBtn);

        root.addView(topBar, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP));

        // Bottom Extra Controls Bar (Play/Pause, Volume, Aspect, Edit URL)
        bottomBar = new LinearLayout(this);
        bottomBar.setOrientation(LinearLayout.HORIZONTAL);
        bottomBar.setGravity(Gravity.CENTER_VERTICAL);
        bottomBar.setBackgroundColor(BG_OVERLAY);
        bottomBar.setPadding(dp(10), dp(6), dp(10), dp(8));
        bottomBar.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);

        playPauseBtn = makeControlBtn("إيقاف", GOLD, 0xFF101927);
        playPauseBtn.setOnClickListener(v -> {
            scheduleAutoHide();
            if (player == null) return;
            if (player.isPlaying()) {
                player.pause();
                playPauseBtn.setText("تشغيل");
            } else {
                player.play();
                playPauseBtn.setText("إيقاف");
            }
        });
        bottomBar.addView(playPauseBtn);

        TextView volLabel = new TextView(this);
        volLabel.setText("الصوت");
        volLabel.setTextColor(Color.WHITE);
        volLabel.setTextSize(12);
        volLabel.setPadding(dp(6), 0, dp(4), 0);
        bottomBar.addView(volLabel);

        SeekBar volSeek = new SeekBar(this);
        volSeek.setMax(100);
        volSeek.setProgress(100);
        LinearLayout.LayoutParams sLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        volSeek.setLayoutParams(sLp);
        volSeek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (player != null && fromUser) {
                    player.setVolume(progress / 100f);
                    scheduleAutoHide();
                }
            }
            @Override public void onStartTrackingTouch(SeekBar seekBar) {}
            @Override public void onStopTrackingTouch(SeekBar seekBar) {}
        });
        bottomBar.addView(volSeek);

        Button aspectBtn = makeControlBtn("الأبعاد", BTN_DARK, Color.WHITE);
        aspectBtn.setOnClickListener(v -> {
            scheduleAutoHide();
            resizeModeIdx = (resizeModeIdx + 1) % 3;
            int mode = resizeModeIdx == 0 ? AspectRatioFrameLayout.RESIZE_MODE_FIT
                    : (resizeModeIndexMode(resizeModeIdx));
            playerView.setResizeMode(mode);
        });
        bottomBar.addView(aspectBtn);

        Button editBtn = makeControlBtn("تحرير", BTN_DARK, GOLD);
        editBtn.setOnClickListener(v -> {
            scheduleAutoHide();
            showEditUrlDialog();
        });
        bottomBar.addView(editBtn);

        root.addView(bottomBar, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM));

        scheduleAutoHide();

        // Error Overlay
        errorPanel = new LinearLayout(this);
        errorPanel.setOrientation(LinearLayout.VERTICAL);
        errorPanel.setGravity(Gravity.CENTER);
        errorPanel.setBackgroundColor(0xE6101927);
        errorPanel.setPadding(dp(24), dp(24), dp(24), dp(24));
        errorPanel.setVisibility(View.GONE);

        errorMessageTv = new TextView(this);
        errorMessageTv.setTextColor(Color.WHITE);
        errorMessageTv.setTextSize(15);
        errorMessageTv.setGravity(Gravity.CENTER);
        errorPanel.addView(errorMessageTv);

        LinearLayout errBtns = new LinearLayout(this);
        errBtns.setOrientation(LinearLayout.HORIZONTAL);
        errBtns.setGravity(Gravity.CENTER);
        errBtns.setPadding(0, dp(16), 0, 0);

        Button retryBtn = makeControlBtn("إعادة المحاولة", GOLD, 0xFF101927);
        retryBtn.setOnClickListener(v -> {
            errorPanel.setVisibility(View.GONE);
            retryCountForCurrent = 0;
            playCurrentSource();
        });
        errBtns.addView(retryBtn);

        Button changeUrlBtn = makeControlBtn("تعديل الرابط", BTN_DARK, Color.WHITE);
        changeUrlBtn.setOnClickListener(v -> showEditUrlDialog());
        errBtns.addView(changeUrlBtn);

        errorPanel.addView(errBtns);
        root.addView(errorPanel, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        setContentView(root);
    }

    private void initPlayerAndPlay() {
        releasePlayer();
        DefaultLoadControl loadControl = new DefaultLoadControl.Builder()
                .setBufferDurationsMs(15000, 50000, 2500, 5000)
                .build();

        player = new ExoPlayer.Builder(this)
                .setLoadControl(loadControl)
                .build();

        playerView.setPlayer(player);
        applyLockedQualityToPlayer();

        player.addListener(new Player.Listener() {
            @Override
            public void onPlaybackStateChanged(int playbackState) {
                if (playbackState == Player.STATE_BUFFERING) {
                    loadingSpinner.setVisibility(View.VISIBLE);
                } else {
                    loadingSpinner.setVisibility(View.GONE);
                }
                if (playbackState == Player.STATE_READY) {
                    errorPanel.setVisibility(View.GONE);
                    playPauseBtn.setText(player.isPlaying() ? "إيقاف" : "تشغيل");
                }
            }

            @Override
            public void onTracksChanged(Tracks tracks) {
                extractAvailableHeights(tracks);
            }

            @Override
            public void onPlayerError(PlaybackException error) {
                loadingSpinner.setVisibility(View.GONE);
                handlePlaybackFailure(error);
            }
        });

        playCurrentSource();
    }

    private void playCurrentSource() {
        if (player == null || currentSourceIndex >= sources.size()) return;
        StreamSource src = sources.get(currentSourceIndex);
        sourceBadgeTv.setText(src.name + " (" + (currentSourceIndex + 1) + "/" + sources.size() + ")");
        errorPanel.setVisibility(View.GONE);
        loadingSpinner.setVisibility(View.VISIBLE);

        MediaItem item = MediaItem.fromUri(src.url);
        player.setMediaItem(item);
        player.prepare();
        player.setPlayWhenReady(settings.autoPlay);
        playPauseBtn.setText(settings.autoPlay ? "إيقاف" : "تشغيل");
    }

    private void handlePlaybackFailure(PlaybackException error) {
        if (retryCountForCurrent < 1) {
            retryCountForCurrent++;
            Toast.makeText(this, "إعادة محاولة الاتصال بالمصدر الحالي...", Toast.LENGTH_SHORT).show();
            playCurrentSource();
            return;
        }
        if (currentSourceIndex + 1 < sources.size()) {
            currentSourceIndex++;
            retryCountForCurrent = 0;
            StreamSource next = sources.get(currentSourceIndex);
            Toast.makeText(this, "تعذر المصدر السابق — الانتقال إلى: " + next.name, Toast.LENGTH_LONG).show();
            playCurrentSource();
            return;
        }
        showErrorState("تعذر تشغيل البث: قد يكون الرابط منتهي الصلاحية أو الخادم غير متاح.\n("
                + error.getErrorCodeName() + ")");
    }

    private void showErrorState(String msg) {
        errorMessageTv.setText(msg);
        errorPanel.setVisibility(View.VISIBLE);
        loadingSpinner.setVisibility(View.GONE);
    }

    private void extractAvailableHeights(Tracks tracks) {
        Set<Integer> heights = new LinkedHashSet<>();
        for (Tracks.Group group : tracks.getGroups()) {
            if (group.getType() == C.TRACK_TYPE_VIDEO) {
                for (int i = 0; i < group.length; i++) {
                    Format fmt = group.getTrackFormat(i);
                    if (fmt.height > 0) {
                        heights.add(fmt.height);
                    }
                }
            }
        }
        availableHeights.clear();
        availableHeights.addAll(heights);
        Collections.sort(availableHeights);
    }

    private void showQualityDialog() {
        List<String> labels = new ArrayList<>();
        final List<Integer> heightValues = new ArrayList<>();

        labels.add("تلقائي AUTO" + (!userLockedQuality ? " ✓" : ""));
        heightValues.add(0);

        for (int h : availableHeights) {
            String suffix = (h == 720) ? " HD" : (h == 1080 ? " Full HD" : (h >= 2160 ? " 4K" : ""));
            String mark = (userLockedQuality && lockedHeightPx == h) ? " ✓" : "";
            labels.add(h + "p" + suffix + mark);
            heightValues.add(h);
        }

        if (availableHeights.isEmpty()) {
            labels.add("لا توجد جودات متعددة في هذا المصدر");
            heightValues.add(-1);
        }

        new AlertDialog.Builder(this)
                .setTitle("اختيار جودة الفيديو")
                .setItems(labels.toArray(new String[0]), (d, which) -> {
                    int chosen = heightValues.get(which);
                    if (chosen < 0) return;
                    if (chosen == 0) {
                        userLockedQuality = false;
                        lockedHeightPx = 0;
                        qualityBtn.setText("AUTO");
                    } else {
                        userLockedQuality = true;
                        lockedHeightPx = chosen;
                        qualityBtn.setText(chosen + "p");
                    }
                    applyLockedQualityToPlayer();
                })
                .setNegativeButton("إغلاق", null)
                .show();
    }

    private void applyLockedQualityToPlayer() {
        if (player == null) return;
        TrackSelectionParameters.Builder builder = player.getTrackSelectionParameters().buildUpon();
        if (!userLockedQuality || lockedHeightPx <= 0) {
            builder.clearVideoSizeConstraints();
        } else {
            builder.setMinVideoSize(0, lockedHeightPx);
            builder.setMaxVideoSize(Integer.MAX_VALUE, lockedHeightPx);
        }
        player.setTrackSelectionParameters(builder.build());
    }

    private void showSourcePickerDialog() {
        if (sources.isEmpty()) return;
        String[] labels = new String[sources.size()];
        for (int i = 0; i < sources.size(); i++) {
            labels[i] = sources.get(i).name + (i == currentSourceIndex ? " ✓" : "");
        }
        new AlertDialog.Builder(this)
                .setTitle("اختر مصدر البث")
                .setItems(labels, (d, which) -> {
                    currentSourceIndex = which;
                    retryCountForCurrent = 0;
                    playCurrentSource();
                })
                .setNegativeButton("إلغاء", null)
                .show();
    }

    private void showEditUrlDialog() {
        EditText et = new EditText(this);
        et.setSingleLine(true);
        et.setHint("https://example.com/stream.m3u8");
        if (!sources.isEmpty() && currentSourceIndex < sources.size()) {
            et.setText(sources.get(currentSourceIndex).url);
        }
        new AlertDialog.Builder(this)
                .setTitle("تحرير أو إضافة رابط بث (HTTPS)")
                .setView(et)
                .setPositiveButton("تشغيل", (d, w) -> {
                    String newUrl = et.getText().toString().trim();
                    if (!newUrl.startsWith("https://")) {
                        Toast.makeText(this, "يجب أن يبدأ الرابط بـ https://", Toast.LENGTH_LONG).show();
                        return;
                    }
                    sources.add(0, new StreamSource("رابط مخصص", newUrl));
                    currentSourceIndex = 0;
                    retryCountForCurrent = 0;
                    if (player == null) {
                        initPlayerAndPlay();
                    } else {
                        playCurrentSource();
                    }
                })
                .setNegativeButton("إلغاء", null)
                .show();
    }

    private void toggleOrientationAndFullscreen() {
        int current = getResources().getConfiguration().orientation;
        if (current == Configuration.ORIENTATION_LANDSCAPE) {
            setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_PORTRAIT);
            applyFullscreen(false);
        } else {
            setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE);
            applyFullscreen(true);
        }
    }

    private void applyFullscreen(boolean full) {
        isFullscreen = full;
        if (full) {
            getWindow().addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN);
        } else {
            getWindow().clearFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN);
        }
    }

    private void releasePlayer() {
        if (player != null) {
            player.release();
            player = null;
        }
    }

    private void toggleControls() {
        setControlsVisible(!controlsVisible);
        if (controlsVisible) {
            scheduleAutoHide();
        }
    }

    private void setControlsVisible(boolean visible) {
        controlsVisible = visible;
        int vis = visible ? View.VISIBLE : View.GONE;
        if (topBar != null) topBar.setVisibility(vis);
        if (bottomBar != null) bottomBar.setVisibility(vis);
    }

    private void scheduleAutoHide() {
        uiHandler.removeCallbacks(hideControlsRunnable);
        uiHandler.postDelayed(hideControlsRunnable, 3500);
    }

    private int resizeModeIndexMode(int idx) {
        return idx == 1 ? AspectRatioFrameLayout.RESIZE_MODE_FILL : AspectRatioFrameLayout.RESIZE_MODE_ZOOM;
    }

    @Override
    protected void onStop() {
        super.onStop();
        uiHandler.removeCallbacks(hideControlsRunnable);
        if (player != null) {
            player.pause();
        }
    }

    @Override
    protected void onDestroy() {
        uiHandler.removeCallbacksAndMessages(null);
        releasePlayer();
        super.onDestroy();
    }

    private Button makeControlBtn(String text, int bg, int fg) {
        Button b = new Button(this);
        b.setText(text);
        b.setTextColor(fg);
        b.setTextSize(12);
        GradientDrawable d = new GradientDrawable();
        d.setColor(bg);
        d.setCornerRadius(dp(10));
        b.setBackground(d);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, dp(36));
        lp.setMargins(dp(3), 0, dp(3), 0);
        b.setLayoutParams(lp);
        b.setPadding(dp(10), 0, dp(10), 0);
        return b;
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }
}
