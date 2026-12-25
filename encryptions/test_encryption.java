package encryptions;

import java.nio.file.Files;
import java.nio.file.Paths;
import java.security.*;
import java.security.spec.*;
import java.util.Base64;
import javax.crypto.*;
import javax.crypto.spec.*;
import org.json.JSONObject;

//컴파일만 잘하면 문제없음

public class test_encryption {

    // ▶ AES + RSA + HMAC 기반으로 평문을 암호화하고 JSON 형태로 반환
    public static String encrypt(String plainText, byte[] key, byte[] iv, PublicKey rsaPubKey, String hmacSecret) throws Exception {

        // AES 암호화 설정 (CBC 모드 + PKCS5Padding)
        Cipher cipher = Cipher.getInstance("AES/CBC/PKCS5Padding");
        SecretKeySpec keySpec = new SecretKeySpec(key, "AES");
        IvParameterSpec ivSpec = new IvParameterSpec(iv);
        cipher.init(Cipher.ENCRYPT_MODE, keySpec, ivSpec);

        // 평문을 암호화 → 암호문 바이트 배열
        byte[] encrypted = cipher.doFinal(plainText.getBytes("UTF-8"));

        // 암호문을 Base64로 인코딩
        String cipherBase64 = Base64.getEncoder().encodeToString(encrypted);

        // AES 키(16) + IV(16) → 하나로 묶은 뒤 RSA 공개키로 암호화
        byte[] keyAndIv = new byte[32];
        System.arraycopy(key, 0, keyAndIv, 0, 16);
        System.arraycopy(iv, 0, keyAndIv, 16, 16);
        String encryptedKeyIv = encryptRSA(keyAndIv, rsaPubKey);

        // 평문의 SHA-256 해시값 계산
        String hashBase64 = sha256(plainText);

        // 타임스탬프 생성
        long timestamp = System.currentTimeMillis();

        // HMAC 생성
        String hmac = generateHMAC(encryptedKeyIv + cipherBase64 + timestamp, hmacSecret);

        // JSON 객체 구성
        JSONObject json = new JSONObject();
        json.put("cipher", cipherBase64);
        json.put("encrypted_key_iv", encryptedKeyIv);
        json.put("hash", hashBase64);
        json.put("timestamp", timestamp);
        json.put("hmac", hmac);
        
        System.out.println("[평문 SHA-256 해시 (Base64)] " + hashBase64);


        return json.toString(2); // 예쁘게 출력
    }

    // ▶ HMAC SHA-256 생성 함수 (공유 비밀키 사용)
    public static String generateHMAC(String data, String secret) throws Exception {
        SecretKeySpec keySpec = new SecretKeySpec(secret.getBytes("UTF-8"), "HmacSHA256");
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(keySpec);
        byte[] hmacBytes = mac.doFinal(data.getBytes("UTF-8"));
        return Base64.getEncoder().encodeToString(hmacBytes);
    }

    // ▶ SHA-256 해시 생성 함수
    public static String sha256(String input) throws Exception {
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        byte[] hashBytes = digest.digest(input.getBytes("UTF-8"));
        return Base64.getEncoder().encodeToString(hashBytes);
    }

    // ▶ PEM 형식의 RSA 공개키 로딩 함수
    public static PublicKey loadRSAPublicKey(String filename) throws Exception {
        String keyPem = new String(Files.readAllBytes(Paths.get(filename)))
                .replace("-----BEGIN PUBLIC KEY-----", "")
                .replace("-----END PUBLIC KEY-----", "")
                .replaceAll("\\s+", "");
        byte[] decoded = Base64.getDecoder().decode(keyPem);
        X509EncodedKeySpec spec = new X509EncodedKeySpec(decoded);
        return KeyFactory.getInstance("RSA").generatePublic(spec);
    }

    // ▶ RSA 공개키로 바이트 데이터를 암호화 (AES 키 + IV 보호용)
    public static String encryptRSA(byte[] data, PublicKey publicKey) throws Exception {
        Cipher cipher = Cipher.getInstance("RSA/ECB/PKCS1Padding");
        cipher.init(Cipher.ENCRYPT_MODE, publicKey);
        byte[] encrypted = cipher.doFinal(data);
        return Base64.getEncoder().encodeToString(encrypted);
    }

    // ▶ 무작위 IV (16바이트) 생성 함수
    public static byte[] generateRandomIV() {
        byte[] iv = new byte[16];
        new SecureRandom().nextBytes(iv);
        return iv;
    }

    // ▶ PEM 텍스트에 저장된 HEX 키 값을 byte[]로 변환하여 로드
    public static byte[] loadKeyFromPEM(String pemFilePath) throws Exception {
        String hexKey = new String(Files.readAllBytes(Paths.get(pemFilePath))).trim();
        return hexStringToByteArray(hexKey);
    }

    // ▶ HEX 문자열을 byte 배열로 변환
    public static byte[] hexStringToByteArray(String hex) {
        int len = hex.length();
        byte[] data = new byte[len / 2];
        for (int i = 0; i < len; i += 2) {
            data[i / 2] = (byte) ((Character.digit(hex.charAt(i), 16) << 4)
                                + Character.digit(hex.charAt(i + 1), 16));
        }
        return data;
    }
}
