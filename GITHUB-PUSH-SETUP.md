# Chatly push notifications with free GitHub Actions

This is an alternative to deploying Firebase Cloud Functions. GitHub Actions checks Firestore every five minutes and sends Android FCM data notifications for newly created chat messages.

## One-time setup

1. Open Google Cloud Console and select project `chatly-19613`.
2. Open **IAM & Admin → Service Accounts → Create service account**. Give it a name such as `chatly-push-sender`.
3. Grant only these roles: **Cloud Datastore User** (`roles/datastore.user`) and **Firebase Cloud Messaging Admin** (`roles/firebasecloudmessaging.admin`).
4. Open the new service account, go to **Keys → Add key → Create new key → JSON**, and save the downloaded file privately.
5. In the GitHub repository, open **Settings → Secrets and variables → Actions → New repository secret**.
6. Set the secret name to exactly `FIREBASE_SERVICE_ACCOUNT`.
7. Paste the complete contents of the downloaded JSON file into the secret value and save it.

Do not upload the JSON key to the repository, send it in chat, or put it in the APK. This key grants access to Firestore data and permission to send FCM notifications; keep it private. If it is ever exposed, revoke it immediately in Google Cloud IAM.

## Start the first check

Open **Actions → Chatly free push notifications → Run workflow**. The first run only initializes its polling cursor and does not send notifications for old messages. The next scheduled runs check for new messages every five minutes.

## Important notes

- The Android app must already be signed in, have notification permission, and have successfully saved its FCM token at `users/{uid}/fcmTokens/{token}`.
- Existing Firestore rules must allow the signed-in user to write their own token. Do not replace the rest of the rules.
- The poller stores its cursor and de-duplication markers in `systemSettings/chatlyPushPoller` using the Admin SDK.
- Delivery is not instant: scheduled GitHub Actions runs can be delayed, and the polling interval is five minutes.
- This workflow is for Android FCM notifications. Website notifications while the browser is closed require a separate Web Push token registration and service-worker setup.
- GitHub Actions is a separate sender; this does not deploy or require Firebase Cloud Functions. The existing `functions/` folder is left unchanged.
- The workflow uses a Firebase service-account key stored as an encrypted GitHub Actions secret. Keep repository write access restricted to trusted people.
