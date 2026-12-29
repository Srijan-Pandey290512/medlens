package com.medlens.app;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;

import org.json.JSONObject;

import java.util.Calendar;
import java.util.Map;

public class ReminderScheduler {

    private static final String PREFS = "medlens_pill_reminders";

    public static void schedule(Context ctx, String key, String title, String body, int hour, int minute) {
        try {
            JSONObject obj = new JSONObject();
            obj.put("type", "daily");
            obj.put("title", title);
            obj.put("body", body);
            obj.put("hour", hour);
            obj.put("minute", minute);
            SharedPreferences sp = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
            sp.edit().putString(key, obj.toString()).apply();
            setNextAlarm(ctx, key, title, body, hour, minute, false);
        } catch (Throwable ignored) {}
    }

    public static void scheduleOneShot(Context ctx, String key, String title, String body, long triggerAtMillis) {
        try {
            if (triggerAtMillis <= System.currentTimeMillis()) {
                return;
            }
            JSONObject obj = new JSONObject();
            obj.put("type", "oneshot");
            obj.put("title", title);
            obj.put("body", body);
            obj.put("triggerAt", triggerAtMillis);
            SharedPreferences sp = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
            sp.edit().putString(key, obj.toString()).apply();
            setOneShotAlarm(ctx, key, title, body, triggerAtMillis);
        } catch (Throwable ignored) {}
    }

    public static void setNextAlarm(Context ctx, String key, String title, String body, int hour, int minute, boolean forceTomorrow) {
        try {
            AlarmManager am = (AlarmManager) ctx.getSystemService(Context.ALARM_SERVICE);
            if (am == null) return;

            Calendar cal = Calendar.getInstance();
            cal.set(Calendar.HOUR_OF_DAY, hour);
            cal.set(Calendar.MINUTE, minute);
            cal.set(Calendar.SECOND, 0);
            cal.set(Calendar.MILLISECOND, 0);
            if (forceTomorrow || cal.getTimeInMillis() <= System.currentTimeMillis() + 5000L) {
                cal.add(Calendar.DAY_OF_YEAR, 1);
            }

            PendingIntent pi = buildPendingIntent(ctx, key, "daily", title, body, hour, minute);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, cal.getTimeInMillis(), pi);
            } else {
                am.set(AlarmManager.RTC_WAKEUP, cal.getTimeInMillis(), pi);
            }
        } catch (Throwable ignored) {}
    }

    public static void setOneShotAlarm(Context ctx, String key, String title, String body, long triggerAtMillis) {
        try {
            AlarmManager am = (AlarmManager) ctx.getSystemService(Context.ALARM_SERVICE);
            if (am == null) return;

            PendingIntent pi = buildPendingIntent(ctx, key, "oneshot", title, body, 9, 0);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pi);
            } else {
                am.set(AlarmManager.RTC_WAKEUP, triggerAtMillis, pi);
            }
        } catch (Throwable ignored) {}
    }

    public static void removeStored(Context ctx, String key) {
        try {
            SharedPreferences sp = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
            sp.edit().remove(key).apply();
        } catch (Throwable ignored) {}
    }

    public static void cancel(Context ctx, String key) {
        try {
            removeStored(ctx, key);
            AlarmManager am = (AlarmManager) ctx.getSystemService(Context.ALARM_SERVICE);
            if (am != null) {
                PendingIntent pi = buildPendingIntent(ctx, key, "daily", "", "", 8, 0);
                am.cancel(pi);
                pi.cancel();
            }
        } catch (Throwable ignored) {}
    }

    public static void rescheduleAll(Context ctx) {
        try {
            SharedPreferences sp = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
            Map<String, ?> all = sp.getAll();
            long now = System.currentTimeMillis();
            for (Map.Entry<String, ?> entry : all.entrySet()) {
                if (!(entry.getValue() instanceof String)) continue;
                try {
                    JSONObject obj = new JSONObject((String) entry.getValue());
                    String type = obj.optString("type", "daily");
                    String title = obj.optString("title", "MedLens Reminder");
                    String body = obj.optString("body", "Check your scheduled medicine");
                    if ("oneshot".equals(type)) {
                        long triggerAt = obj.optLong("triggerAt", 0L);
                        if (triggerAt > now) {
                            setOneShotAlarm(ctx, entry.getKey(), title, body, triggerAt);
                        } else {
                            sp.edit().remove(entry.getKey()).apply();
                        }
                    } else {
                        setNextAlarm(ctx, entry.getKey(), title, body, obj.optInt("hour", 8), obj.optInt("minute", 0), false);
                    }
                } catch (Throwable ignored) {}
            }
        } catch (Throwable ignored) {}
    }

    private static PendingIntent buildPendingIntent(Context ctx, String key, String type, String title, String body, int hour, int minute) {
        Intent intent = new Intent(ctx, ReminderReceiver.class);
        intent.setAction("com.medlens.app.ACTION_REMINDER_" + key);
        intent.putExtra("key", key);
        intent.putExtra("type", type);
        intent.putExtra("title", title);
        intent.putExtra("body", body);
        intent.putExtra("hour", hour);
        intent.putExtra("minute", minute);
        int reqCode = Math.abs(key.hashCode());
        int flags = PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE;
        return PendingIntent.getBroadcast(ctx, reqCode, intent, flags);
    }
}
