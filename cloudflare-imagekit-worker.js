/**
 * Chatly ImageKit upload-auth Worker
 *
 * Required Worker secrets:
 *   IMAGEKIT_PRIVATE_KEY
 *   IMAGEKIT_PUBLIC_KEY
 *
 * Firebase project: chatly-19613
 * Allowed web origin: https://dimonix-developer.github.io
 */

const FIREBASE_PROJECT_ID = "chatly-19613";
const ALLOWED_ORIGIN = "https://dimonix-developer.github.io";
const FIREBASE_JWKS_URL =
  "https://www.googleapis.com/service_accounts/v1/jwk/securetoken@system.gserviceaccount.com";

function corsHeaders(origin) {
  return {
    "Access-Control-Allow-Origin": origin === ALLOWED_ORIGIN ? ALLOWED_ORIGIN : "null",
    "Access-Control-Allow-Methods": "GET, OPTIONS",
    "Access-Control-Allow-Headers": "Authorization, Content-Type",
    "Vary": "Origin"
  };
}

function json(data, status, origin) {
  return new Response(JSON.stringify(data), {
    status,
    headers: {
      ...corsHeaders(origin),
      "Content-Type": "application/json; charset=utf-8",
      "Cache-Control": "no-store"
    }
  });
}

function decodeBase64Url(value) {
  const normalized = value.replace(/-/g, "+").replace(/_/g, "/");
  const padded = normalized + "=".repeat((4 - normalized.length % 4) % 4);
  return Uint8Array.from(atob(padded), c => c.charCodeAt(0));
}

function decodeJsonPart(value) {
  return JSON.parse(new TextDecoder().decode(decodeBase64Url(value)));
}

async function verifyFirebaseIdToken(idToken) {
  const parts = idToken.split(".");
  if (parts.length !== 3) throw new Error("Invalid token");

  const header = decodeJsonPart(parts[0]);
  const claims = decodeJsonPart(parts[1]);

  if (header.alg !== "RS256" || !header.kid) throw new Error("Invalid token header");

  const now = Math.floor(Date.now() / 1000);
  if (claims.aud !== FIREBASE_PROJECT_ID) throw new Error("Wrong audience");
  if (claims.iss !== `https://securetoken.google.com/${FIREBASE_PROJECT_ID}`) throw new Error("Wrong issuer");
  if (!claims.sub || typeof claims.sub !== "string") throw new Error("Missing subject");
  if (claims.exp <= now || claims.iat > now + 60) throw new Error("Expired or future token");

  const jwksResponse = await fetch(FIREBASE_JWKS_URL, {
    cf: { cacheTtl: 3600, cacheEverything: true }
  });
  if (!jwksResponse.ok) throw new Error("Unable to load Firebase signing keys");

  const jwks = await jwksResponse.json();
  const jwk = jwks.keys.find(key => key.kid === header.kid);
  if (!jwk) throw new Error("Unknown signing key");

  const publicKey = await crypto.subtle.importKey(
    "jwk",
    jwk,
    { name: "RSASSA-PKCS1-v1_5", hash: "SHA-256" },
    false,
    ["verify"]
  );

  const data = new TextEncoder().encode(parts[0] + "." + parts[1]);
  const signature = decodeBase64Url(parts[2]);
  const valid = await crypto.subtle.verify("RSASSA-PKCS1-v1_5", publicKey, signature, data);
  if (!valid) throw new Error("Invalid token signature");

  return claims;
}

async function makeImageKitSignature(privateKey, value) {
  const key = await crypto.subtle.importKey(
    "raw",
    new TextEncoder().encode(privateKey),
    { name: "HMAC", hash: "SHA-1" },
    false,
    ["sign"]
  );
  const signature = await crypto.subtle.sign(
    "HMAC",
    key,
    new TextEncoder().encode(value)
  );
  return Array.from(new Uint8Array(signature), byte =>
    byte.toString(16).padStart(2, "0")
  ).join("");
}

export default {
  async fetch(request, env) {
    const origin = request.headers.get("Origin") || "";

    if (request.method === "OPTIONS") {
      return new Response(null, {
        status: 204,
        headers: corsHeaders(origin)
      });
    }

    if (origin !== ALLOWED_ORIGIN) {
      return json({ error: "Origin not allowed" }, 403, origin);
    }

    const url = new URL(request.url);
    if (request.method !== "GET" || url.pathname !== "/auth") {
      return json({ error: "Not found" }, 404, origin);
    }

    if (!env.IMAGEKIT_PRIVATE_KEY || !env.IMAGEKIT_PUBLIC_KEY) {
      return json({ error: "ImageKit secrets are not configured" }, 503, origin);
    }

    const authorization = request.headers.get("Authorization") || "";
    const match = authorization.match(/^Bearer\s+(.+)$/i);
    if (!match) return json({ error: "Sign-in required" }, 401, origin);

    try {
      await verifyFirebaseIdToken(match[1]);

      const token = crypto.randomUUID();
      const expire = Math.floor(Date.now() / 1000) + 300;
      const signature = await makeImageKitSignature(
        env.IMAGEKIT_PRIVATE_KEY,
        token + expire
      );

      return json({
        token,
        expire,
        signature,
        publicKey: env.IMAGEKIT_PUBLIC_KEY
      }, 200, origin);
    } catch (error) {
      return json({ error: "Authentication failed" }, 401, origin);
    }
  }
};
