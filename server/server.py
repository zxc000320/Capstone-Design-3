from flask import Flask, request, jsonify
from Crypto.PublicKey import RSA
from Crypto.Cipher import AES, PKCS1_v1_5
from Crypto.Hash import SHA256
from Crypto.Util.Padding import unpad
import base64, json, hmac, hashlib, csv, os, random, datetime

app = Flask(__name__)

CSV_FILE = 'test_memory.csv'
BALANCE_FILE = 'bank_balance.csv'
LOG_FILE = 'server_log.csv'
HMAC_SECRET = b"my_hmac_secret_2025"

# 🔐 개인키 로딩
with open("private.pem", "rb") as f:
    private_key = RSA.import_key(f.read())

# 📁 파일 없으면 헤더 생성
if not os.path.exists(CSV_FILE):
    with open(CSV_FILE, mode='w', newline='', encoding='utf-8-sig') as f:
        csv.writer(f).writerow(['storeName', 'amount', 'timestamp', 'number'])

if not os.path.exists(BALANCE_FILE):
    with open(BALANCE_FILE, mode='w', newline='', encoding='utf-8-sig') as f:
        csv.DictWriter(f, fieldnames=['name', 'total']).writeheader()

if not os.path.exists(LOG_FILE):
    with open(LOG_FILE, mode='w', newline='', encoding='utf-8-sig') as f:
        csv.writer(f).writerow(['received_time', 'client_ip', 'plain_text', 'status'])

def log_request(ip, plain_text, status):
    with open(LOG_FILE, mode='a', newline='', encoding='utf-8-sig') as f:
        writer = csv.writer(f)
        writer.writerow([
            datetime.datetime.now().strftime('%Y-%m-%d %H:%M:%S'),
            ip,
            plain_text,
            status
        ])

@app.route('/', methods=['POST'])
def receive_encrypted():
    client_ip = request.remote_addr
    plain = ""
    try:
        payload = request.get_json(force=True)
        key_b64 = payload.get("aes_key")
        data_b64 = payload.get("data")
        hash_b64 = payload.get("hash")
        hmac_recv = payload.get("hmac")

        # ✅ HMAC 검증
        hmac_input = key_b64 + data_b64
        hmac_check = base64.b64encode(hmac.new(HMAC_SECRET, hmac_input.encode(), hashlib.sha256).digest()).decode()
        if hmac_check != hmac_recv:
            log_request(client_ip, plain, "HMAC 오류")
            return "HMAC 오류", 400

        # ✅ AES 키 복호화
        encrypted_key = base64.b64decode(key_b64)
        decrypted_key_iv = PKCS1_v1_5.new(private_key).decrypt(encrypted_key, None)
        if not decrypted_key_iv or len(decrypted_key_iv) != 32:
            log_request(client_ip, plain, "AES 키 복호화 실패")
            return "AES 키 복호화 실패", 400
        aes_key = decrypted_key_iv[:16]
        aes_iv = decrypted_key_iv[16:]

        # ✅ AES 복호화
        encrypted_data = base64.b64decode(data_b64)
        aes_cipher = AES.new(aes_key, AES.MODE_CBC, aes_iv)
        plain = unpad(aes_cipher.decrypt(encrypted_data), AES.block_size).decode("utf-8")

        # ✅ 해시 검증
        calc_hash = SHA256.new(plain.encode()).digest()
        if calc_hash != base64.b64decode(hash_b64):
            log_request(client_ip, plain, "해시 불일치")
            return "해시 불일치", 400

        # ✅ JSON 파싱
        parsed_json = json.loads(plain)
        storeName = parsed_json.get('storeName')
        amount = parsed_json.get('amount')
        timestamp = parsed_json.get('timestamp')
        number = random.randint(0, 255)

        # ✅ CSV 저장
        with open(CSV_FILE, mode='a', newline='', encoding='utf-8-sig') as f:
            csv.writer(f).writerow([storeName, amount, timestamp, number])

        log_request(client_ip, plain, "success")
        return jsonify({
            'status': 'success',
            'message': '복호화 및 저장 완료',
            'number': number
        }), 200

    except Exception as e:
        log_request(client_ip, plain, f"예외: {str(e)}")
        return jsonify({'status': 'error', 'message': str(e)}), 400

@app.route('/<int:number>', methods=['POST'])
def process_number(number):
    try:
        matched_row = None

        with open(CSV_FILE, mode='r', encoding='utf-8-sig') as f:
            reader = csv.DictReader(f)
            for row in reader:
                if str(row['number']) == str(number):
                    matched_row = row
                    break

        if not matched_row:
            return jsonify({'status': 'error', 'message': 'Number not found'}), 404

        store_name = matched_row['storeName']
        amount = float(matched_row['amount'])

        data = request.get_json()
        consumer_name = data.get('consumer_name')
        if not consumer_name:
            return jsonify({'status': 'error', 'message': 'consumer_name not provided'}), 400

        updated_store = False
        updated_consumer = False
        rows = []

        with open(BALANCE_FILE, mode='r', encoding='utf-8-sig') as f:
            rows = list(csv.DictReader(f))

        for row in rows:
            if row['name'] == store_name:
                row['total'] = str(float(row['total']) + amount)
                updated_store = True
            elif row['name'] == consumer_name:
                row['total'] = str(float(row['total']) - amount)
                updated_consumer = True

        if not updated_store:
            rows.append({'name': store_name, 'total': str(amount)})
        if not updated_consumer:
            rows.append({'name': consumer_name, 'total': str(-amount)})

        with open(BALANCE_FILE, mode='w', newline='', encoding='utf-8-sig') as f:
            writer = csv.DictWriter(f, fieldnames=['name', 'total'])
            writer.writeheader()
            writer.writerows(rows)

        return jsonify({
            'status': 'success',
            'storeName': store_name,
            'consumerName': consumer_name,
            'amountAdded': amount,
            'amountDeducted': amount
        }), 200

    except Exception as e:
        return jsonify({'status': 'error', 'message': str(e)}), 400

if __name__ == '__main__':
    app.run(host='0.0.0.0', port=80)
