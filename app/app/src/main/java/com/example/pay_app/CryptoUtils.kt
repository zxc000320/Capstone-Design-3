package com.example.pay_app

import android.content.Context
import android.util.Base64
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.nio.charset.StandardCharsets
import java.security.KeyFactory
import java.security.MessageDigest
import java.security.PublicKey
import java.security.SecureRandom
import java.security.spec.X509EncodedKeySpec
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

object CryptoUtils {

    // ⚠ 서버 .env의 HMAC_SECRET과 똑같이 맞춰야 함
    // 현재 Qr_Server.py 기본값: "my_hmac_secret_2025"
    private const val HMAC_SECRET = "my_hmac_secret_2025"

    // res/raw/public.pem 에서 RSA 공개키 읽어서 PublicKey 객체로 변환
    private fun loadPublicKey(context: Context): PublicKey {
        val input = context.resources.openRawResource(R.raw.rsa_public)
        val pem = BufferedReader(InputStreamReader(input)).use { br ->
            br.readText()
        }

        // -----BEGIN PUBLIC KEY-----, 공백, 개행 제거
        val cleanPem = pem
            .replace("-----BEGIN PUBLIC KEY-----", "")
            .replace("-----END PUBLIC KEY-----", "")
            .replace("\\s".toRegex(), "")

        val decoded = Base64.decode(cleanPem, Base64.DEFAULT)
        val keySpec = X509EncodedKeySpec(decoded)
        val kf = KeyFactory.getInstance("RSA")
        return kf.generatePublic(keySpec)
    }

    // 🧠 여기서 storeName + amount 를 받아서
    // 서버가 요구하는 EncryptedRequest로 바꿔줌
    fun buildEncryptedRequest(
        context: Context,
        storeName: String,
        amount: Int
    ): EncryptedRequest {

        // 1) 평문 JSON 만들기
        val timestamp = System.currentTimeMillis() / 1000L  // 초 단위
        val nonce = UUID.randomUUID().toString()

        val plainObj = JSONObject().apply {
            put("storeName", storeName)
            put("amount", amount)
            put("timestamp", timestamp)
            put("nonce", nonce)
        }

        val plainText = plainObj.toString()
        val plainBytes = plainText.toByteArray(StandardCharsets.UTF_8)

        // 2) AES 키, IV 생성 (각 16바이트)
        val random = SecureRandom()
        val aesKey = ByteArray(16)
        val iv = ByteArray(16)
        random.nextBytes(aesKey)
        random.nextBytes(iv)

        // 3) 평문을 AES-128-CBC + PKCS5Padding 으로 암호화 → data
        val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding")
        val secretKey = SecretKeySpec(aesKey, "AES")
        val ivSpec = IvParameterSpec(iv)
        cipher.init(Cipher.ENCRYPT_MODE, secretKey, ivSpec)

        val encryptedBytes = cipher.doFinal(plainBytes)
        val dataB64 = Base64.encodeToString(encryptedBytes, Base64.NO_WRAP)

        // 4) (AES_KEY + IV) 32바이트를 RSA 공개키로 암호화 → aes_key
        val keyPlusIv = aesKey + iv
        val publicKey = loadPublicKey(context)
        val rsa = Cipher.getInstance("RSA/ECB/PKCS1Padding")
        rsa.init(Cipher.ENCRYPT_MODE, publicKey)
        val encryptedKey = rsa.doFinal(keyPlusIv)
        val keyB64 = Base64.encodeToString(encryptedKey, Base64.NO_WRAP)

        // 5) 평문에 대해 SHA-256 해시 → hash
        val digest = MessageDigest.getInstance("SHA-256")
        val hashBytes = digest.digest(plainBytes)
        val hashB64 = Base64.encodeToString(hashBytes, Base64.NO_WRAP)

        // 6) HMAC-SHA256( key = HMAC_SECRET, message = keyB64 + dataB64 ) → hmac
        val mac = Mac.getInstance("HmacSHA256")
        val keySpec = SecretKeySpec(
            HMAC_SECRET.toByteArray(StandardCharsets.UTF_8),
            "HmacSHA256"
        )
        mac.init(keySpec)
        val toSign = (keyB64 + dataB64).toByteArray(StandardCharsets.UTF_8)
        val hmacBytes = mac.doFinal(toSign)
        val hmacB64 = Base64.encodeToString(hmacBytes, Base64.NO_WRAP)

        // 7) 서버에 보낼 최종 바디
        return EncryptedRequest(
            aes_key = keyB64,
            data = dataB64,
            hash = hashB64,
            hmac = hmacB64
        )
    }
}
