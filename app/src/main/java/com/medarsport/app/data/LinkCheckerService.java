package com.medarsport.app.data;

import com.medarsport.app.model.LinkCheckResult;
import com.medarsport.app.model.LinkStatus;

import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

public final class LinkCheckerService {

    private LinkCheckerService() {}

    public static LinkCheckResult checkStreamUrl(String rawUrl) {
        LinkCheckResult res = new LinkCheckResult();
        res.url = rawUrl == null ? "" : rawUrl.trim();
        res.contentType = "UNKNOWN";

        if (res.url.isEmpty() || !res.url.startsWith("https://")) {
            res.status = LinkStatus.UNAVAILABLE;
            res.details = "صيغة الرابط غير صحيحة: يجب أن يبدأ الرابط بـ https://";
            return res;
        }

        try {
            new URL(res.url).toURI();
        } catch (Exception e) {
            res.status = LinkStatus.UNAVAILABLE;
            res.details = "صيغة الرابط غير صالحة.";
            return res;
        }

        long start = System.currentTimeMillis();
        HttpURLConnection conn = null;
        try {
            conn = (HttpURLConnection) new URL(res.url).openConnection();
            conn.setInstanceFollowRedirects(true);
            conn.setConnectTimeout(7000);
            conn.setReadTimeout(7000);
            conn.setRequestMethod("GET");
            conn.setRequestProperty("Range", "bytes=0-2047");
            conn.setRequestProperty("User-Agent", "MedarSport/2.0 (Android)");

            int code = conn.getResponseCode();
            long latency = System.currentTimeMillis() - start;
            res.latencyMs = latency;

            if (code == 401 || code == 403) {
                res.status = LinkStatus.AUTH_REQUIRED;
                res.details = "الخادم أعاد رمز " + code + " — الرابط يحتاج إلى تسجيل دخول أو تصريح خاص.";
                return res;
            }
            if (code == 404 || code >= 500) {
                res.status = LinkStatus.UNAVAILABLE;
                res.details = "الرابط غير متاح (HTTP " + code + ").";
                return res;
            }
            if (code != 200 && code != 206) {
                res.status = LinkStatus.UNVERIFIABLE;
                res.details = "استجابة غير متوقعة من الخادم (HTTP " + code + ").";
                return res;
            }

            String headerType = conn.getContentType();
            String lowerType = headerType == null ? "" : headerType.toLowerCase(Locale.US);

            // Read first 2KB to verify actual playlist/media signature (do not trust HTTP 200 alone)
            byte[] buf = new byte[2048];
            int totalRead = 0;
            try (InputStream is = conn.getInputStream()) {
                int r;
                while (totalRead < buf.length && (r = is.read(buf, totalRead, buf.length - totalRead)) != -1) {
                    totalRead += r;
                }
            }
            String sample = new String(buf, 0, totalRead, StandardCharsets.UTF_8).trim();
            String lowerUrl = res.url.toLowerCase(Locale.US);

            if (sample.startsWith("#EXTM3U") || lowerType.contains("mpegurl") || lowerUrl.contains(".m3u8")) {
                res.contentType = "HLS (.m3u8)";
                if (!sample.startsWith("#EXTM3U")) {
                    res.status = LinkStatus.UNVERIFIABLE;
                    res.details = "الخادم أعاد HTTP " + code + " لكن المحتوى لا يبدأ بـ #EXTM3U.";
                    return res;
                }
            } else if (sample.contains("<MPD") || lowerType.contains("dash+xml") || lowerUrl.contains(".mpd")) {
                res.contentType = "MPEG-DASH (.mpd)";
                if (!sample.contains("<MPD")) {
                    res.status = LinkStatus.UNVERIFIABLE;
                    res.details = "الخادم أعاد HTTP " + code + " لكن ملف MPD غير صالح.";
                    return res;
                }
            } else if (lowerType.contains("video/mp4") || sample.contains("ftyp") || lowerUrl.contains(".mp4")) {
                res.contentType = "MP4";
            } else if (sample.startsWith("<!DOCTYPE") || sample.startsWith("<html") || lowerType.contains("text/html")) {
                res.contentType = "HTML (ليس فيديو)";
                res.status = LinkStatus.UNAVAILABLE;
                res.details = "الرابط يعرض صفحة ويب HTML وليس ملف بث فيديو مباشر.";
                return res;
            } else {
                res.contentType = headerType != null ? headerType : "غير محدد";
                res.status = LinkStatus.UNVERIFIABLE;
                res.details = "استجاب الخادم (HTTP " + code + ") لكن تعذر تأكيد نوع البث من الترويسة.";
                return res;
            }

            if (latency > 1800) {
                res.status = LinkStatus.SLOW;
                res.details = "الرابط متاح (" + res.contentType + ") لكن زمن الاستجابة بطيء (" + latency + " مللي ثانية).";
            } else {
                res.status = LinkStatus.AVAILABLE;
                res.details = "الرابط متاح وجاهز للتشغيل (" + res.contentType + ") • " + latency + " مللي ثانية.";
            }
            return res;
        } catch (Exception e) {
            res.latencyMs = System.currentTimeMillis() - start;
            res.status = LinkStatus.UNAVAILABLE;
            res.details = "تعذر الاتصال بالخادم: " + (e.getMessage() != null ? e.getMessage() : "خطأ شبكة");
            return res;
        } finally {
            if (conn != null) conn.disconnect();
        }
    }
}
