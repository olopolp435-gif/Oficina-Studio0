package com.example.mcp

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.net.InetAddress
import java.net.URI
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.concurrent.ConcurrentHashMap
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Cryptographic token management, Keystore-backed encrypted persistence, constant-time auth checks,
 * per-client sliding-window rate limiting, and HTTPS public URL validation (anti-SSRF).
 * Never prints, logs, or returns raw tokens in errors or audit records.
 */
class McpSecurityStore(context: Context) {

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val secureRandom = SecureRandom()
    private val rateWindows = ConcurrentHashMap<String, ArrayDeque<Long>>()

    @Volatile private var cachedToken: String? = null
    @Volatile private var cachedHash: ByteArray? = null

    init {
        val hashHex = prefs.getString(KEY_TOKEN_HASH, null)
        if (!hashHex.isNullOrBlank()) {
            cachedHash = hexToBytes(hashHex)
        }
        val enc = prefs.getString(KEY_TOKEN_ENC, null)
        val iv = prefs.getString(KEY_TOKEN_IV, null)
        if (!enc.isNullOrBlank() && !iv.isNullOrBlank()) {
            cachedToken = decryptWithKeystore(enc, iv)
        }
        if (cachedHash == null) {
            rotateToken()
        }
    }

    fun hasToken(): Boolean = cachedHash != null

    fun tokenCreatedAtMs(): Long = prefs.getLong(KEY_TOKEN_CREATED, 0L)

    fun maskedToken(): String {
        val t = cachedToken
        return if (t != null && t.length > 12) {
            "f3d_mcp_••••••${t.takeLast(4)}"
        } else {
            val tail = prefs.getString(KEY_TOKEN_TAIL, "••••") ?: "••••"
            "f3d_mcp_••••••$tail"
        }
    }

    /** Returns the full token strictly when user explicitly taps Copy or Reveal. */
    fun peekTokenForUser(): String? = cachedToken

    /** Generates a new 256-bit cryptographically secure Bearer token and invalidates the previous one. */
    fun rotateToken(): String {
        val bytes = ByteArray(32)
        secureRandom.nextBytes(bytes)
        val encoded = base64UrlNoPad(bytes)
        val token = "f3d_mcp_$encoded"
        val hash = sha256(token)
        val tail = token.takeLast(4)
        val now = System.currentTimeMillis()

        val editor = prefs.edit()
            .putString(KEY_TOKEN_HASH, bytesToHex(hash))
            .putString(KEY_TOKEN_TAIL, tail)
            .putLong(KEY_TOKEN_CREATED, now)

        val encrypted = encryptWithKeystore(token)
        if (encrypted != null) {
            editor.putString(KEY_TOKEN_ENC, encrypted.first)
            editor.putString(KEY_TOKEN_IV, encrypted.second)
        } else {
            editor.remove(KEY_TOKEN_ENC)
            editor.remove(KEY_TOKEN_IV)
        }
        editor.apply()

        cachedToken = token
        cachedHash = hash
        rateWindows.clear()
        return token
    }

    fun revokeToken() {
        cachedToken = null
        cachedHash = null
        rateWindows.clear()
        prefs.edit()
            .remove(KEY_TOKEN_HASH)
            .remove(KEY_TOKEN_ENC)
            .remove(KEY_TOKEN_IV)
            .remove(KEY_TOKEN_TAIL)
            .putLong(KEY_TOKEN_CREATED, 0L)
            .apply()
    }

    /** Constant-time SHA-256 verification to eliminate timing side channels. */
    fun verifyBearerToken(candidate: String?): Boolean {
        val expected = cachedHash ?: return false
        if (candidate.isNullOrBlank()) return false
        val clean = candidate.trim()
        val actual = sha256(clean)
        return MessageDigest.isEqual(expected, actual)
    }

    fun checkRateLimit(clientKey: String, limitPerMinute: Int): Boolean {
        val limit = limitPerMinute.coerceIn(5, 600)
        val now = System.currentTimeMillis()
        val windowStart = now - 60_000L
        val deque = rateWindows.getOrPut(clientKey) { ArrayDeque() }
        synchronized(deque) {
            while (deque.isNotEmpty() && deque.first() < windowStart) {
                deque.removeFirst()
            }
            if (deque.size >= limit) return false
            deque.addLast(now)
            return true
        }
    }

    fun loadConfig(): McpServerConfig {
        val permsRaw = prefs.getStringSet(KEY_DEFAULT_PERMS, null)
        val perms = if (permsRaw != null) {
            permsRaw.mapNotNull { name -> McpPermission.entries.firstOrNull { it.name == name } }.toSet()
        } else McpPermission.defaultSafeSet
        return McpServerConfig(
            enabled = prefs.getBoolean(KEY_ENABLED, false),
            port = prefs.getInt(KEY_PORT, 8765).coerceIn(1024, 65535),
            publicHttpsUrl = prefs.getString(KEY_PUBLIC_URL, "") ?: "",
            requireDestructiveConfirm = prefs.getBoolean(KEY_REQUIRE_CONFIRM, true),
            allowLocalhostOnly = prefs.getBoolean(KEY_LOCALHOST_ONLY, false),
            rateLimitPerMinute = prefs.getInt(KEY_RATE_LIMIT, 60).coerceIn(5, 600),
            defaultPermissions = perms
        )
    }

