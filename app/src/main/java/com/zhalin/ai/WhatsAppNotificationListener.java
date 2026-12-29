package com.zhalin.ai;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;
import android.os.Build;
import android.content.Context;
import android.content.SharedPreferences;

public class WhatsAppNotificationListener extends NotificationListenerService {
    private static final String CHANNEL = "zhalin_alerts";

    @Override public void onNotificationPosted(StatusBarNotification sbn) {
        if (!"com.whatsapp".equals(sbn.getPackageName())) return;
        SharedPreferences prefs = getSharedPreferences("zhalin", Context.MODE_PRIVATE);
        String keyword = prefs.getString("keyword", "").trim();
        if (keyword.isEmpty()) return;
        Notification n = sbn.getNotification();
        if (n == null || n.extras == null) return;
        CharSequence title = n.extras.getCharSequence(Notification.EXTRA_TITLE);
        CharSequence body = n.extras.getCharSequence(Notification.EXTRA_TEXT);
        String text = (title == null ? "" : title.toString()) + " " + (body == null ? "" : body.toString());
        if (!text.toLowerCase().contains(keyword.toLowerCase())) return;

        NotificationManager manager = getSystemService(NotificationManager.class);
        if (manager == null) return;
        if (Build.VERSION.SDK_INT >= 26) {
            manager.createNotificationChannel(new NotificationChannel(CHANNEL, "Peringatan ZHALIN", NotificationManager.IMPORTANCE_HIGH));
        }
        Notification.Builder builder = Build.VERSION.SDK_INT >= 26
            ? new Notification.Builder(this, CHANNEL) : new Notification.Builder(this);
        builder.setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("ZHALIN: kata kunci ditemukan")
            .setContentText("Kata kunci '" + keyword + "' muncul dalam notifikasi WhatsApp.")
            .setAutoCancel(true);
        manager.notify(1001, builder.build());
    }
}