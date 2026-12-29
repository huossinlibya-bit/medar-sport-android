package com.medarsport.app.data;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Handler;
import android.os.Looper;
import android.util.LruCache;
import android.widget.ImageView;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.security.MessageDigest;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class ImageCacheManager {

    private static final int MAX_MEMORY_KB = (int) (Runtime.getRuntime().maxMemory() / 1024) / 8;
    private static final LruCache<String, Bitmap> MEMORY_CACHE = new LruCache<String, Bitmap>(MAX_MEMORY_KB) {
        @Override
        protected int sizeOf(String key, Bitmap value) {
            return value.getByteCount() / 1024;
        }
    };
    private static final ExecutorService EXECUTOR = Executors.newFixedThreadPool(3);
    private static final Handler MAIN_HANDLER = new Handler(Looper.getMainLooper());

    private ImageCacheManager() {}

    public static void loadLogo(Context context, String url, ImageView target, int fallbackResId) {
        target.setTag(url);
        if (url == null || url.trim().isEmpty() || !url.startsWith("https://")) {
            target.setImageResource(fallbackResId);
            return;
        }

        Bitmap cached = MEMORY_CACHE.get(url);
        if (cached != null) {
            target.setImageBitmap(cached);
            return;
        }

        target.setImageResource(fallbackResId);
        File diskDir = new File(context.getCacheDir(), "logos");
        if (!diskDir.exists()) diskDir.mkdirs();
        File diskFile = new File(diskDir, hashKey(url) + ".png");

        EXECUTOR.execute(() -> {
            Bitmap bmp = null;
            if (diskFile.exists()) {
                bmp = BitmapFactory.decodeFile(diskFile.getAbsolutePath());
            }
            if (bmp == null) {
                try {
                    HttpURLConnection conn = (HttpURLConnection) new URL(url).openConnection();
                    conn.setConnectTimeout(5000);
                    conn.setReadTimeout(5000);
                    if (conn.getResponseCode() == 200) {
                        try (InputStream is = conn.getInputStream()) {
                            Bitmap decoded = BitmapFactory.decodeStream(is);
                            if (decoded != null) {
                                bmp = scaleDown(decoded, 160);
                                try (FileOutputStream fos = new FileOutputStream(diskFile)) {
                                    bmp.compress(Bitmap.CompressFormat.PNG, 90, fos);
                                }
                            }
                        }
                    }
                } catch (Exception ignored) {
                }
            }
            if (bmp != null) {
                MEMORY_CACHE.put(url, bmp);
                final Bitmap finalBmp = bmp;
                MAIN_HANDLER.post(() -> {
                    if (url.equals(target.getTag())) {
                        target.setImageBitmap(finalBmp);
                    }
                });
            }
        });
    }

    public static void clearCache(Context context) {
        MEMORY_CACHE.evictAll();
        File diskDir = new File(context.getCacheDir(), "logos");
        if (diskDir.exists() && diskDir.isDirectory()) {
            File[] files = diskDir.listFiles();
            if (files != null) {
                for (File f : files) f.delete();
            }
        }
    }

    private static Bitmap scaleDown(Bitmap src, int maxPx) {
        int w = src.getWidth();
        int h = src.getHeight();
        if (w <= maxPx && h <= maxPx) return src;
        float ratio = Math.min((float) maxPx / w, (float) maxPx / h);
        return Bitmap.createScaledBitmap(src, Math.round(w * ratio), Math.round(h * ratio), true);
    }

    private static String hashKey(String url) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] bytes = md.digest(url.getBytes());
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < 12 && i < bytes.length; i++) {
                sb.append(String.format("%02x", bytes[i]));
            }
            return sb.toString();
        } catch (Exception e) {
            return String.valueOf(url.hashCode());
        }
    }
}
