import encryptions.test_encryption;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.security.PublicKey;

import java.net.URL;

    public class Main {
        public static void main(String[] args) throws Exception {

            String baseDir = System.getProperty("user.dir");

            // AES 키
            Path aesKeyPath = Paths.get(baseDir, "encryptions", "aes_key.pem");
            byte[] key = test_encryption.loadKeyFromPEM(aesKeyPath.toString());

            // 랜덤 IV
            byte[] iv = test_encryption.generateRandomIV();

            // RSA 공개키
            Path pubKeyPath = Paths.get(baseDir, "encryptions", "public_key.pem");
            PublicKey rsaPubKey = test_encryption.loadRSAPublicKey(pubKeyPath.toString());

            // HMAC 공유 키
            Path hmacPath = Paths.get(baseDir, "encryptions", "hmac_key.pem");
            String hmacSecret = new String(Files.readAllBytes(hmacPath), "UTF-8");

            // 암호화
            String json = test_encryption.encrypt("서버로 보낼 평문입니다.", key, iv, rsaPubKey, hmacSecret);

            
            // 출력
            sendToServer(json);
        }

        // 🔁 서버 전송 함수
    public static void sendToServer(String jsonPayload) {
        try {
            URL url = new URL("http://localhost:5000/receive");
            HttpURLConnection con = (HttpURLConnection) url.openConnection();
            con.setRequestMethod("POST");
            con.setRequestProperty("Content-Type", "application/json; utf-8");
            con.setDoOutput(true);

            try (OutputStream os = con.getOutputStream()) {
                byte[] input = jsonPayload.getBytes(StandardCharsets.UTF_8);
                os.write(input, 0, input.length);
            }

            int responseCode = con.getResponseCode();
            System.out.println("[서버 응답 코드] " + responseCode);

            try (BufferedReader br = new BufferedReader(
                    new InputStreamReader(con.getInputStream(), StandardCharsets.UTF_8))) {
                StringBuilder response = new StringBuilder();
                String line;
                while ((line = br.readLine()) != null) {
                    response.append(line.trim());
                }
                System.out.println("[서버 응답 본문] " + response);
            }
        } catch (Exception e) {
            System.out.println("❌ 서버 전송 오류: " + e.getMessage());
        }
    }
    }
