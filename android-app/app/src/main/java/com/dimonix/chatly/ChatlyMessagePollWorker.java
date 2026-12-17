package com.dimonix.chatly;

import android.Manifest;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.Build;

import androidx.work.Constraints;
import androidx.work.ExistingPeriodicWorkPolicy;
import androidx.work.NetworkType;
import androidx.work.PeriodicWorkRequest;
import androidx.work.WorkManager;
import androidx.work.Worker;
import androidx.work.WorkerParameters;

import com.google.android.gms.tasks.Tasks;
import com.google.firebase.Timestamp;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.Query;

import java.util.Date;
import java.util.List;
import java.util.concurrent.TimeUnit;

public final class ChatlyMessagePollWorker extends Worker {
    private static final String WORK_NAME = "chatly-message-poll";
    private static final String CHANNEL_ID = "chatly_background_messages";
    private static final String PREFS = "chatly_message_poll_state";

    public ChatlyMessagePollWorker(Context context, WorkerParameters params) {
        super(context, params);
    }

    public static void schedule(Context context) {
        Constraints constraints = new Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build();
        PeriodicWorkRequest request = new PeriodicWorkRequest.Builder(
            ChatlyMessagePollWorker.class, 15, TimeUnit.MINUTES)
            .setConstraints(constraints)
            .build();
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            WORK_NAME, ExistingPeriodicWorkPolicy.UPDATE, request);
    }

    @Override public Result doWork() {
        try {
            if (FirebaseAuth.getInstance().getCurrentUser() == null) return Result.success();
            String myUid = FirebaseAuth.getInstance().getUid();
            FirebaseFirestore db = FirebaseFirestore.getInstance();
            SharedPreferences prefs = getApplicationContext()
                .getSharedPreferences(PREFS, Context.MODE_PRIVATE);

            List<DocumentSnapshot> chatDocuments = Tasks.await(
                db.collection("chats").whereArrayContains("members", myUid).get()).getDocuments();

            for (DocumentSnapshot chat : chatDocuments) {
                if (isStopped()) return Result.retry();
                String chatId = chat.getId();
                String cursorKey = "cursor_" + chatId;
                long cursor = prefs.getLong(cursorKey, System.currentTimeMillis() - 20 * 60 * 1000L);

                List<DocumentSnapshot> messages = Tasks.await(db.collection("chats").document(chatId)
                    .collection("messages")
                    .whereGreaterThan("createdAt", new Timestamp(new Date(cursor)))
                    .orderBy("createdAt", Query.Direction.ASCENDING)
                    .limit(50).get()).getDocuments();

                if (messages.isEmpty()) continue;

                String otherUid = null;
                Object rawMembers = chat.get("members");
                if (rawMembers instanceof List<?>) {
                    for (Object member : (List<?>) rawMembers) {
                        if (member instanceof String && !myUid.equals(member)) {
                            otherUid = (String) member;
                            break;
                        }
                    }
                }

                String senderName = "Новое сообщение";
                if (otherUid != null) {
                    DocumentSnapshot profile = Tasks.await(db.collection("users").document(otherUid).get());
                    String username = profile.getString("username");
                    if (username != null && !username.trim().isEmpty()) senderName = "@" + username;
                }

                long newest = cursor;
                for (DocumentSnapshot message : messages) {
                    Timestamp createdAt = message.getTimestamp("createdAt");
                    if (createdAt != null) newest = Math.max(newest, createdAt.toDate().getTime());
                    String senderUid = message.getString("uid");
                    if (senderUid == null || myUid.equals(senderUid)) continue;

                    String body = message.getString("text");
                    if (body == null || body.trim().isEmpty()) {
                        body = message.getString("imageUrl") != null
                            ? "📷 Фото или видео" : "Новое сообщение";
                    }
                    showNotification(chatId, senderName, body);
                }
                if (newest > cursor) prefs.edit().putLong(cursorKey, newest).apply();
            }
            return Result.success();
        } catch (Exception e) {
            return Result.retry();
        }
    }

    private void showNotification(String chatId, String title, String body) {
        Context context = getApplicationContext();
        if (Build.VERSION.SDK_INT >= 33 &&
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) return;

        NotificationManager manager = (NotificationManager)
            context.getSystemService(Context.NOTIFICATION_SERVICE);
        if (manager == null) return;

        if (Build.VERSION.SDK_INT >= 26) {
            NotificationChannel channel = new NotificationChannel(
                CHANNEL_ID, "Сообщения Chatly", NotificationManager.IMPORTANCE_HIGH);
            channel.setDescription("Новые сообщения, проверяемые в фоне");
            manager.createNotificationChannel(channel);
        }

        Intent intent = new Intent(context, MainActivity.class);
        intent.putExtra("openChatId", chatId);
        intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        int id = (chatId + body + System.currentTimeMillis()).hashCode() & 0x7fffffff;
        PendingIntent pending = PendingIntent.getActivity(context, id, intent,
            PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        Notification.Builder builder = Build.VERSION.SDK_INT >= 26
            ? new Notification.Builder(context, CHANNEL_ID)
            : new Notification.Builder(context);
        Notification notification = builder
            .setSmallIcon(context.getApplicationInfo().icon)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(new Notification.BigTextStyle().bigText(body))
            .setAutoCancel(true)
            .setContentIntent(pending)
            .setDefaults(Notification.DEFAULT_ALL)
            .build();
        manager.notify(id, notification);
    }
}
