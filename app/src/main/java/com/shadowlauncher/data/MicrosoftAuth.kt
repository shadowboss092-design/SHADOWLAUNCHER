package com.shadowlauncher.data

import android.content.Context
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import kotlinx.coroutines.delay
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException

data class Account(val uuid: String, val name: String, val mcToken: String, val expiresAt: Long, val msRefresh: String)
data class DeviceCode(val userCode: String, val verificationUri: String, val deviceCode: String, val interval: Int, val expiresIn: Int)

class AuthException(msg: String) : IOException(msg)

/**
 * Official Microsoft -> Xbox Live -> XSTS -> Minecraft Services chain using the OAuth *device code* flow:
 * the user signs in on microsoft.com. The launcher never sees a password. Tokens stay on-device.
 */
object MicrosoftAuth {
    private const val TENANT = "https://login.microsoftonline.com/consumers/oauth2/v2.0"
    private const val SCOPE = "XboxLive.signin offline_access"

    fun requestDeviceCode(clientId: String): DeviceCode {
        val r = Http.form("$TENANT/devicecode", mapOf("client_id" to clientId, "scope" to SCOPE))
        if (r.code != 200) throw AuthException("Could not start sign-in (HTTP ${r.code}). Check MS_CLIENT_ID.")
        val o = JSONObject(r.body)
        return DeviceCode(o.getString("user_code"), o.getString("verification_uri"), o.getString("device_code"), o.optInt("interval", 5), o.optInt("expires_in", 900))
    }

    suspend fun pollForToken(clientId: String, dc: DeviceCode): Pair<String, String> {
        val deadline = System.currentTimeMillis() + dc.expiresIn * 1000L
        var interval = dc.interval
        while (System.currentTimeMillis() < deadline) {
            delay(interval * 1000L)
            val r = Http.form("$TENANT/token", mapOf(
                "grant_type" to "urn:ietf:params:oauth:grant-type:device_code",
                "client_id" to clientId, "device_code" to dc.deviceCode))
            val o = JSONObject(r.body)
            if (r.code == 200) return o.getString("access_token") to o.getString("refresh_token")
            when (o.optString("error")) {
                "authorization_pending" -> Unit
                "slow_down" -> interval += 5
                else -> throw AuthException("Sign-in failed: ${o.optString("error_description", o.optString("error"))}")
            }
        }
        throw AuthException("Sign-in code expired. Try again.")
    }

    fun refresh(clientId: String, refreshToken: String): Account {
        val r = Http.form("$TENANT/token", mapOf("grant_type" to "refresh_token", "client_id" to clientId, "refresh_token" to refreshToken, "scope" to SCOPE))
        if (r.code != 200) throw AuthException("Session expired — please sign in again.")
        val o = JSONObject(r.body)
        return fullLogin(o.getString("access_token"), o.optString("refresh_token", refreshToken))
    }

    fun fullLogin(msAccess: String, msRefresh: String): Account {
        val xbl = Http.request("https://user.auth.xboxlive.com/user/authenticate", "POST", body = JSONObject()
            .put("Properties", JSONObject().put("AuthMethod", "RPS").put("SiteName", "user.auth.xboxlive.com").put("RpsTicket", "d=$msAccess"))
            .put("RelyingParty", "http://auth.xboxlive.com").put("TokenType", "JWT").toString())
        if (xbl.code != 200) throw AuthException("Xbox Live sign-in failed (HTTP ${xbl.code}).")
        val xblJ = JSONObject(xbl.body)
        val xblToken = xblJ.getString("Token")

        val xsts = Http.request("https://xsts.auth.xboxlive.com/xsts/authorize", "POST", body = JSONObject()
            .put("Properties", JSONObject().put("SandboxId", "RETAIL").put("UserTokens", JSONArray().put(xblToken)))
            .put("RelyingParty", "rp://api.minecraftservices.com/").put("TokenType", "JWT").toString())
        if (xsts.code != 200) {
            val msg = when (runCatching { JSONObject(xsts.body).optLong("XErr") }.getOrDefault(0L)) {
                2148916233L -> "This Microsoft account has no Xbox profile. Create one at xbox.com first."
                2148916235L -> "Xbox Live is not available in your country/region."
                2148916238L -> "Child accounts must be added to a Microsoft Family before playing."
                else -> "Xbox authorization failed (HTTP ${xsts.code})."
            }
            throw AuthException(msg)
        }
        val xstsJ = JSONObject(xsts.body)
        val uhs = xstsJ.getJSONObject("DisplayClaims").getJSONArray("xui").getJSONObject(0).getString("uhs")

        val mc = Http.request("https://api.minecraftservices.com/authentication/login_with_xbox", "POST",
            body = JSONObject().put("identityToken", "XBL3.0 x=$uhs;${xstsJ.getString("Token")}").toString())
        if (mc.code != 200) throw AuthException("Minecraft services login failed (HTTP ${mc.code}).")
        val mcJ = JSONObject(mc.body)
        val token = mcJ.getString("access_token")

        val prof = Http.request("https://api.minecraftservices.com/minecraft/profile", headers = mapOf("Authorization" to "Bearer $token"))
        if (prof.code == 404) throw AuthException("This account does not own Minecraft: Java Edition. Buy it at minecraft.net — the launcher has no offline/cracked mode.")
        if (prof.code != 200) throw AuthException("Could not load Minecraft profile (HTTP ${prof.code}).")
        val p = JSONObject(prof.body)
        return Account(p.getString("id"), p.getString("name"), token, System.currentTimeMillis() + mcJ.optLong("expires_in", 86400) * 1000, msRefresh)
    }
}

/** Accounts live in Android-Keystore-backed EncryptedSharedPreferences. Nothing is sent anywhere but Microsoft/Mojang. */
class AccountStore(ctx: Context) {
    private val sp = EncryptedSharedPreferences.create(
        ctx, "shadow_accounts",
        MasterKey.Builder(ctx).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build(),
        EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
        EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM)

    fun all(): List<Account> = runCatching {
        val a = JSONArray(sp.getString("list", "[]"))
        (0 until a.length()).map { val o = a.getJSONObject(it); Account(o.getString("u"), o.getString("n"), o.getString("t"), o.getLong("e"), o.getString("r")) }
    }.getOrDefault(emptyList())

    fun activeUuid(): String? = sp.getString("active", null)
    fun active(): Account? = all().let { l -> l.firstOrNull { it.uuid == activeUuid() } ?: l.firstOrNull() }

    fun upsert(a: Account) {
        val l = all().filter { it.uuid != a.uuid } + a
        write(l); sp.edit().putString("active", a.uuid).apply()
    }
    fun setActive(uuid: String) { sp.edit().putString("active", uuid).apply() }
    fun remove(uuid: String) { write(all().filter { it.uuid != uuid }) }

    private fun write(l: List<Account>) {
        val a = JSONArray()
        l.forEach { a.put(JSONObject().put("u", it.uuid).put("n", it.name).put("t", it.mcToken).put("e", it.expiresAt).put("r", it.msRefresh)) }
        sp.edit().putString("list", a.toString()).apply()
    }
}
