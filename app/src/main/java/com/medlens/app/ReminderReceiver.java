package com.medlens.app;

import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

import androidx.core.app.NotificationCompat;

public class ReminderReceiver extends BroadcastReceiver {

    private static final String CHANNEL_PILLS = "medlens_pill_reminders";
    private static final String CHANNEL_EXPIRY = "medlens_expiry_alerts";

    @Override
    public void onReceive(Context context, Intent intent) {
        try {
            String key = intent.getStringExtra("key");
            String type = intent.getStringExtra("type");
            String title = intent.getStringExtra("title");
            String body = intent.getStringExtra("body");
            int hour = intent.getIntExtra("hour", 8);
            int minute = intent.getIntExtra("minute", 0);
            boolean isExpiry = "oneshot".equals(type);

            if (title == null || title.isEmpty()) {
                title = isExpiry ? "MedLens Expiry Alert" : "MedLens Medicine Reminder";
            }
            if (body == null || body.isEmpty()) {
                body = isExpiry ? "Check your medicine expiry date before consuming." : "Time to take your scheduled medicine.";
            }

            String channelId = isExpiry ? CHANNEL_EXPIRY : CHANNEL_PILLS;
            NotificationManager nm = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm != null) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    NotificationChannel ch = new NotificationChannel(
                            channelId,
                            isExpiry ? "Medicine Expiry Alerts" : "Medicine Reminders",
                            NotificationManager.IMPORTANCE_HIGH
                    );
                    ch.setDescription(isExpiry
                            ? "Proactive alerts when recorded medicines are expiring or expired"
                            : "Daily offline pill reminders from MedLens");
                    ch.enableVibration(true);
                    nm.createNotificationChannel(ch);
                }

                Intent openIntent = new Intent(context, MainActivity.class);
                openIntent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
                PendingIntent contentPi = PendingIntent.getActivity(
                        context,
                        Math.abs((key != null ? key : title).hashCode()),
                        openIntent,
                        PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
                );

                NotificationCompat.Builder builder = new NotificationCompat.Builder(context, channelId)
                        .setSmallIcon(R.mipmap.ic_launcher)
                        .setContentTitle(title)
                        .setContentText(body)
                        .setStyle(new NotificationCompat.BigTextStyle().bigText(body))
                        .setPriority(NotificationCompat.PRIORITY_HIGH)
                        .setAutoCancel(true)
                        .setContentIntent(contentPi);

                nm.notify(Math.abs((key != null ? key : title).hashCode()), builder.build());
            }

            if (key != null && !key.isEmpty()) {
                if (isExpiry) {
                    ReminderScheduler.removeStored(context, key);
                } else {
                    ReminderScheduler.setNextAlarm(context, key, title, body, hour, minute, true);
                }
            }
        } catch (Throwable ignored) {}
    }
}