    fun saveConfig(config: McpServerConfig) {
        prefs.edit()
            .putBoolean(KEY_ENABLED, config.enabled)
            .putInt(KEY_PORT, config.port.coerceIn(1024, 65535))
            .putString(KEY_PUBLIC_URL, config.publicHttpsUrl.trim())
            .putBoolean(KEY_REQUIRE_CONFIRM, config.requireDestructiveConfirm)
            .putBoolean(KEY_LOCALHOST_ONLY, config.allowLocalhostOnly)
            .putInt(KEY_RATE_LIMIT, config.rateLimitPerMinute.coerceIn(5, 600))
            .putStringSet(KEY_DEFAULT_PERMS, config.defaultPermissions.map { it.name }.toSet())
            .apply()
    }

    /** Validates that a user-configured public tunnel endpoint uses HTTPS and isn't an internal/metadata address. */
    fun validatePublicHttpsUrl(rawUrl: String): Result<URI> {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty()) return Result.failure(IllegalArgumentException("Informe uma URL HTTPS pública."))
        val uri = try {
            URI(trimmed)
        } catch (_: Exception) {
            return Result.failure(IllegalArgumentException("URL inválida."))
        }
        if (uri.scheme?.lowercase() != "https") {
            return Result.failure(IllegalArgumentException("A URL pública precisa usar HTTPS seguro."))
        }
        val host = uri.host?.lowercase()?.takeIf { it.isNotBlank() }
            ?: return Result.failure(IllegalArgumentException("Host ausente na URL."))
        if (host == "localhost" || host.endsWith(".local")) {
            return Result.failure(IllegalArgumentException("Use um domínio público HTTPS (não localhost/.local)."))
        }
        try {
            val addrs = InetAddress.getAllByName(host)
            for (addr in addrs) {
                val ip = addr.hostAddress ?: continue
                if (addr.isLoopbackAddress || addr.isLinkLocalAddress || addr.isSiteLocalAddress || addr.isAnyLocalAddress || ip == "169.254.169.254") {
                    return Result.failure(IllegalArgumentException("O host resolve para um endereço privado/interno ($ip)."))
                }
            }
        } catch (_: Exception) {
            // Leave resolution check to the actual HTTPS connection step with clear error
        }
        return Result.success(uri)
    }

    /** Sanitizes text before storing in audit logs so credentials never leak. */
    fun sanitizeForLog(raw: String): String =
        raw.replace(Regex("f3d_mcp_[A-Za-z0-9_-]+"), "f3d_mcp_[OCULTO]")
            .replace(Regex("Bearer\\s+[A-Za-z0-9._-]+", RegexOption.IGNORE_CASE), "Bearer [OCULTO]")
            .take(260)

    private fun sha256(value: String): ByteArray =
        MessageDigest.getInstance("SHA-256").digest(value.toByteArray(Charsets.UTF_8))

    private fun base64UrlNoPad(bytes: ByteArray): String =
        try {
            Base64.encodeToString(bytes, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
        } catch (_: Throwable) {
            java.util.Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
        }

    private fun getOrCreateKey(): SecretKey? = try {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        val existing = ks.getKey(KEYSTORE_ALIAS, null) as? SecretKey
        if (existing != null) existing else {
            val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
            val spec = KeyGenParameterSpec.Builder(
                KEYSTORE_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
            gen.init(spec)
            gen.generateKey()
        }
    } catch (_: Throwable) {
        null
    }

    private fun encryptWithKeystore(plain: String): Pair<String, String>? = try {
        val key = getOrCreateKey() ?: return null
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key)
        val enc = cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
        val encB64 = Base64.encodeToString(enc, Base64.NO_WRAP)
        val ivB64 = Base64.encodeToString(cipher.iv, Base64.NO_WRAP)
        encB64 to ivB64
    } catch (_: Throwable) {
        null
    }

    private fun decryptWithKeystore(encB64: String, ivB64: String): String? = try {
        val key = getOrCreateKey() ?: return null
        val enc = Base64.decode(encB64, Base64.NO_WRAP)
        val iv = Base64.decode(ivB64, Base64.NO_WRAP)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv))
        String(cipher.doFinal(enc), Charsets.UTF_8)
    } catch (_: Throwable) {
        null
    }

    private fun bytesToHex(bytes: ByteArray): String =
        bytes.joinToString("") { "%02x".format(it) }

    private fun hexToBytes(hex: String): ByteArray {
        val out = ByteArray(hex.length / 2)
        for (i in out.indices) {
            out[i] = hex.substring(i * 2, i * 2 + 2).toInt(16).toByte()
        }
        return out
    }

    companion object {
        private const val PREFS_NAME = "forge3d_mcp_security_prefs"
        private const val KEYSTORE_ALIAS = "forge3d_mcp_token_aes"
        private const val KEY_TOKEN_HASH = "token_hash_sha256"
        private const val KEY_TOKEN_ENC = "token_enc"
        private const val KEY_TOKEN_IV = "token_iv"
        private const val KEY_TOKEN_TAIL = "token_tail"
        private const val KEY_TOKEN_CREATED = "token_created_ms"
        private const val KEY_ENABLED = "mcp_enabled"
        private const val KEY_PORT = "mcp_port"
        private const val KEY_PUBLIC_URL = "mcp_public_url"
        private const val KEY_REQUIRE_CONFIRM = "mcp_require_confirm"
        private const val KEY_LOCALHOST_ONLY = "mcp_localhost_only"
        private const val KEY_RATE_LIMIT = "mcp_rate_limit"
        private const val KEY_DEFAULT_PERMS = "mcp_default_perms"
    }
}
