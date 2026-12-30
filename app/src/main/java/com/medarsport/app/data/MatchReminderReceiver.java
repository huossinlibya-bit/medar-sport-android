package com.medarsport.app.data;

import android.app.AlarmManager;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

import com.medarsport.app.MainActivity;

public class MatchReminderReceiver extends BroadcastReceiver {

    private static final String CHANNEL_ID = "medar_match_reminders";

    @Override
    public void onReceive(Context context, Intent intent) {
        String title = intent.getStringExtra("match_title");
        String time = intent.getStringExtra("match_time");
        if (title == null) title = "مباراة قادمة";
        if (time == null) time = "";

        NotificationManager nm = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) return;

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel ch = new NotificationChannel(
                    CHANNEL_ID, "تذكيرات المباريات", NotificationManager.IMPORTANCE_HIGH);
            nm.createNotificationChannel(ch);
        }

        Intent openIntent = new Intent(context, MainActivity.class);
        PendingIntent pi = PendingIntent.getActivity(
                context, 0, openIntent, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        android.app.Notification.Builder builder = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                ? new android.app.Notification.Builder(context, CHANNEL_ID)
                : new android.app.Notification.Builder(context);

        builder.setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
                .setContentTitle("تذكير مباراة • MEDAR SPORT")
                .setContentText("تبدأ خلال 15 دقيقة: " + title + (time.isEmpty() ? "" : " (" + time + ")"))
                .setAutoCancel(true)
                .setContentIntent(pi);

        nm.notify(title.hashCode(), builder.build());
    }

    public static boolean schedule15MinReminder(Context context, String matchId, String title, String timeStr, long kickoffMillis) {
        long triggerAt = kickoffMillis - (15 * 60 * 1000L);
        long now = System.currentTimeMillis();
        if (triggerAt <= now) {
            return false;
        }
        AlarmManager am = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        if (am == null) return false;

        Intent i = new Intent(context, MatchReminderReceiver.class);
        i.putExtra("match_title", title);
        i.putExtra("match_time", timeStr);
        PendingIntent pi = PendingIntent.getBroadcast(
                context,
                matchId.hashCode(),
                i,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );
        am.set(AlarmManager.RTC_WAKEUP, triggerAt, pi);
        return true;
    }
}
