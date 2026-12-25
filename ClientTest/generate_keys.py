from Crypto.PublicKey import RSA

# 2048비트 RSA 키 생성
key = RSA.generate(2048)

# 개인 키 저장
with open("private.pem", "wb") as f:
    f.write(key.export_key("PEM"))

# 공개 키 저장 (자바에서 이걸 씀)
with open("public.pem", "wb") as f:
    f.write(key.publickey().export_key("PEM"))

print("🔐 RSA 키 쌍 생성 완료: private.pem, public.pem")
