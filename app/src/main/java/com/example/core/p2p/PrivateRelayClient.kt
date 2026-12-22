package com.example.core.p2p

import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.net.URLEncoder

data class RelayPushEnvelope(
    val id: String,
    val mailboxId: String,
    val senderTag: String,
    val recipientTag: String,
    val encryptedPayload: String,
    val createdAt: Long
)

data class RelayPullItem(
    val id: String,
    val encryptedPayload: String,
    val createdAt: Long
)

/**
 * HTTP/HTTPS client for the optional self-hosted Private Relay (الوسيط الخاص).
 * Only sends and pulls E2EE ciphertext packets encrypted with ParanoiaC4Cipher;
 * plaintext messages, keys, and user names never leave the devices.
 */
object PrivateRelayClient {

    private const val CONNECT_TIMEOUT_MS = 6_000
    private const val READ_TIMEOUT_MS = 10_000
    private const val MAX_PUSH_BODY_BYTES = 25 * 1024 * 1024
    private const val MAX_PULL_RESPONSE_BYTES = 30 * 1024 * 1024
    private const val MAX_DRAIN_BYTES = 256 * 1024
    private const val MAX_ACK_IDS_PER_REQUEST = 500
    private const val MAX_URL_LENGTH = 512

    fun normalizeAndValidateBaseUrl(rawUrl: String): String? {
        val trimmed = rawUrl.trim().trimEnd('/')
        if (trimmed.isBlank() || trimmed.length > MAX_URL_LENGTH) return null
        if (trimmed.any { it.isWhitespace() || it.code < 0x20 || it.code == 0x7F }) return null
        return runCatching {
            val uri = URI(trimmed)
            val scheme = uri.scheme?.lowercase().orEmpty()
            if (uri.rawUserInfo != null || uri.userInfo != null) return@runCatching null
            if (uri.rawQuery != null || uri.rawFragment != null) return@runCatching null
            if (uri.port != -1 && uri.port !in 1..65535) return@runCatching null
            val path = uri.rawPath.orEmpty()
            if (path.contains("..")) return@runCatching null
            val host = uri.host?.trim()?.trim('[', ']').orEmpty()
            if (host.isBlank() || host.any { it.isWhitespace() || it.code < 0x20 || it.code == 0x7F }) {
                return@runCatching null
            }
            when (scheme) {
                "https" -> trimmed
                "http" -> if (isPrivateOrLocalHost(host)) trimmed else null
                else -> null
            }
        }.getOrNull()
    }

    internal fun isPrivateOrLocalHost(host: String): Boolean {
        val h = host.trim().lowercase().trim('[', ']')
        if (h.isBlank()) return false
        if (h == "localhost" || h == "::1" || h == "0:0:0:0:0:0:0:1" || h.endsWith(".local")) return true
        if (h.contains(':')) {
            // IPv6 link-local (fe80::/10) or unique local (fc00::/7)
            return h.startsWith("fe80:") || h.startsWith("fc") || h.startsWith("fd")
        }
        val parts = h.split('.')
        if (parts.size != 4) return false
        for (part in parts) {
            if (part.isEmpty() || part.length > 3 || !part.all { it in '0'..'9' }) return false
            if (part.length > 1 && part[0] == '0') return false
        }
        val o0 = parts[0].toIntOrNull() ?: return false
        val o1 = parts[1].toIntOrNull() ?: return false
        val o2 = parts[2].toIntOrNull() ?: return false
        val o3 = parts[3].toIntOrNull() ?: return false
        if (o0 !in 0..255 || o1 !in 0..255 || o2 !in 0..255 || o3 !in 0..255) return false
        return o0 == 127 ||
            o0 == 10 ||
            (o0 == 172 && o1 in 16..31) ||
            (o0 == 192 && o1 == 168) ||
            (o0 == 100 && o1 in 64..127) ||
            (o0 == 169 && o1 == 254)
    }

