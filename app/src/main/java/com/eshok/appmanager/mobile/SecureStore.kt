package com.eshok.appmanager.mobile

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

class SecureStore(context: Context) {
 private val prefs = context.getSharedPreferences("eshok_mobile_secure", Context.MODE_PRIVATE)
 private val alias = "eshok_app_manager_session_v1"
 private fun key(): SecretKey {
  val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
  (ks.getKey(alias, null) as? SecretKey)?.let { return it }
  return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").run {
   init(KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
    .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
    .setRandomizedEncryptionRequired(true).build())
   generateKey()
  }
 }
 fun putSecret(name: String, value: String) {
  val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, key()) }
  val packed = cipher.iv + cipher.doFinal(value.toByteArray(Charsets.UTF_8))
  prefs.edit().putString(name, Base64.encodeToString(packed, Base64.NO_WRAP)).apply()
 }
 fun getSecret(name: String): String? = runCatching {
  val packed = Base64.decode(prefs.getString(name, null) ?: return null, Base64.NO_WRAP)
  val cipher = Cipher.getInstance("AES/GCM/NoPadding")
  cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, packed.copyOfRange(0, 12)))
  String(cipher.doFinal(packed.copyOfRange(12, packed.size)), Charsets.UTF_8)
 }.getOrNull()
 fun putText(name: String, value: String) { prefs.edit().putString(name, value).apply() }
 fun getText(name: String, fallback: String = "") = prefs.getString(name, fallback) ?: fallback
 fun clearSession() { prefs.edit().remove("access_token").remove("expires_at").remove("username").apply() }
}
