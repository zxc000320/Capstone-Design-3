import requests, base64, time, json, hmac, hashlib
from Crypto.PublicKey import RSA
from Crypto.Cipher import AES, PKCS1_v1_5
from Crypto.Signature import pkcs1_15
from Crypto.Random import get_random_bytes
from Crypto.Hash import SHA256
from Crypto.Util.Padding import pad

# 서버 공개키 (AES 키 암호화용)
with open("public.pem", "rb") as f:
    rsa_public_key = RSA.import_key(f.read())

# 서명용 개인키
with open("sign_private.pem", "rb") as f:
    sign_private_key = RSA.import_key(f.read())

# HMAC 키 (서버와 동일해야 함)
HMAC_SECRET = b"CHANGE_ME_HMAC_SECRET"  # 직접 정한 HMAC 비밀키로 바꾸세요 (서버와 동일해야 함)

# 보낼 평문 데이터 (key=value&key2=value2 형태)
plaintext = "id=20250001&name=홍길동&score=95"

# 1. AES 키 및 IV 생성
aes_key = get_random_bytes(16)
aes_iv = get_random_bytes(16)
cipher_aes = AES.new(aes_key, AES.MODE_CBC, aes_iv)
encrypted_data = cipher_aes.encrypt(pad(plaintext.encode(), AES.block_size))

# 2. AES 키+IV를 RSA로 암호화
rsa_cipher = PKCS1_v1_5.new(rsa_public_key)
encrypted_key_iv = rsa_cipher.encrypt(aes_key + aes_iv)

# 3. 해시 생성
hash_obj = SHA256.new(plaintext.encode())

# 4. 서명 생성
signature = pkcs1_15.new(sign_private_key).sign(hash_obj)

# 5. 타임스탬프 및 HMAC 생성
timestamp = int(time.time() * 1000)
data_for_hmac = base64.b64encode(encrypted_key_iv).decode() + \
                 base64.b64encode(encrypted_data).decode() + str(timestamp)
hmac_value = base64.b64encode(hmac.new(HMAC_SECRET, data_for_hmac.encode(), hashlib.sha256).digest()).decode()

# 6. 서버로 전송할 페이로드 구성
payload = {
    "aes_key": base64.b64encode(encrypted_key_iv).decode(),
    "data": base64.b64encode(encrypted_data).decode(),
    "hash": base64.b64encode(hash_obj.digest()).decode(),
    "signature": base64.b64encode(signature).decode(),
    "timestamp": timestamp,
    "hmac": hmac_value
}

# 7. 서버에 전송
url = "http://127.0.0.1:5000/receive"
res = requests.post(url, json=payload)
print("서버 응답:", res.status_code)
print("응답 내용:", res.text)