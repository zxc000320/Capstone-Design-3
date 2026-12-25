from flask import Flask, request, jsonify
from Crypto.PublicKey import RSA
from Crypto.Cipher import AES, PKCS1_v1_5
from Crypto.Hash import SHA256
from Crypto.Util.Padding import unpad
import base64, json, time, hmac, hashlib
import csv
from datetime import datetime
import os

app = Flask(__name__)

# 키 로딩
# 🔐 서버 RSA 개인키 (AES 키 복호화용)
with open("decryption/private_key.pem", "rb") as f:
    private_key = RSA.import_key(f.read())

# 🧪 HMAC 비밀키
with open("decryption/hmac_key.pem", "r", encoding="utf-8") as f:
    HMAC_SECRET = f.read().strip().encode("utf-8")

@app.route("/receive", methods=["POST"])
def receive():
    try:
        payload = json.loads(request.data.decode("utf-8"))

        timestamp = int(payload.get("timestamp", 0))
        now = int(time.time() * 1000)
        if abs(now - timestamp) > 300000:
            return "시간 초과", 400

        key_b64 = payload.get("aes_key")
        data_b64 = payload.get("data")
        hash_b64 = payload.get("hash")
        hmac_recv = payload.get("hmac")

        hmac_check = base64.b64encode(
            hmac.new(HMAC_SECRET, (key_b64 + data_b64 + str(timestamp)).encode(), hashlib.sha256).digest()
        ).decode()

        if hmac_check != hmac_recv:
            return "HMAC 오류", 400

        encrypted_key_bytes = base64.b64decode(key_b64)
        decrypted_key_iv = PKCS1_v1_5.new(private_key).decrypt(encrypted_key_bytes, None)
        if not decrypted_key_iv or len(decrypted_key_iv) != 32:
            return "AES 키 복호화 실패", 400

        aes_key, aes_iv = decrypted_key_iv[:16], decrypted_key_iv[16:]
        encrypted_data = base64.b64decode(data_b64)
        aes_cipher = AES.new(aes_key, AES.MODE_CBC, aes_iv)
        plain = unpad(aes_cipher.decrypt(encrypted_data), AES.block_size).decode("utf-8")

        # 해시 검증
        hash_expected = base64.b64decode(hash_b64)
        calc_hash = SHA256.new(plain.encode())
        if calc_hash.digest() != hash_expected:
            return "해시 불일치", 400

        # 서명 검증 생략됨

        # CSV 저장
        client_ip = request.remote_addr
        with open("result.csv", "a", newline='', encoding="utf-8") as f_csv:
            writer = csv.writer(f_csv)
            writer.writerow([datetime.now(), client_ip, plain])

        # 로그 저장 경로 설정
        log_path = os.path.join(os.path.dirname(__file__), "log.txt")
        with open(log_path, "a", encoding="utf-8") as f_log:
            f_log.write(f"=== [{datetime.now()}] ===\n")
            f_log.write(f"클라이언트: {client_ip}\n")
            f_log.write(f"복호화된 평문: {plain}\n")
            f_log.write(f"타임스탬프: {timestamp}\n\n")

        # 콘솔 출력
        print("\n[복호화된 평문 전체]")
        print(plain)

        print("\n[항목별 파싱 결과]")
        for part in plain.split("&"):
            if "=" in part:
                k, v = part.split("=", 1)
                print(f" - {k}: {v}")

        print(f"\n[로그 저장됨] 👉 {log_path}\n")

        return json.dumps({
            "message": f"✅ 초기 검증 성공: {plain}"
        }), 200

    except Exception as e:
        try:
            log_path = os.path.join(os.path.dirname(__file__), "log.txt")
            with open(log_path, "a", encoding="utf-8") as f_log:
                f_log.write(f"=== [{datetime.now()}] ===\n")
                f_log.write(f"요청 처리 중 오류 발생\n")
                f_log.write(f"에러: {str(e)}\n\n")
        except:
            pass
        print("[서버 오류]", e)
        return "오류", 500

@app.route("/results", methods=["GET"])
def show_results():
    response_data = {
        "parsed_results": [],
        "log": ""
    }

    # CSV 내용 파싱
    if os.path.exists("result.csv"):
        try:
            with open("result.csv", "r", encoding="utf-8") as f_csv:
                reader = csv.reader(f_csv)
                for row in reader:
                    parsed = {"timestamp": row[0], "client_ip": row[1]}
                    fields = row[2].split("&")
                    for field in fields:
                        if "=" in field:
                            k, v = field.split("=", 1)
                            parsed[k] = v
                    response_data["parsed_results"].append(parsed)
        except Exception as e:
            response_data["parsed_results"].append({"error": f"CSV 읽기 실패: {str(e)}"})

    # 로그 내용 추가
    log_path = os.path.join(os.path.dirname(__file__), "log.txt")
    if os.path.exists(log_path):
        try:
            with open(log_path, "r", encoding="utf-8") as f_log:
                response_data["log"] = f_log.read()
        except Exception as e:
            response_data["log"] = f"로그 읽기 실패: {str(e)}"

    return jsonify(response_data), 200

if __name__ == "__main__":
    app.run(host="0.0.0.0", port=5000)





