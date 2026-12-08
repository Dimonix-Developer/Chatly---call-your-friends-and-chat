package com.dimonix.chatly;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Intent;
import android.os.Build;
import com.google.firebase.messaging.FirebaseMessagingService;
import com.google.firebase.messaging.RemoteMessage;
import java.util.Map;

public class ChatlyMessagingService extends FirebaseMessagingService {
    private static final String CHANNEL_ID = "chatly_messages";

    @Override public void onNewToken(String token) {
        super.onNewToken(token);
        PushNotifications.saveToken(token);
    }

    @Override public void onMessageReceived(RemoteMessage message) {
        super.onMessageReceived(message);
        Map<String, String> data = message.getData();
        String type = data.get("type");
        String title = message.getNotification() != null && message.getNotification().getTitle() != null
            ? message.getNotification().getTitle() : data.getOrDefault("title", "Chatly");
        String body = message.getNotification() != null && message.getNotification().getBody() != null
            ? message.getNotification().getBody() : data.getOrDefault("body", "Новое уведомление");

        Intent intent;
        if ("call".equals(type) && data.get("callId") != null) {
            intent = new Intent(this, CallActivity.class);
            intent.putExtra("outgoing", false);
            intent.putExtra("callId", data.get("callId"));
            intent.putExtra("chatId", data.get("chatId"));
            intent.putExtra("remoteUid", data.get("callerUid"));
            intent.putExtra("remoteName", data.get("callerName"));
            intent.putExtra("mediaType", data.getOrDefault("mediaType", "audio"));
        } else {
            intent = new Intent(this, MainActivity.class);
            intent.putExtra("chatId", data.get("chatId"));
        }
        intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        int requestCode = (int) (System.currentTimeMillis() & 0x7fffffff);
        PendingIntent pending = PendingIntent.getActivity(this, requestCode, intent,
            PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        NotificationManager manager = getSystemService(NotificationManager.class);
        if (manager == null) return;
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationChannel channel = new NotificationChannel(CHANNEL_ID, "Chatly", NotificationManager.IMPORTANCE_HIGH);
            channel.setDescription("Сообщения и входящие звонки Chatly");
            manager.createNotificationChannel(channel);
        }
        Notification.Builder builder = Build.VERSION.SDK_INT >= 26
            ? new Notification.Builder(this, CHANNEL_ID)
            : new Notification.Builder(this);
        Notification notification = builder
            .setSmallIcon(getApplicationInfo().icon)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(new Notification.BigTextStyle().bigText(body))
            .setAutoCancel(true)
            .setContentIntent(pending)
            .setDefaults(Notification.DEFAULT_ALL)
            .build();
        manager.notify(requestCode, notification);
    }
}