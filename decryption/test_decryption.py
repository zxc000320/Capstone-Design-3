import json
import base64
from Crypto.Cipher import AES, PKCS1_v1_5
from Crypto.Util.Padding import unpad
from Crypto.PublicKey import RSA

# 🔐 RSA 개인키 로드 함수
def load_private_key(path: str) -> RSA.RsaKey:
    with open(path, 'rb') as f:
        return RSA.import_key(f.read())

# 🔓 RSA로 암호화된 AES 키 또는 IV 복호화 (Base64 → bytes)
def rsa_decrypt(base64_encrypted: str, private_key: RSA.RsaKey) -> bytes:
    encrypted_bytes = base64.b64decode(base64_encrypted)
    cipher_rsa = PKCS1_v1_5.new(private_key)
    decrypted = cipher_rsa.decrypt(encrypted_bytes, sentinel=None)
    if decrypted is None:
        raise ValueError("RSA 복호화 실패: 키 또는 패딩이 잘못됨")
    return decrypted

# 🔓 AES로 평문 복호화
def aes_decrypt(base64_cipher: str, key: bytes, iv: bytes) -> str:
    cipher_data = base64.b64decode(base64_cipher)
    cipher = AES.new(key, AES.MODE_CBC, iv)
    decrypted = cipher.decrypt(cipher_data)
    return unpad(decrypted, AES.block_size).decode('utf-8')

# 🎯 고수준 복호화 함수
def decrypt_payload(json_input: str, private_key_path: str) -> str:

    # 🔓 개인키 경로 지정 (절대 경로 or 같은 폴더에 둘 경우 상대 경로 가능)
    private_key = load_private_key(private_key_path)

    # 📦 JSON 파싱
    data = json.loads(json_input)

    # 🔓 RSA 복호화 → AES 키 & IV
    aes_key = rsa_decrypt(data["encrypted_key"], private_key)
    iv = rsa_decrypt(data["encrypted_iv"], private_key)

    # 🔓 AES 복호화 → 평문 복원
    decrypted_text = aes_decrypt(data["cipher"], aes_key, iv)
    
    return decrypted_text