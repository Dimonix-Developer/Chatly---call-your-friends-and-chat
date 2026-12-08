package com.dimonix.chatly;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Person;
import android.app.Service;
import android.content.Intent;
import android.os.Build;
import android.os.IBinder;
import android.content.pm.ServiceInfo;
import com.google.firebase.FirebaseApp;
import com.google.firebase.firestore.FirebaseFirestore;

public class CallOngoingService extends Service {
    public static final String ACTION_START = "com.dimonix.chatly.CALL_START";
    public static final String ACTION_END = "com.dimonix.chatly.CALL_END";
    private static final String CHANNEL = "chatly_active_calls";
    private static final int NOTIFICATION_ID = 7301;
    private String currentCallId;

    @Override public void onCreate() {
        super.onCreate();
        if (FirebaseApp.getApps(this).isEmpty()) FirebaseApp.initializeApp(this);
        NotificationManager manager = getSystemService(NotificationManager.class);
        if (manager != null && Build.VERSION.SDK_INT >= 26) {
            NotificationChannel channel = new NotificationChannel(CHANNEL, "Активные звонки Chatly", NotificationManager.IMPORTANCE_LOW);
            channel.setDescription("Показывает текущий звонок, пока Chatly свёрнут");
            manager.createNotificationChannel(channel);
        }
    }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent == null) { stopSelf(); return START_NOT_STICKY; }
        if (ACTION_END.equals(intent.getAction())) {
            String id = intent.getStringExtra("callId");
            if (id != null && FirebaseApp.getApps(this).size() > 0) {
                FirebaseFirestore.getInstance().collection("calls").document(id).update("status", "ended");
            }
            stopForeground(true);
            stopSelf();
            return START_NOT_STICKY;
        }
        if (!ACTION_START.equals(intent.getAction())) { stopSelf(); return START_NOT_STICKY; }

        currentCallId = intent.getStringExtra("callId");
        String chatId = intent.getStringExtra("chatId");
        String remoteUid = intent.getStringExtra("remoteUid");
        String remoteName = intent.getStringExtra("remoteName");
        String mediaType = intent.getStringExtra("mediaType");
        if (mediaType == null) mediaType = "audio";
        String displayName = (remoteName == null || remoteName.trim().isEmpty()) ? "Собеседник" : remoteName;

        Intent open = new Intent(this, CallActivity.class);
        open.putExtra("outgoing", intent.getBooleanExtra("outgoing", false));
        open.putExtra("callId", currentCallId);
        open.putExtra("chatId", chatId);
        open.putExtra("remoteUid", remoteUid);
        open.putExtra("remoteName", remoteName);
        open.putExtra("mediaType", mediaType);
        open.addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent openPending = PendingIntent.getActivity(this, 7301, open,
            PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        Intent end = new Intent(this, CallOngoingService.class);
        end.setAction(ACTION_END);
        end.putExtra("callId", currentCallId);
        PendingIntent endPending = PendingIntent.getService(this, 7302, end,
            PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        Notification.Builder builder = Build.VERSION.SDK_INT >= 26
            ? new Notification.Builder(this, CHANNEL) : new Notification.Builder(this);
        builder.setSmallIcon(getApplicationInfo().icon)
            .setContentTitle(mediaType.equals("video") ? "Видеозвонок Chatly" : "Аудиозвонок Chatly")
            .setContentText("Разговор с " + displayName)
            .setContentIntent(openPending)
            .setOngoing(true)
            .setCategory(Notification.CATEGORY_CALL)
            .setOnlyAlertOnce(true)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Завершить", endPending);

        if (Build.VERSION.SDK_INT >= 31) {
            Person person = new Person.Builder().setName(displayName).setImportant(true).build();
            builder.setStyle(Notification.CallStyle.forOngoingCall(person, endPending));
        }

        Notification notification = builder.build();
        try {
            if (Build.VERSION.SDK_INT >= 29) {
                int type = ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE;
                if ("video".equals(mediaType)) type |= ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA;
                startForeground(NOTIFICATION_ID, notification, type);
            } else {
                startForeground(NOTIFICATION_ID, notification);
            }
        } catch (RuntimeException foregroundError) {
            android.util.Log.w("ChatlyCall", "Foreground call notification unavailable; leaving call UI running", foregroundError);
            stopSelf();
        }
        return START_NOT_STICKY;
    }

    @Override public void onDestroy() {
        super.onDestroy();
    }

    @Override public IBinder onBind(Intent intent) { return null; }
}