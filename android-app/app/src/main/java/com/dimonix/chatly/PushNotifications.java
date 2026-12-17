package com.dimonix.chatly;

import android.Manifest;
import android.app.Activity;
import android.content.Context;
import android.content.pm.PackageManager;
import android.os.Build;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.messaging.FirebaseMessaging;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.FieldValue;
import java.util.HashMap;
import java.util.Map;

public final class PushNotifications {
    private static final int REQUEST_NOTIFICATIONS = 9041;
    private PushNotifications() {}

    public static void ensurePermission(Activity activity) {
        if (Build.VERSION.SDK_INT >= 33 &&
            activity.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            activity.requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, REQUEST_NOTIFICATIONS);
        }
    }

    public static void registerToken(Context context) {
        if (FirebaseAuth.getInstance().getCurrentUser() == null) return;
        ChatlyMessagePollWorker.schedule(context.getApplicationContext());
        FirebaseMessaging.getInstance().getToken().addOnSuccessListener(token -> saveToken(token));
    }

    static void saveToken(String token) {
        if (token == null || token.isEmpty()) return;
        if (FirebaseAuth.getInstance().getCurrentUser() == null) return;
        String uid = FirebaseAuth.getInstance().getUid();
        Map<String, Object> data = new HashMap<>();
        data.put("token", token);
        data.put("platform", "android");
        data.put("updatedAt", FieldValue.serverTimestamp());
        FirebaseFirestore.getInstance().collection("users").document(uid)
            .collection("fcmTokens").document(token)
            .set(data);
    }
}