    fun checkHealth(rawBaseUrl: String, authToken: String = ""): Result<String> {
        val baseUrl = normalizeAndValidateBaseUrl(rawBaseUrl)
            ?: return Result.failure(IllegalArgumentException("Invalid relay URL (use https://, or http:// only for local/ZeroTier hosts)"))
        return runCatching {
            val conn = openConnection("$baseUrl/api/v1/relay/health", "GET", authToken)
            try {
                val code = conn.responseCode
                drainStream(if (code >= 400) conn.errorStream else conn.inputStream)
                when (code) {
                    in 200..299 -> "HTTP $code"
                    in 300..399 -> error("Redirects blocked (HTTP $code)")
                    else -> error("HTTP $code")
                }
            } finally {
                conn.disconnect()
            }
        }
    }

    fun pushEnvelope(
        rawBaseUrl: String,
        authToken: String,
        envelope: RelayPushEnvelope
    ): Boolean {
        val baseUrl = normalizeAndValidateBaseUrl(rawBaseUrl) ?: return false
        if (
            envelope.id.isBlank() ||
            envelope.mailboxId.isBlank() ||
            envelope.senderTag.isBlank() ||
            envelope.recipientTag.isBlank() ||
            envelope.encryptedPayload.isBlank()
        ) return false
        return runCatching {
            val bodyBytes = JSONObject().apply {
                put("id", envelope.id.trim())
                put("mailboxId", envelope.mailboxId.trim())
                put("senderTag", envelope.senderTag.trim())
                put("recipientTag", envelope.recipientTag.trim())
                put("encryptedPayload", envelope.encryptedPayload)
                put("createdAt", envelope.createdAt)
            }.toString().toByteArray(Charsets.UTF_8)
            if (bodyBytes.size > MAX_PUSH_BODY_BYTES) return false

            val conn = openConnection("$baseUrl/api/v1/relay/push", "POST", authToken)
            try {
                conn.doOutput = true
                conn.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                conn.setFixedLengthStreamingMode(bodyBytes.size)
                conn.outputStream.use { it.write(bodyBytes) }
                val code = conn.responseCode
                drainStream(if (code >= 400) conn.errorStream else conn.inputStream)
                code in 200..299
            } finally {
                conn.disconnect()
            }
        }.getOrDefault(false)
    }

    fun pullEnvelopes(
        rawBaseUrl: String,
        authToken: String,
        mailboxId: String,
        recipientTag: String
    ): List<RelayPullItem> {
        val baseUrl = normalizeAndValidateBaseUrl(rawBaseUrl) ?: return emptyList()
        val cleanMailbox = mailboxId.trim()
        val cleanRecipient = recipientTag.trim()
        if (cleanMailbox.isBlank() || cleanRecipient.isBlank()) return emptyList()
        return runCatching {
            val mbEnc = URLEncoder.encode(cleanMailbox, "UTF-8")
            val rcEnc = URLEncoder.encode(cleanRecipient, "UTF-8")
            val conn = openConnection(
                "$baseUrl/api/v1/relay/pull?mailbox=$mbEnc&recipient=$rcEnc",
                "GET",
                authToken
            )
            try {
                val code = conn.responseCode
                if (code !in 200..299) {
                    drainStream(if (code >= 400) conn.errorStream else conn.inputStream)
                    return emptyList()
                }
                val raw = readTextWithLimit(conn.inputStream, MAX_PULL_RESPONSE_BYTES) ?: return emptyList()
                if (raw.isBlank()) return emptyList()
                val obj = JSONObject(raw)
                val arr = obj.optJSONArray("items") ?: return emptyList()
                val out = ArrayList<RelayPullItem>(arr.length())
                for (i in 0 until arr.length()) {
                    val item = arr.optJSONObject(i) ?: continue
                    val id = item.optString("id").trim()
                    val payload = item.optString("encryptedPayload").trim()
                    val createdAt = item.optLong("createdAt", 0L)
                    if (id.isNotEmpty() && payload.isNotEmpty()) {
                        out += RelayPullItem(id = id, encryptedPayload = payload, createdAt = createdAt)
                    }
                }
                out
            } finally {
                conn.disconnect()
            }
        }.getOrDefault(emptyList())
    }

