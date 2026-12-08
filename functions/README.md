# Chatly push notifications

This folder contains trusted Firebase Cloud Functions that send Android FCM data messages when:
- a new message is created at `chats/{chatId}/messages/{messageId}`;
- a call is created at `calls/{callId}` with status `ringing`.

## Required Firebase setup

1. In the existing Firestore rules, merge the rules from `firestore-fcm-rules.txt`. Do not replace the rest of the rules.
2. In Firebase Console, confirm that Cloud Messaging is enabled for the registered Android app.
3. Cloud Functions deployment requires the Firebase project to be on the Blaze plan with a billing account. FCM itself does not charge per message, but Cloud Functions hosting/runtime may incur charges if usage exceeds included no-cost allowances.
4. From a computer with Node.js 20 and Firebase CLI installed, run:

```bash
firebase login
firebase use chatly-19613
cd functions
npm install
cd ..
firebase deploy --only functions
```

The functions use the Firebase Admin SDK and the project's default service identity. Do not put service-account private keys or FCM server keys in the APK or repository.

## Expected token location

The Android app stores each device token at:
`users/{uid}/fcmTokens/{token}`

The Cloud Functions read this subcollection using Admin SDK, which bypasses client Firestore rules. The Android app itself still needs the matching client rule from `firestore-fcm-rules.txt` to write its token.

## Test

After deploying functions and updating Firestore rules:
1. Install the newly built APK.
2. Sign in to Chatly and allow notifications.
3. Check Firestore for `users/{yourUid}/fcmTokens/{token}`.
4. Send a message from another account while the APK is in the background.
5. Create an audio/video call from another account.

A successful Android build alone does not deploy these functions.