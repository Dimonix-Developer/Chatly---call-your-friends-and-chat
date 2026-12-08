const { onDocumentCreated } = require("firebase-functions/v2/firestore");
const { initializeApp } = require("firebase-admin/app");
const { getFirestore } = require("firebase-admin/firestore");
const { getMessaging } = require("firebase-admin/messaging");

initializeApp();
const db = getFirestore();

async function sendToUser(uid, data) {
  if (!uid) return;
  const snapshot = await db.collection("users").doc(uid).collection("fcmTokens").get();
  const tokens = snapshot.docs
    .map((doc) => ({ ref: doc.ref, token: doc.get("token") || doc.id }))
    .filter((item) => typeof item.token === "string" && item.token.length > 20);
  if (!tokens.length) {
    console.log("No registered FCM tokens for user", uid);
    return;
  }

  const response = await getMessaging().sendEachForMulticast({
    tokens: tokens.map((item) => item.token),
    data: Object.fromEntries(Object.entries(data).map(([key, value]) => [key, String(value ?? "")])),
    android: {
      priority: "high",
      ttl: 60 * 60 * 1000
    }
  });

  const stale = [];
  response.responses.forEach((result, index) => {
    if (!result.success) {
      const code = result.error && result.error.code;
      if (code === "messaging/registration-token-not-registered" ||
          code === "messaging/invalid-registration-token") {
        stale.push(tokens[index].ref.delete());
      } else {
        console.error("FCM send failed", uid, code, result.error && result.error.message);
      }
    }
  });
  await Promise.all(stale);
  console.log("FCM sent", { uid, success: response.successCount, failure: response.failureCount });
}

exports.notifyNewChatMessage = onDocumentCreated(
  { document: "chats/{chatId}/messages/{messageId}", region: "us-central1" },
  async (event) => {
    const message = event.data && event.data.data();
    if (!message || !message.uid) return;
    const chatId = event.params.chatId;
    const chatSnap = await db.collection("chats").doc(chatId).get();
    if (!chatSnap.exists) return;
    const members = Array.isArray(chatSnap.get("members")) ? chatSnap.get("members") : [];
    const recipients = members.filter((uid) => uid && uid !== message.uid);
    if (!recipients.length) return;

    const senderSnap = await db.collection("users").doc(message.uid).get();
    const senderName = senderSnap.exists
      ? (senderSnap.get("username") || "Пользователь")
      : "Пользователь";
    let body = typeof message.text === "string" ? message.text : "";
    if (!body) {
      if (message.type === "image") body = "Отправил(а) фотографию";
      else if (message.type === "video") body = "Отправил(а) видео";
      else if (message.type === "file") body = "Отправил(а) файл";
      else body = "Новое сообщение";
    }
    body = body.length > 140 ? body.slice(0, 137) + "..." : body;

    await Promise.all(recipients.map((uid) => sendToUser(uid, {
      type: "message",
      title: senderName,
      body,
      chatId,
      messageId: event.params.messageId
    })));
  }
);

exports.notifyIncomingCall = onDocumentCreated(
  { document: "calls/{callId}", region: "us-central1" },
  async (event) => {
    const call = event.data && event.data.data();
    if (!call || call.status !== "ringing" || !call.calleeUid || !call.callerUid) return;
    const callerSnap = await db.collection("users").doc(call.callerUid).get();
    const callerName = callerSnap.exists
      ? (callerSnap.get("username") || "Пользователь")
      : "Пользователь";
    const video = call.mediaType === "video";
    await sendToUser(call.calleeUid, {
      type: "call",
      title: video ? "Видеозвонок Chatly" : "Аудиозвонок Chatly",
      body: callerName + " звонит вам",
      callId: event.params.callId,
      chatId: call.chatId || "",
      callerUid: call.callerUid,
      callerName,
      mediaType: video ? "video" : "audio"
    });
  }
);