    fun ackEnvelopes(
        rawBaseUrl: String,
        authToken: String,
        mailboxId: String,
        recipientTag: String,
        ids: List<String>
    ): Boolean {
        val baseUrl = normalizeAndValidateBaseUrl(rawBaseUrl) ?: return false
        val cleanMailbox = mailboxId.trim()
        val cleanRecipient = recipientTag.trim()
        val cleanIds = ids.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        if (cleanIds.isEmpty() || cleanMailbox.isBlank() || cleanRecipient.isBlank()) return false
        return cleanIds.chunked(MAX_ACK_IDS_PER_REQUEST).all { batch ->
            runCatching {
                val bodyBytes = JSONObject().apply {
                    put("mailboxId", cleanMailbox)
                    put("recipientTag", cleanRecipient)
                    put("ids", JSONArray(batch))
                }.toString().toByteArray(Charsets.UTF_8)
                val conn = openConnection("$baseUrl/api/v1/relay/ack", "POST", authToken)
                try {
                    conn.doOutput = true
                    conn.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                    conn.setFixedLengthStreamingMode(bodyBytes.size)
                    conn.outputStream.use { it.write(bodyBytes) }
                    val code = conn.responseCode
                    drainStream(if (code >= 400) conn.errorStream else conn.inputStream)
                    code in 200..299
                } finally {
                    conn.disconnect()
                }
            }.getOrDefault(false)
        }
    }

    private fun openConnection(urlStr: String, method: String, authToken: String): HttpURLConnection {
        if (authToken.any { it == '\r' || it == '\n' || it == '\u0000' }) {
            throw IllegalArgumentException("Relay token contains invalid control characters")
        }
        return (URL(urlStr).openConnection() as HttpURLConnection).apply {
            requestMethod = method
            instanceFollowRedirects = false
            useCaches = false
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            setRequestProperty("Accept", "application/json")
            setRequestProperty("Cache-Control", "no-store")
            val cleanToken = authToken.trim()
            if (cleanToken.isNotEmpty()) {
                setRequestProperty("Authorization", "Bearer $cleanToken")
            }
        }
    }

    private fun readTextWithLimit(stream: java.io.InputStream?, maxBytes: Int): String? {
        if (stream == null) return ""
        return stream.use { input ->
            val out = java.io.ByteArrayOutputStream()
            val buf = ByteArray(8192)
            var total = 0
            while (true) {
                val read = input.read(buf)
                if (read == -1) break
                total += read
                if (total > maxBytes) return null
                out.write(buf, 0, read)
            }
            out.toString(Charsets.UTF_8.name())
        }
    }

    private fun drainStream(stream: java.io.InputStream?) {
        runCatching {
            stream?.use { input ->
                val buf = ByteArray(8192)
                var total = 0
                while (total < MAX_DRAIN_BYTES) {
                    val read = input.read(buf)
                    if (read == -1) break
                    total += read
                }
            }
        }
    }

