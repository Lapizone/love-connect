/**
 * Love Connect — Stateless Hardened E2EE Push Relay Worker (Cloudflare Workers Free Tier: 100k req/day, $0)
 *
 * Hardening guarantees:
 *  - Verifies caller's Firebase Auth ID Token (RS256, strict base64url, auth_time, aud, iss, JWKS kid-miss retry).
 *  - NEVER accepts caller-supplied FCM tokens: looks up /couples/{coupleId} server-side via Firestore REST API,
 *    verifies senderUid is in memberUids, resolves partnerUid, and reads /users_private/{partnerUid}.fcmToken.
 *  - Stream-reads request body with strict 4,096-byte UTF-8 ceiling (immune to chunked OOM).
 *  - Consumes/cancels every fetch() body cleanly; zero plaintext user data logged or stored.
 */

export interface Env {
  FIREBASE_PROJECT_ID: string;
  FIREBASE_RTDB_URL: string;
  FIREBASE_CLIENT_EMAIL: string;
  FIREBASE_PRIVATE_KEY: string;
  CLOUDFLARE_TURN_KEY_ID?: string;
  CLOUDFLARE_TURN_API_TOKEN?: string;
}

type RelayEventType =
  | "CHAT_MESSAGE"
  | "POKE"
  | "LIVE_WATCH_PING"
  | "PILL_BACKUP_NUDGE"
  | "GAME_INVITE"
  | "ARRIVED_SAFELY"
  | "INCOMING_CALL"
  | "CALL_ENDED";

const ALLOWED_EVENTS: ReadonlySet<RelayEventType> = new Set([
  "CHAT_MESSAGE",
  "POKE",
  "LIVE_WATCH_PING",
  "PILL_BACKUP_NUDGE",
  "GAME_INVITE",
  "ARRIVED_SAFELY",
  "INCOMING_CALL",
  "CALL_ENDED",
]);

interface RelayPayload {
  coupleId: string;
  eventType: RelayEventType;
  cipherPayload: string;
  priority: "high" | "normal";
}

interface JwkKey extends JsonWebKey {
  kid: string;
  kty?: string;
}

const MAX_BODY_BYTES = 4096;
const MAX_CIPHER_UTF8_BYTES = 2800;
const BASE64URL_PART_RE = /^[A-Za-z0-9_-]+$/;
const COUPLE_ID_RE = /^[A-Za-z0-9_-]{8,64}$/;
const GOOGLE_JWKS_URL =
  "https://www.googleapis.com/service_accounts/v1/jwk/securetoken@system.gserviceaccount.com";

function jsonResponse(body: Record<string, unknown>, status = 200): Response {
  return new Response(JSON.stringify(body), {
    status,
    headers: {
      "Content-Type": "application/json; charset=utf-8",
      "Cache-Control": "no-store",
    },
  });
}

function base64UrlToUint8Array(input: string): Uint8Array {
  if (!BASE64URL_PART_RE.test(input)) {
    throw new Error("Invalid base64url segment");
  }
  const padded = input.replace(/-/g, "+").replace(/_/g, "/") + "=".repeat((4 - (input.length % 4)) % 4);
  const raw = atob(padded);
  const out = new Uint8Array(raw.length);
  for (let i = 0; i < raw.length; i++) out[i] = raw.charCodeAt(i);
  return out;
}

