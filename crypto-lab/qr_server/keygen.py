from Crypto.PublicKey import RSA

# 2048비트 RSA 키 쌍 생성
key = RSA.generate(2048)

# 개인 키 저장
private_key = key.export_key()
with open("private.pem", "wb") as f:
    f.write(private_key)

# 공개 키 저장
public_key = key.publickey().export_key()
with open("public.pem", "wb") as f:
    f.write(public_key)

print("✅ RSA 키 쌍이 생성되었습니다 (private.pem, public.pem)")
