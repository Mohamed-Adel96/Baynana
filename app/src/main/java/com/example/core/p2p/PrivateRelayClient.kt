package com.example.core.p2p

import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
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

    fun normalizeAndValidateBaseUrl(rawUrl: String): String? {
        val trimmed = rawUrl.trim().trimEnd('/')
        if (trimmed.isBlank()) return null
        return runCatching {
            val uri = URI(trimmed)
            val scheme = uri.scheme?.lowercase().orEmpty()
            val host = uri.host?.trim()?.trim('[', ']').orEmpty()
            if (host.isBlank()) return@runCatching null
            when (scheme) {
                "https" -> trimmed
                "http" -> if (isPrivateOrLocalHost(host)) trimmed else null
                else -> null
            }
        }.getOrNull()
    }

    internal fun isPrivateOrLocalHost(host: String): Boolean {
        val h = host.trim().lowercase().trim('[', ']')
        if (h == "localhost" || h == "::1" || h.endsWith(".local")) return true
        val parts = h.split('.')
        if (parts.size != 4) return false
        val o0 = parts[0].toIntOrNull() ?: return false
        val o1 = parts[1].toIntOrNull() ?: return false
        val o2 = parts[2].toIntOrNull() ?: return false
        val o3 = parts[3].toIntOrNull() ?: return false
        if (o0 !in 0..255 || o1 !in 0..255 || o2 !in 0..255 || o3 !in 0..255) return false
        return o0 == 127 ||
            o0 == 10 ||
            (o0 == 172 && o1 in 16..31) ||
            (o0 == 192 && o1 == 168) ||
            (o0 == 100 && o1 in 64..127)
    }

    fun checkHealth(rawBaseUrl: String, authToken: String = ""): Result<String> {
        val baseUrl = normalizeAndValidateBaseUrl(rawBaseUrl)
            ?: return Result.failure(IllegalArgumentException("Invalid relay URL (must start with http:// or https://)"))
        return runCatching {
            val conn = openConnection("$baseUrl/api/v1/relay/health", "GET", authToken)
            try {
                val code = conn.responseCode
                if (code in 200..299) {
                    "HTTP $code"
                } else {
                    error("HTTP $code")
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
        return runCatching {
            val conn = openConnection("$baseUrl/api/v1/relay/push", "POST", authToken)
            try {
                conn.doOutput = true
                conn.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                val body = JSONObject().apply {
                    put("id", envelope.id)
                    put("mailboxId", envelope.mailboxId)
                    put("senderTag", envelope.senderTag)
                    put("recipientTag", envelope.recipientTag)
                    put("encryptedPayload", envelope.encryptedPayload)
                    put("createdAt", envelope.createdAt)
                }.toString()
                conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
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
        if (mailboxId.isBlank() || recipientTag.isBlank()) return emptyList()
        return runCatching {
            val mbEnc = URLEncoder.encode(mailboxId, "UTF-8")
            val rcEnc = URLEncoder.encode(recipientTag, "UTF-8")
            val conn = openConnection(
                "$baseUrl/api/v1/relay/pull?mailbox=$mbEnc&recipient=$rcEnc",
                "GET",
                authToken
            )
            try {
                val code = conn.responseCode
                if (code !in 200..299) {
                    drainStream(conn.errorStream)
                    return emptyList()
                }
                val raw = conn.inputStream?.use {
                    BufferedReader(InputStreamReader(it, Charsets.UTF_8)).readText()
                }.orEmpty()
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
        if (ids.isEmpty() || mailboxId.isBlank() || recipientTag.isBlank()) return false
        return runCatching {
            val conn = openConnection("$baseUrl/api/v1/relay/ack", "POST", authToken)
            try {
                conn.doOutput = true
                conn.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                val body = JSONObject().apply {
                    put("mailboxId", mailboxId)
                    put("recipientTag", recipientTag)
                    put("ids", JSONArray(ids))
                }.toString()
                conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
                val code = conn.responseCode
                drainStream(if (code >= 400) conn.errorStream else conn.inputStream)
                code in 200..299
            } finally {
                conn.disconnect()
            }
        }.getOrDefault(false)
    }

    private fun openConnection(urlStr: String, method: String, authToken: String): HttpURLConnection {
        return (URL(urlStr).openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            setRequestProperty("Accept", "application/json")
            val cleanToken = authToken.trim()
            if (cleanToken.isNotEmpty()) {
                setRequestProperty("Authorization", "Bearer $cleanToken")
            }
        }
    }

    private fun drainStream(stream: java.io.InputStream?) {
        runCatching { stream?.use { it.readBytes() } }
    }

    const val SELF_HOSTED_RELAY_REFERENCE_SCRIPT = """// baynana-private-relay.js (Node.js 18+ - Zero dependencies)
// Run on your own PC/VPS/ZeroTier node: PORT=8787 RELAY_TOKEN=your_secret node baynana-private-relay.js
const http = require('http');
const fs = require('fs');
const path = require('path');

const PORT = Number(process.env.PORT || 8787);
const TOKEN = (process.env.RELAY_TOKEN || '').trim();
const STORE_FILE = path.join(__dirname, 'relay_store.json');

let store = {};
try { store = JSON.parse(fs.readFileSync(STORE_FILE, 'utf8')); } catch {}
const save = () => fs.writeFileSync(STORE_FILE, JSON.stringify(store));

function readBody(req) {
  return new Promise((resolve, reject) => {
    const chunks = [];
    let total = 0;
    req.on('data', c => {
      total += c.length;
      if (total > 25 * 1024 * 1024) return reject(new Error('Too large'));
      chunks.push(c);
    });
    req.on('end', () => resolve(Buffer.concat(chunks).toString('utf8')));
    req.on('error', reject);
  });
}

http.createServer(async (req, res) => {
  res.setHeader('Content-Type', 'application/json');
  if (TOKEN && req.headers.authorization !== 'Bearer ' + TOKEN) {
    res.statusCode = 401;
    return res.end('{"error":"unauthorized"}');
  }
  const u = new URL(req.url, 'http://localhost');
  if (req.method === 'GET' && u.pathname === '/api/v1/relay/health') {
    return res.end('{"ok":true}');
  }
  if (req.method === 'POST' && u.pathname === '/api/v1/relay/push') {
    const item = JSON.parse(await readBody(req));
    const key = item.mailboxId + ':' + item.recipientTag;
    store[key] = store[key] || [];
    if (!store[key].some(x => x.id === item.id)) {
      store[key].push({ id: item.id, encryptedPayload: item.encryptedPayload, createdAt: item.createdAt });
      save();
    }
    return res.end('{"ok":true}');
  }
  if (req.method === 'GET' && u.pathname === '/api/v1/relay/pull') {
    const key = (u.searchParams.get('mailbox') || '') + ':' + (u.searchParams.get('recipient') || '');
    return res.end(JSON.stringify({ items: store[key] || [] }));
  }
  if (req.method === 'POST' && u.pathname === '/api/v1/relay/ack') {
    const { mailboxId, recipientTag, ids } = JSON.parse(await readBody(req));
    const key = mailboxId + ':' + recipientTag;
    const ackSet = new Set(ids || []);
    store[key] = (store[key] || []).filter(x => !ackSet.has(x.id));
    save();
    return res.end('{"ok":true}');
  }
  res.statusCode = 404;
  res.end('{"error":"not_found"}');
}).listen(PORT, '0.0.0.0', () => console.log('Baynana Private Relay listening on port', PORT));"""
}