function uint8ArrayToBase64Url(bytes: Uint8Array): string {
  let binary = "";
  for (let i = 0; i < bytes.length; i++) binary += String.fromCharCode(bytes[i]);
  return btoa(binary).replace(/\+/g, "-").replace(/\//g, "_").replace(/=+$/, "");
}

function pemToArrayBuffer(pem: string): ArrayBuffer {
  const normalized = pem
    .replace(/\\n/g, "\n")
    .replace(/-----BEGIN PRIVATE KEY-----/g, "")
    .replace(/-----END PRIVATE KEY-----/g, "")
    .replace(/\s+/g, "");
  const raw = atob(normalized);
  const bytes = new Uint8Array(raw.length);
  for (let i = 0; i < raw.length; i++) bytes[i] = raw.charCodeAt(i);
  return bytes.buffer;
}

async function readBoundedUtf8Body(request: Request, maxBytes: number): Promise<string | null> {
  if (!request.body) return "";
  const reader = request.body.getReader();
  const chunks: Uint8Array[] = [];
  let total = 0;

  try {
    while (true) {
      const { done, value } = await reader.read();
      if (done) break;
      total += value.byteLength;
      if (total > maxBytes) {
        await reader.cancel();
        return null;
      }
      chunks.push(value);
    }
  } finally {
    reader.releaseLock();
  }

  const merged = new Uint8Array(total);
  let offset = 0;
  for (const chunk of chunks) {
    merged.set(chunk, offset);
    offset += chunk.byteLength;
  }
  return new TextDecoder("utf-8", { fatal: true }).decode(merged);
}

async function fetchJwkByKid(kid: string, bypassCache: boolean): Promise<JwkKey | null> {
  const resp = await fetch(GOOGLE_JWKS_URL, {
    cf: bypassCache ? { cacheTtl: 0 } : { cacheTtl: 3600, cacheEverything: true },
  });
  if (!resp.ok) {
    await resp.body?.cancel();
    return null;
  }
  const data = (await resp.json()) as { keys?: JwkKey[] };
  return data.keys?.find((k) => k.kid === kid && k.kty === "RSA") ?? null;
}

async function verifyFirebaseIdToken(token: string, projectId: string): Promise<string | null> {
  try {
    const parts = token.split(".");
    if (parts.length !== 3) return null;
    const [headerB64, payloadB64, sigB64] = parts;
    if (!BASE64URL_PART_RE.test(headerB64) || !BASE64URL_PART_RE.test(payloadB64) || !BASE64URL_PART_RE.test(sigB64)) {
      return null;
    }

    const header = JSON.parse(new TextDecoder().decode(base64UrlToUint8Array(headerB64))) as {
      alg?: string;
      kid?: string;
    };
    const payload = JSON.parse(new TextDecoder().decode(base64UrlToUint8Array(payloadB64))) as {
      aud?: string;
      iss?: string;
      sub?: unknown;
      exp?: unknown;
      iat?: unknown;
      auth_time?: unknown;
    };

    const now = Math.floor(Date.now() / 1000);
    if (
      header.alg !== "RS256" ||
      typeof header.kid !== "string" ||
      header.kid.length === 0 ||
      payload.aud !== projectId ||
      payload.iss !== `https://securetoken.google.com/${projectId}` ||
      typeof payload.sub !== "string" ||
      payload.sub.length === 0 ||
      payload.sub.length > 128 ||
      typeof payload.exp !== "number" ||
      payload.exp <= now ||
      typeof payload.iat !== "number" ||
      payload.iat > now + 300 ||
      typeof payload.auth_time !== "number" ||
      payload.auth_time > now + 300
    ) {
      return null;
    }

    let jwk = await fetchJwkByKid(header.kid, false);
    if (!jwk) {
      // Single uncached retry to survive Google signing-key rotation cleanly
      jwk = await fetchJwkByKid(header.kid, true);
    }
    if (!jwk) return null;

    const cryptoKey = await crypto.subtle.importKey(
      "jwk",
      jwk,
      { name: "RSASSA-PKCS1-v1_5", hash: "SHA-256" },
      false,
      ["verify"],
    );

    const signingInput = new TextEncoder().encode(`${headerB64}.${payloadB64}`);
    const signature = base64UrlToUint8Array(sigB64);
    const valid = await crypto.subtle.verify("RSASSA-PKCS1-v1_5", cryptoKey, signature, signingInput);
    return valid ? payload.sub : null;
  } catch {
    return null;
  }
}

const tokenCache = new Map<string, { token: string; exp: number }>();

async function mintGoogleAccessToken(env: Env, scope: string): Promise<string> {
  const now = Math.floor(Date.now() / 1000);
  const cacheKey = `${env.FIREBASE_PROJECT_ID}|${env.FIREBASE_CLIENT_EMAIL}|${scope}`;
  const cached = tokenCache.get(cacheKey);
  if (cached && cached.exp > now + 60) {
    return cached.token;
  }
  const header = uint8ArrayToBase64Url(
    new TextEncoder().encode(JSON.stringify({ alg: "RS256", typ: "JWT" })),
  );
  const claims = uint8ArrayToBase64Url(
    new TextEncoder().encode(
      JSON.stringify({
        iss: env.FIREBASE_CLIENT_EMAIL,
        scope,
        aud: "https://oauth2.googleapis.com/token",
        iat: now,
        exp: now + 3600,
      }),
    ),
  );

  const privateKey = await crypto.subtle.importKey(
    "pkcs8",
    pemToArrayBuffer(env.FIREBASE_PRIVATE_KEY),
    { name: "RSASSA-PKCS1-v1_5", hash: "SHA-256" },
    false,
    ["sign"],
  );

  const sigBuffer = await crypto.subtle.sign(
    "RSASSA-PKCS1-v1_5",
    privateKey,
    new TextEncoder().encode(`${header}.${claims}`),
  );
  const assertion = `${header}.${claims}.${uint8ArrayToBase64Url(new Uint8Array(sigBuffer))}`;

  const tokenResp = await fetch("https://oauth2.googleapis.com/token", {
    method: "POST",
    headers: { "Content-Type": "application/x-www-form-urlencoded" },
    body: new URLSearchParams({
      grant_type: "urn:ietf:params:oauth:grant-type:jwt-bearer",
      assertion,
    }),
  });

  if (!tokenResp.ok) {
    await tokenResp.body?.cancel();
    throw new Error(`OAuth token exchange failed with status ${tokenResp.status}`);
  }
  const tokenJson = (await tokenResp.json()) as { access_token?: unknown; expires_in?: unknown };
  if (typeof tokenJson.access_token !== "string" || tokenJson.access_token.length === 0) {
    throw new Error("OAuth response missing valid access_token");
  }
  const ttlSec =
    typeof tokenJson.expires_in === "number" && Number.isFinite(tokenJson.expires_in)
      ? Math.max(60, Math.floor(tokenJson.expires_in) - 120)
      : 3000;
  tokenCache.set(cacheKey, { token: tokenJson.access_token, exp: now + ttlSec });
  return tokenJson.access_token;
}

/**
 * Reads /couples/{coupleId} from Firestore using the service account and verifies that
 * exactly 2 distinct UIDs belong to it and senderUid is one of them.
 */
async function resolveVerifiedCoupleMembers(
  projectId: string,
  accessToken: string,
  coupleId: string,
  senderUid: string,
): Promise<string[] | null> {
  const coupleUrl = `https://firestore.googleapis.com/v1/projects/${projectId}/databases/(default)/documents/couples/${encodeURIComponent(coupleId)}`;
  const coupleResp = await fetch(coupleUrl, {
    headers: { Authorization: `Bearer ${accessToken}` },
  });
  if (!coupleResp.ok) {
    await coupleResp.body?.cancel();
    return null;
  }

  const coupleDoc = (await coupleResp.json()) as {
    fields?: {
      memberUids?: { arrayValue?: { values?: Array<{ stringValue?: string }> } };
    };
  };
  const members =
    coupleDoc.fields?.memberUids?.arrayValue?.values
      ?.map((v) => v.stringValue)
      .filter((u): u is string => typeof u === "string" && u.length > 0) ?? [];

  if (members.length !== 2 || members[0] === members[1] || !members.includes(senderUid)) {
    return null;
  }
  return members;
}

/**
 * Verifies couple membership server-side in Firestore and resolves the paired partner's FCM token.
 * Eliminates arbitrary push-relay abuse and honors owner-only /users_private/{uid} rules.
 */
async function resolvePairedPartnerFcmToken(
  projectId: string,
  accessToken: string,
  coupleId: string,
  senderUid: string,
): Promise<string | null> {
  const members = await resolveVerifiedCoupleMembers(projectId, accessToken, coupleId, senderUid);
  if (!members) return null;

  const partnerUid = members.find((uid) => uid !== senderUid);
  if (!partnerUid) return null;

  const userUrl = `https://firestore.googleapis.com/v1/projects/${projectId}/databases/(default)/documents/users_private/${encodeURIComponent(partnerUid)}`;
  const userResp = await fetch(userUrl, {
    headers: { Authorization: `Bearer ${accessToken}` },
  });
  if (!userResp.ok) {
    await userResp.body?.cancel();
    return null;
  }
  const userDoc = (await userResp.json()) as {
    fields?: { fcmToken?: { stringValue?: string } };
  };
  const token = userDoc.fields?.fcmToken?.stringValue;
  return typeof token === "string" && token.length >= 32 && token.length <= 512 ? token : null;
}

function validateRelayPayload(raw: unknown): RelayPayload | null {
  if (typeof raw !== "object" || raw === null) return null;
  const obj = raw as Record<string, unknown>;
  if (
    typeof obj.coupleId !== "string" ||
    !COUPLE_ID_RE.test(obj.coupleId) ||
    typeof obj.eventType !== "string" ||
    !ALLOWED_EVENTS.has(obj.eventType as RelayEventType) ||
    typeof obj.cipherPayload !== "string" ||
    obj.cipherPayload.length === 0
  ) {
    return null;
  }

  const cipherUtf8Bytes = new TextEncoder().encode(obj.cipherPayload).byteLength;
  if (cipherUtf8Bytes > MAX_CIPHER_UTF8_BYTES) return null;

  return {
    coupleId: obj.coupleId,
    eventType: obj.eventType as RelayEventType,
    cipherPayload: obj.cipherPayload,
    priority: obj.priority === "normal" ? "normal" : "high",
  };
}

export default {
  async fetch(request: Request, env: Env): Promise<Response> {
    const url = new URL(request.url);
    if (request.method === "GET" && url.pathname === "/health") {
      return jsonResponse({ status: "ok", service: "love-connect-push-relay" });
    }
    const isPushRelay = request.method === "POST" && url.pathname === "/v1/push/relay";
    const isRtdbEnroll = request.method === "POST" && url.pathname === "/v1/couple/enroll-rtdb";
    const isTurnCreds = request.method === "POST" && url.pathname === "/v1/turn/credentials";
    const isAppUpdate = request.method === "GET" && url.pathname === "/v1/app/update";
    if (!isPushRelay && !isRtdbEnroll && !isTurnCreds && !isAppUpdate) {
      return jsonResponse({ error: "Not found" }, 404);
    }

    if (
      !env.FIREBASE_PROJECT_ID ||
      env.FIREBASE_PROJECT_ID === "REPLACE_WITH_FIREBASE_PROJECT_ID" ||
      !env.FIREBASE_CLIENT_EMAIL ||
      !env.FIREBASE_PRIVATE_KEY
    ) {
      return jsonResponse({ error: "Push relay secrets are not configured" }, 503);
    }

    const authHeader = request.headers.get("Authorization") ?? "";
    if (!authHeader.startsWith("Bearer ")) {
      return jsonResponse({ error: "Missing Firebase ID token" }, 401);
    }
    const idToken = authHeader.slice(7).trim();
    const senderUid = await verifyFirebaseIdToken(idToken, env.FIREBASE_PROJECT_ID);
    if (!senderUid) {
      return jsonResponse({ error: "Invalid or expired Firebase ID token" }, 401);
    }

    if (isAppUpdate) {
      const rtdbBase = (env.FIREBASE_RTDB_URL ?? "").trim().replace(/\/+$/, "");
      if (!rtdbBase.startsWith("https://") || rtdbBase.includes("REPLACE_WITH_")) {
        return jsonResponse({ available: false }, 200);
      }
      try {
        const accessToken = await mintGoogleAccessToken(
          env,
          "https://www.googleapis.com/auth/firebase.database https://www.googleapis.com/auth/userinfo.email",
        );
        const relResp = await fetch(`${rtdbBase}/app_releases/latest.json`, {
          headers: { Authorization: `Bearer ${accessToken}` },
        });
        if (!relResp.ok) {
          await relResp.body?.cancel();
          return jsonResponse({ available: false }, 200);
        }
        const rel = (await relResp.json()) as Record<string, unknown> | null;
        if (!rel || typeof rel.versionCode !== "number") {
          return jsonResponse({ available: false }, 200);
        }
        return jsonResponse(
          {
            available: true,
            versionCode: rel.versionCode,
            versionName: typeof rel.versionName === "string" ? rel.versionName : "",
            releaseNotes: typeof rel.releaseNotes === "string" ? rel.releaseNotes : "",
            apkUrl: typeof rel.apkUrl === "string" ? rel.apkUrl : "",
            driveFileId: typeof rel.driveFileId === "string" ? rel.driveFileId : "",
            sha256: typeof rel.sha256 === "string" ? rel.sha256 : "",
            sizeBytes: typeof rel.sizeBytes === "number" ? rel.sizeBytes : 0,
            mandatory: rel.mandatory === true,
            publishedAt: typeof rel.publishedAt === "number" ? rel.publishedAt : 0,
          },
          200,
        );
      } catch (err) {
        console.error(
          JSON.stringify({
            event: "app_update_check_error",
            message: err instanceof Error ? err.message : "unknown",
          }),
        );
        return jsonResponse({ available: false }, 200);
      }
    }

    let bodyText: string | null;
    try {
      bodyText = await readBoundedUtf8Body(request, MAX_BODY_BYTES);
    } catch {
      return jsonResponse({ error: "Invalid UTF-8 body" }, 400);
    }
    if (bodyText === null) {
      return jsonResponse({ error: "Payload exceeds 4 KB limit" }, 413);
    }

    let parsed: unknown;
    try {
      parsed = JSON.parse(bodyText);
    } catch {
      return jsonResponse({ error: "Malformed JSON body" }, 400);
    }

    if (isTurnCreds) {
      const obj = typeof parsed === "object" && parsed !== null ? (parsed as Record<string, unknown>) : null;
      const coupleId = typeof obj?.coupleId === "string" && COUPLE_ID_RE.test(obj.coupleId) ? obj.coupleId : null;
      if (!coupleId) {
        return jsonResponse({ error: "Invalid coupleId" }, 400);
      }
      try {
        const accessToken = await mintGoogleAccessToken(
          env,
          "https://www.googleapis.com/auth/datastore",
        );
        const members = await resolveVerifiedCoupleMembers(
          env.FIREBASE_PROJECT_ID,
          accessToken,
          coupleId,
          senderUid,
        );
        if (!members) {
          return jsonResponse({ error: "Unauthorized couple membership" }, 403);
        }
      } catch (err) {
        console.error(
          JSON.stringify({
            event: "turn_authz_error",
            message: err instanceof Error ? err.message : "unknown",
          }),
        );
        return jsonResponse({ error: "Couple membership verification failed" }, 502);
      }

      const defaultIce = [
        { urls: ["stun:stun.l.google.com:19302", "stun:stun1.l.google.com:19302"] },
      ];
      if (env.CLOUDFLARE_TURN_KEY_ID && env.CLOUDFLARE_TURN_API_TOKEN) {
        try {
          const turnResp = await fetch(
            `https://rtc.live.cloudflare.com/v1/turn/keys/${encodeURIComponent(env.CLOUDFLARE_TURN_KEY_ID)}/credentials/generate-ice-servers`,
            {
              method: "POST",
              headers: {
                Authorization: `Bearer ${env.CLOUDFLARE_TURN_API_TOKEN}`,
                "Content-Type": "application/json",
              },
              body: JSON.stringify({ ttl: 900 }),
            },
          );
          if (turnResp.ok) {
            const turnData = (await turnResp.json()) as { iceServers?: unknown };
            const rawList = Array.isArray(turnData.iceServers)
              ? turnData.iceServers
              : turnData.iceServers && typeof turnData.iceServers === "object"
                ? [turnData.iceServers]
                : [];
            const turnList = rawList
              .filter((item): item is Record<string, unknown> => typeof item === "object" && item !== null)
              .map((item) => {
                const rawUrls = item.urls;
                const urls = Array.isArray(rawUrls)
                  ? rawUrls.filter((u): u is string => typeof u === "string" && u.length > 0)
                  : typeof rawUrls === "string" && rawUrls.length > 0
                    ? [rawUrls]
                    : [];
                return { ...item, urls };
              })
              .filter((item) => item.urls.length > 0);
            return jsonResponse(
              {
                iceServers: turnList.length > 0 ? [...turnList, ...defaultIce] : defaultIce,
                provider: turnList.length > 0 ? "cloudflare_turn" : "stun_free",
              },
              200,
            );
          }
          await turnResp.body?.cancel();
        } catch {
          // Graceful fallback to free STUN servers
        }
      }
      return jsonResponse({ iceServers: defaultIce, provider: "stun_free" }, 200);
    }

    if (isRtdbEnroll) {
      const obj = typeof parsed === "object" && parsed !== null ? (parsed as Record<string, unknown>) : null;
      const coupleId = typeof obj?.coupleId === "string" && COUPLE_ID_RE.test(obj.coupleId) ? obj.coupleId : null;
      if (!coupleId) {
        return jsonResponse({ error: "Invalid coupleId" }, 400);
      }
      const rtdbBase = (env.FIREBASE_RTDB_URL ?? "").trim().replace(/\/+$/, "");
      if (!rtdbBase.startsWith("https://") || rtdbBase.includes("REPLACE_WITH_")) {
        return jsonResponse({ error: "FIREBASE_RTDB_URL not configured" }, 503);
      }
      try {
        const accessToken = await mintGoogleAccessToken(
          env,
          "https://www.googleapis.com/auth/datastore https://www.googleapis.com/auth/firebase.database https://www.googleapis.com/auth/userinfo.email",
        );
        const members = await resolveVerifiedCoupleMembers(
          env.FIREBASE_PROJECT_ID,
          accessToken,
          coupleId,
          senderUid,
        );
        if (!members) {
          return jsonResponse({ error: "Unauthorized couple membership" }, 403);
        }
        const enrollBody: Record<string, boolean> = {
          [members[0]]: true,
          [members[1]]: true,
        };
        const rtdbResp = await fetch(
          `${rtdbBase}/couple_members/${encodeURIComponent(coupleId)}.json`,
          {
            method: "PUT",
            headers: {
              Authorization: `Bearer ${accessToken}`,
              "Content-Type": "application/json",
            },
            body: JSON.stringify(enrollBody),
          },
        );
        const ok = rtdbResp.ok;
        const rtdbStatus = rtdbResp.status;
        await rtdbResp.body?.cancel();
        if (!ok) {
          return jsonResponse({ error: "RTDB enrollment failed", rtdbStatus }, 502);
        }
        return jsonResponse({ status: "enrolled", coupleId }, 200);
      } catch (err) {
        console.error(
          JSON.stringify({
            event: "rtdb_enroll_error",
            message: err instanceof Error ? err.message : "unknown",
          }),
        );
        return jsonResponse({ error: "Internal RTDB enrollment error" }, 500);
      }
    }

    const payload = validateRelayPayload(parsed);
    if (!payload) {
      return jsonResponse({ error: "Invalid relay payload schema" }, 400);
    }

    try {
      const accessToken = await mintGoogleAccessToken(
        env,
        "https://www.googleapis.com/auth/firebase.messaging https://www.googleapis.com/auth/datastore",
      );
      const partnerFcmToken = await resolvePairedPartnerFcmToken(
        env.FIREBASE_PROJECT_ID,
        accessToken,
        payload.coupleId,
        senderUid,
      );
      if (!partnerFcmToken) {
        return jsonResponse({ error: "Unauthorized couple or partner device unavailable" }, 403);
      }

      const fcmEndpoint = `https://fcm.googleapis.com/v1/projects/${env.FIREBASE_PROJECT_ID}/messages:send`;
      const fcmResp = await fetch(fcmEndpoint, {
        method: "POST",
        headers: {
          Authorization: `Bearer ${accessToken}`,
          "Content-Type": "application/json",
        },
        body: JSON.stringify({
          message: {
            token: partnerFcmToken,
            android: {
              priority: payload.priority === "normal" ? "NORMAL" : "HIGH",
              ttl: payload.eventType === "LIVE_WATCH_PING" ? "60s" : "86400s",
            },
            data: {
              eventType: payload.eventType,
              coupleId: payload.coupleId,
              cipherPayload: payload.cipherPayload,
              sentAt: String(Date.now()),
            },
          },
        }),
      });

      const statusOk = fcmResp.ok;
      const fcmStatus = fcmResp.status;
      await fcmResp.body?.cancel();

      console.log(
        JSON.stringify({
          event: "fcm_relay",
          eventType: payload.eventType,
          fcmStatus,
          ok: statusOk,
        }),
      );

      if (!statusOk) {
        return jsonResponse({ error: "FCM upstream delivery failed", fcmStatus }, 502);
      }
      return jsonResponse({ status: "sent", eventType: payload.eventType }, 200);
    } catch (err) {
      console.error(
        JSON.stringify({
          event: "fcm_relay_error",
          message: err instanceof Error ? err.message : "unknown",
        }),
      );
      return jsonResponse({ error: "Internal push relay error" }, 500);
    }
  },
} satisfies ExportedHandler<Env>;
