const { initializeApp, cert, getApps } = require("firebase-admin/app");
const { getFirestore, Timestamp } = require("firebase-admin/firestore");
const { getMessaging } = require("firebase-admin/messaging");

const raw = process.env.FIREBASE_SERVICE_ACCOUNT;
if (!raw) throw new Error("Missing FIREBASE_SERVICE_ACCOUNT GitHub secret.");

let serviceAccount;
try { serviceAccount = JSON.parse(raw); }
catch { throw new Error("FIREBASE_SERVICE_ACCOUNT must contain the full service-account JSON."); }

if (!getApps().length) {
  initializeApp({ credential: cert(serviceAccount), projectId: serviceAccount.project_id });
}
const db = getFirestore();
const messaging = getMessaging();

const STATE = db.collection("systemSettings").doc("chatlyPushPoller");
const OVERLAP_MS = 10 * 60 * 1000;
const PAGE_SIZE = 400;

function messageBody(message) {
  if (typeof message.text === "string" && message.text.trim()) return message.text.trim().slice(0, 140);
  if (message.type === "image") return "📷 Отправил(а) фотографию";
  if (message.type === "video") return "Отправил(а) видео";
  if (message.type === "file") return "Отправил(а) файл";
  return "Новое сообщение";
}

async function notifyRecipient(uid, payload) {
  const tokenSnap = await db.collection("users").doc(uid).collection("fcmTokens").get();
  const tokenDocs = tokenSnap.docs
    .map((doc) => ({ ref: doc.ref, token: doc.get("token") || doc.id }))
    .filter((item) => typeof item.token === "string" && item.token.length > 20);

  if (!tokenDocs.length) {
    console.log("No FCM tokens for recipient", uid);
    return false;
  }

  for (let i = 0; i < tokenDocs.length; i += 500) {
    const batch = tokenDocs.slice(i, i + 500);
    const response = await messaging.sendEachForMulticast({
      tokens: batch.map((item) => item.token),
      data: Object.fromEntries(Object.entries(payload).map(([key, value]) => [key, String(value ?? "")])),
      android: { priority: "high", ttl: 60 * 60 * 1000 }
    });

    const staleDeletes = [];
    response.responses.forEach((result, index) => {
      if (!result.success) {
        const code = result.error?.code;
        if (code === "messaging/registration-token-not-registered" ||
            code === "messaging/invalid-registration-token") {
          staleDeletes.push(batch[index].ref.delete());
        } else {
          console.error("FCM send failed", uid, code, result.error?.message);
        }
      }
    });
    await Promise.all(staleDeletes);
    console.log("FCM result", uid, response.successCount, "sent;", response.failureCount, "failed");
  }
  return true;
}

async function processMessage(messageDoc) {
  const message = messageDoc.data();
  if (!message?.uid) return;

  const processedRef = db.collection("systemSettings")
    .doc("chatlyPushPoller")
    .collection("processed")
    .doc(messageDoc.ref.parent.parent.id + "_" + messageDoc.id);

  if ((await processedRef.get()).exists) return;

  const chatRef = messageDoc.ref.parent.parent;
  const chatSnap = await chatRef.get();
  if (!chatSnap.exists) return;

  const members = Array.isArray(chatSnap.get("members")) ? chatSnap.get("members") : [];
  const recipients = members.filter((uid) => uid && uid !== message.uid);
  if (!recipients.length) return;

  const senderSnap = await db.collection("users").doc(message.uid).get();
  const senderName = senderSnap.exists ? (senderSnap.get("username") || "Пользователь") : "Пользователь";
  const payload = {
    type: "message",
    title: "@" + senderName + " · Chatly",
    body: messageBody(message),
    chatId: chatRef.id,
    messageId: messageDoc.id
  };

  let deliveredToAtLeastOneDevice = false;
  for (const uid of recipients) {
    const sent = await notifyRecipient(uid, payload);
    deliveredToAtLeastOneDevice = deliveredToAtLeastOneDevice || sent;
  }

  if (deliveredToAtLeastOneDevice) {
    await processedRef.set({ processedAt: Timestamp.now(), messageId: messageDoc.id });
  }
}

async function main() {
  const stateSnap = await STATE.get();
  const now = Timestamp.now();

  if (!stateSnap.exists || !stateSnap.get("lastPollAt")) {
    await STATE.set({ lastPollAt: now, initializedAt: now }, { merge: true });
    console.log("Poller initialized. Existing messages will not trigger old notifications.");
    return;
  }

  const previous = stateSnap.get("lastPollAt").toMillis();
  const since = Timestamp.fromMillis(Math.max(0, previous - OVERLAP_MS));
  let query = db.collectionGroup("messages")
    .where("createdAt", ">=", since)
    .orderBy("createdAt")
    .limit(PAGE_SIZE);

  let page;
  let processedCount = 0;
  do {
    page = await query.get();
    for (const messageDoc of page.docs) {
      await processMessage(messageDoc);
      processedCount++;
    }
    if (page.size === PAGE_SIZE) query = query.startAfter(page.docs[page.docs.length - 1]);
  } while (page.size === PAGE_SIZE);

  await STATE.set({ lastPollAt: now, lastSuccessfulPollAt: now }, { merge: true });
  console.log("Poll complete. Messages checked:", processedCount);
}

main().catch((error) => {
  console.error("Chatly push poller failed:", error);
  process.exitCode = 1;
});