    const val SELF_HOSTED_RELAY_REFERENCE_SCRIPT = """// baynana-private-relay.js (Node.js 18+ - Zero dependencies)
// Run: PORT=8787 RELAY_TOKEN=your_strong_secret node baynana-private-relay.js
// Optional env: HOST=127.0.0.1 (recommended behind Nginx/Caddy HTTPS) | STORE_FILE=... | MAX_PER_MAILBOX=500
const http = require('http');
const fs = require('fs');
const path = require('path');
const crypto = require('crypto');

const parsedPort = Number(process.env.PORT || 8787);
const PORT = Number.isInteger(parsedPort) && parsedPort >= 1 && parsedPort <= 65535 ? parsedPort : 8787;
const HOST = (process.env.HOST || '0.0.0.0').trim();
const TOKEN = (process.env.RELAY_TOKEN || '').trim();
const STORE_FILE = process.env.STORE_FILE ? path.resolve(process.env.STORE_FILE) : path.join(__dirname, 'relay_store.json');
const MAX_BODY_BYTES = 25 * 1024 * 1024;
const MAX_PER_MAILBOX = Math.max(10, Number(process.env.MAX_PER_MAILBOX || 500));
const MAX_AGE_MS = 30 * 24 * 60 * 60 * 1000;
const HEX_TAG_RE = /^[a-f0-9]{16,64}$/i;
const ID_RE = /^[a-zA-Z0-9._-]{1,128}$/;

if (!TOKEN) {
  console.warn('[WARN] RELAY_TOKEN is empty. Set a strong RELAY_TOKEN before exposing this relay.');
}

const EXPECTED_AUTH_DIGEST = TOKEN
  ? crypto.createHash('sha256').update('Bearer ' + TOKEN, 'utf8').digest()
  : null;

function isAuthorized(req) {
  if (!EXPECTED_AUTH_DIGEST) return true;
  const header = typeof req.headers.authorization === 'string' ? req.headers.authorization : '';
  const actualDigest = crypto.createHash('sha256').update(header, 'utf8').digest();
  return crypto.timingSafeEqual(actualDigest, EXPECTED_AUTH_DIGEST);
}

function createEmptyStore() {
  return Object.create(null);
}

function loadStore() {
  const safe = createEmptyStore();
  try {
    const raw = JSON.parse(fs.readFileSync(STORE_FILE, 'utf8'));
    if (raw && typeof raw === 'object' && !Array.isArray(raw)) {
      for (const key of Object.keys(raw)) {
        if (key === '__proto__' || key === 'constructor' || key === 'prototype') continue;
        const list = raw[key];
        if (!Array.isArray(list)) continue;
        safe[key] = list.filter(x => x && typeof x.id === 'string' && typeof x.encryptedPayload === 'string');
      }
    }
  } catch {}
  return safe;
}

let store = loadStore();

function pruneExpired() {
  const cutoff = Date.now() - MAX_AGE_MS;
  let changed = false;
  for (const key of Object.keys(store)) {
    const list = store[key];
    const filtered = list.filter(x => (Number(x.createdAt) || 0) >= cutoff);
    if (filtered.length !== list.length) {
      changed = true;
      if (filtered.length === 0) delete store[key];
      else store[key] = filtered;
    }
  }
  return changed;
}

function save() {
  const tmpFile = STORE_FILE + '.tmp';
  fs.writeFileSync(tmpFile, JSON.stringify(store), { encoding: 'utf8', mode: 0o600 });
  fs.renameSync(tmpFile, STORE_FILE);
}

function sendJson(res, statusCode, payload) {
  res.statusCode = statusCode;
  res.end(JSON.stringify(payload));
}

function makeKey(mailboxId, recipientTag) {
  if (typeof mailboxId !== 'string' || typeof recipientTag !== 'string') return null;
  if (!HEX_TAG_RE.test(mailboxId) || !HEX_TAG_RE.test(recipientTag)) return null;
  return mailboxId.toLowerCase() + ':' + recipientTag.toLowerCase();
}

function readJsonBody(req) {
  return new Promise((resolve, reject) => {
    const chunks = [];
    let total = 0;
    let settled = false;
    const fail = (status, code) => {
      if (settled) return;
      settled = true;
      const err = new Error(code);
      err.status = status;
      reject(err);
    };
    req.on('data', c => {
      total += c.length;
      if (total > MAX_BODY_BYTES) {
        req.destroy();
        return fail(413, 'payload_too_large');
      }
      chunks.push(c);
    });
    req.on('end', () => {
      if (settled) return;
      settled = true;
      try {
        const text = Buffer.concat(chunks).toString('utf8');
        const parsed = JSON.parse(text);
        if (!parsed || typeof parsed !== 'object' || Array.isArray(parsed)) {
          const err = new Error('invalid_json');
          err.status = 400;
          return reject(err);
        }
        resolve(parsed);
      } catch {
        const err = new Error('invalid_json');
        err.status = 400;
        reject(err);
      }
    });
    req.on('error', () => fail(400, 'read_error'));
  });
}

const server = http.createServer(async (req, res) => {
  res.setHeader('Content-Type', 'application/json; charset=utf-8');
  res.setHeader('X-Content-Type-Options', 'nosniff');
  res.setHeader('Cache-Control', 'no-store');

  if (!isAuthorized(req)) {
    return sendJson(res, 401, { error: 'unauthorized' });
  }

  let u;
  try {
    u = new URL(req.url || '/', 'http://localhost');
  } catch {
    return sendJson(res, 400, { error: 'bad_url' });
  }

  try {
    if (req.method === 'GET' && u.pathname === '/api/v1/relay/health') {
      return sendJson(res, 200, { ok: true });
    }
    if (req.method === 'POST' && u.pathname === '/api/v1/relay/push') {
      const item = await readJsonBody(req);
      const key = makeKey(item.mailboxId, item.recipientTag);
      const id = typeof item.id === 'string' ? item.id.trim() : '';
      const payload = typeof item.encryptedPayload === 'string' ? item.encryptedPayload : '';
      const createdAt = Number.isFinite(Number(item.createdAt)) && Number(item.createdAt) > 0
        ? Number(item.createdAt)
        : Date.now();
      if (!key || !ID_RE.test(id) || !payload) {
        return sendJson(res, 400, { error: 'invalid_envelope' });
      }
      pruneExpired();
      const list = store[key] || [];
      if (!list.some(x => x.id === id)) {
        if (list.length >= MAX_PER_MAILBOX) {
          return sendJson(res, 429, { error: 'mailbox_full' });
        }
        list.push({ id, encryptedPayload: payload, createdAt });
        store[key] = list;
        save();
      }
      return sendJson(res, 200, { ok: true });
    }
    if (req.method === 'GET' && u.pathname === '/api/v1/relay/pull') {
      const key = makeKey(u.searchParams.get('mailbox') || '', u.searchParams.get('recipient') || '');
      if (!key) {
        return sendJson(res, 400, { error: 'invalid_query' });
      }
      if (pruneExpired()) save();
      return sendJson(res, 200, { items: store[key] || [] });
    }
    if (req.method === 'POST' && u.pathname === '/api/v1/relay/ack') {
      const body = await readJsonBody(req);
      const key = makeKey(body.mailboxId, body.recipientTag);
      if (!key || !Array.isArray(body.ids) || body.ids.length > MAX_PER_MAILBOX) {
        return sendJson(res, 400, { error: 'invalid_ack' });
      }
      const ackSet = new Set(body.ids.filter(x => typeof x === 'string' && ID_RE.test(x.trim())).map(x => x.trim()));
      const current = store[key] || [];
      const next = current.filter(x => !ackSet.has(x.id));
      if (next.length !== current.length) {
        if (next.length === 0) delete store[key];
        else store[key] = next;
        save();
      }
      return sendJson(res, 200, { ok: true });
    }
    return sendJson(res, 404, { error: 'not_found' });
  } catch (err) {
    const status = err && Number.isInteger(err.status) ? err.status : 500;
    const code = err && typeof err.message === 'string' && status < 500 ? err.message : 'server_error';
    return sendJson(res, status, { error: code });
  }
});

server.headersTimeout = 10000;
server.requestTimeout = 30000;
server.listen(PORT, HOST, () => console.log('Baynana Private Relay listening on ' + HOST + ':' + PORT));
['SIGINT', 'SIGTERM'].forEach(sig => process.on(sig, () => server.close(() => process.exit(0))));"""
}
