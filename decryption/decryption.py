from flask import Flask, request
from Crypto.PublicKey import RSA
from Crypto.Cipher import AES, PKCS1_v1_5
from Crypto.Hash import SHA256
from Crypto.Util.Padding import unpad
import base64, json, time, hmac, hashlib

app = Flask(__name__)

# 🔐 서버 RSA 개인키 (AES 키 복호화용)
with open("decryption/private_key.pem", "rb") as f:
    private_key = RSA.import_key(f.read())

# 🧪 HMAC 비밀키
with open("decryption/hmac_key.pem", "r", encoding="utf-8") as f:
    HMAC_SECRET = f.read().strip().encode("utf-8")

@app.route("/receive", methods=["POST"])
def receive():
    try:
        # 📦 JSON 데이터 수신
        payload = json.loads(request.data.decode("utf-8"))

        # ⏱️ 타임스탬프 확인 (5분 유효)
        timestamp = int(payload.get("timestamp", 0))
        now = int(time.time() * 1000)
        if abs(now - timestamp) > 300000:
            return "⏳ 타임스탬프 만료", 400

        # 🔎 파라미터 추출
        key_b64 = payload.get("encrypted_key_iv")
        data_b64 = payload.get("cipher")
        hash_b64 = payload.get("hash")
        hmac_recv = payload.get("hmac")

        if not all([key_b64, data_b64, hash_b64, hmac_recv]):
            return "❌ 누락된 필드", 400

        # ✅ HMAC 검증
        hmac_check = base64.b64encode(
            hmac.new(HMAC_SECRET, (key_b64 + data_b64 + str(timestamp)).encode(), hashlib.sha256).digest()
        ).decode()
        if hmac_check != hmac_recv:
            return "🔒 HMAC 불일치", 400

        # 🔓 AES 키 + IV 복호화
        try:
            decrypted_key_iv = PKCS1_v1_5.new(private_key).decrypt(base64.b64decode(key_b64), None)
        except Exception as e:
            print("❌ RSA 디코딩 오류:", e)
            return f"❌ RSA 디코딩 오류: {e}", 400

        if not decrypted_key_iv or len(decrypted_key_iv) != 32:
            print("❌ RSA 복호화 결과 길이:", len(decrypted_key_iv) if decrypted_key_iv else 'None')
            return "❌ RSA 복호화 실패 - 잘못된 키 길이", 400

        aes_key, aes_iv = decrypted_key_iv[:16], decrypted_key_iv[16:]

        print("[AES Key (hex)]", aes_key.hex())
        print("[AES IV  (hex)]", aes_iv.hex())

        # 🔓 AES 복호화
        try:
            encrypted_data = base64.b64decode(data_b64)
            aes_cipher = AES.new(aes_key, AES.MODE_CBC, aes_iv)
            decrypted = aes_cipher.decrypt(encrypted_data)
            plain = unpad(decrypted, AES.block_size).decode("utf-8")
        except ValueError as e:
            print("❌ AES 복호화 패딩 오류:", e)
            return f"❌ AES 복호화 패딩 오류: {e}", 400
        except Exception as e:
            print("❌ AES 복호화 실패:", e)
            return f"❌ AES 복호화 실패: {e}", 400

        # 📄 평문 출력
        print("\n[복호화된 평문]")
        print(plain)

        # 🧾 항목별 추출
        print("\n[데이터 파싱]")
        for part in plain.split("&"):
            if "=" in part:
                k, v = part.split("=", 1)
                print(f" - {k.strip()}: {v.strip()}")
            else:
                print(f" - {part.strip()}")

        # 🔐 해시 검증
        expected_hash = base64.b64decode(hash_b64)
        actual_hash = SHA256.new(plain.encode()).digest()
        if expected_hash != actual_hash:
            print("⚠️ 해시 값 불일치")
            return "⚠️ 해시 검증 실패", 400

        return json.dumps({
            "message": f"✅ 성공: {plain}"
        }), 200

    except Exception as e:
        print("[서버 전체 오류]", e)
        return "서버 오류", 500

# ▶️ 실행
if __name__ == "__main__":
    app.run(host="0.0.0.0", port=5000)
