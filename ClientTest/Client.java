import org.json.JSONObject;

import javax.crypto.Cipher;
import javax.crypto.Mac;
import javax.crypto.SecretKey;
import javax.crypto.spec.IvParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.io.FileInputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.security.spec.X509EncodedKeySpec;
import java.util.Base64;
import java.util.Scanner;

public class Client {
    public static void main(String[] args) throws Exception {
        // 서버 공개키 불러오기
        byte[] publicKeyBytes;
        try (FileInputStream fis = new FileInputStream("public.pem")) {
            publicKeyBytes = fis.readAllBytes();
        }

        String publicKeyPem = new String(publicKeyBytes, StandardCharsets.UTF_8)
                .replace("-----BEGIN PUBLIC KEY-----", "")
                .replace("-----END PUBLIC KEY-----", "")
                .replaceAll("\\s", "");
        byte[] decodedKey = Base64.getDecoder().decode(publicKeyPem);
        KeyFactory keyFactory = KeyFactory.getInstance("RSA");
        PublicKey rsaPublicKey = keyFactory.generatePublic(new X509EncodedKeySpec(decodedKey));

        // AES 키 및 IV 생성
        SecureRandom random = new SecureRandom();
        byte[] aesKey = new byte[16];
        byte[] aesIv = new byte[16];
        random.nextBytes(aesKey);
        random.nextBytes(aesIv);

        // 평문 데이터
        String plainText = "name=홍길동&age=23&job=학생";
        byte[] plainBytes = plainText.getBytes(StandardCharsets.UTF_8);

        // AES 암호화
        SecretKey secretKey = new SecretKeySpec(aesKey, "AES");
        Cipher aesCipher = Cipher.getInstance("AES/CBC/PKCS5Padding");
        aesCipher.init(Cipher.ENCRYPT_MODE, secretKey, new IvParameterSpec(aesIv));
        byte[] encryptedData = aesCipher.doFinal(plainBytes);

        // SHA-256 해시
        MessageDigest sha256 = MessageDigest.getInstance("SHA-256");
        byte[] hash = sha256.digest(plainBytes);

        // AES 키+IV → RSA 암호화
        Cipher rsaCipher = Cipher.getInstance("RSA/ECB/PKCS1Padding");
        rsaCipher.init(Cipher.ENCRYPT_MODE, rsaPublicKey);
        byte[] keyAndIv = new byte[32];
        System.arraycopy(aesKey, 0, keyAndIv, 0, 16);
        System.arraycopy(aesIv, 0, keyAndIv, 16, 16);
        byte[] encryptedKey = rsaCipher.doFinal(keyAndIv);

        // 타임스탬프
        long timestamp = System.currentTimeMillis();

        // HMAC 생성
        String hmacKey = "CHANGE_ME_HMAC_SECRET"; // 직접 정한 HMAC 비밀키로 바꾸세요 (서버와 동일해야 함)
        Mac hmac = Mac.getInstance("HmacSHA256");
        hmac.init(new SecretKeySpec(hmacKey.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        String hmacInput = Base64.getEncoder().encodeToString(encryptedKey)
                + Base64.getEncoder().encodeToString(encryptedData)
                + timestamp;
        byte[] hmacBytes = hmac.doFinal(hmacInput.getBytes(StandardCharsets.UTF_8));

        // JSON 생성
        JSONObject json = new JSONObject();
        json.put("aes_key", Base64.getEncoder().encodeToString(encryptedKey));
        json.put("data", Base64.getEncoder().encodeToString(encryptedData));
        json.put("hash", Base64.getEncoder().encodeToString(hash));
        json.put("hmac", Base64.getEncoder().encodeToString(hmacBytes));
        json.put("timestamp", timestamp);

        // 서버로 전송
        URL url = new URL("http://localhost:5000/receive"); // 필요 시 ngrok 주소로 수정
        HttpURLConnection conn = (HttpURLConnection) url.openConnection();
        conn.setDoOutput(true);
        conn.setRequestMethod("POST");
        conn.setRequestProperty("Content-Type", "application/json; utf-8");

        conn.getOutputStream().write(json.toString().getBytes(StandardCharsets.UTF_8));
        conn.getOutputStream().flush();

        // 응답 처리
        int code = conn.getResponseCode();
        Scanner scanner = new Scanner(
                code == 200 ? conn.getInputStream() : conn.getErrorStream()
        );
        while (scanner.hasNextLine()) {
            System.out.println(scanner.nextLine());
        }
        scanner.close();
        conn.disconnect();
    }
}
