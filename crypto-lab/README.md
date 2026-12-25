# crypto-lab — 암호화 모듈 실험 코드

> [전체 소개로 돌아가기](../README.md)

1학기에 결제 서버(`server/`)에 보안을 적용하기 전, 암호화·복호화 방식을 단계별로 만들어 맞춰 본 코드입니다.
Java 클라이언트로 암호화하고 Python 서버로 복호화·검증하는 조합을 여러 버전으로 시험했습니다.

## 구성

| 경로 | 설명 | 짝이 되는 서버 |
|---|---|---|
| `Main.java`, `client.java` | Java 클라이언트 1차 버전. `encryptions/test_encryption`으로 암호화합니다. | `decryption/decryption.py` |
| `encryptions/test_encryption.java` | AES/RSA/HMAC/SHA-256 암호화 유틸리티 | — |
| `encryptions/tip.txt` | 컴파일·실행 명령어 메모 | — |
| `decryption/decryption.py` | 복호화 서버 1차 버전 (타임스탬프 5분 유효성 검사 포함) | — |
| `decryption/test_decryption.py` | 복호화 헬퍼 함수 | — |
| `ClientTest/Client.java` | 단독 실행형 Java 클라이언트. 앱에 넣기 전 테스트용입니다. | `server.py` |
| `decryption/test.py` | Python 테스트 클라이언트 (RSA 서명 포함) | `server.py` |
| `server.py` | 수신 서버 2차 버전 (CSV/로그 저장, `/results` 조회) | — |
| `qr_server/Qr_Server.py` | 최종 결제 서버(`server/`)의 직전 버전 | — |
| `ClientTest/generate_keys.py`, `qr_server/keygen.py` | RSA 키 쌍 생성 스크립트 | — |

## 보안 처리 흐름

1. 랜덤 AES-128 키·IV 생성 → 평문을 AES-CBC(PKCS5) 암호화
2. AES 키 + IV(32바이트)를 RSA-2048/PKCS1 공개키로 암호화
3. 평문 SHA-256 해시 생성
4. `암호화된키 + 암호문 (+ 타임스탬프)`에 HMAC-SHA256 적용
5. 서버: (타임스탬프) → HMAC → RSA 복호화 → AES 복호화 → 해시 순서로 검증

## 준비

```bash
pip install flask pycryptodome requests
```

Java 코드는 `org.json`이 필요합니다. [json-20230227.jar](https://repo1.maven.org/maven2/org/json/json/20230227/json-20230227.jar)를 내려받아 `encryptions/`와 `ClientTest/`에 넣으세요.

### 키 준비 (저장소에 포함되어 있지 않음)

키 파일(`*.pem`)은 보안상 저장소에서 제외했습니다. **각자 임의의 키를 만들어서** 아래 위치에 두세요.

| 파일 | 내용 | 만드는 법 |
|---|---|---|
| `encryptions/public_key.pem` / `decryption/private_key.pem` | RSA 2048 키 쌍 | `qr_server/keygen.py` 실행 후 이름 변경 |
| `encryptions/aes_key.pem` | AES-128 키 (HEX 32자리 텍스트) | `python -c "import os;print(os.urandom(16).hex())" > encryptions/aes_key.pem` |
| `encryptions/hmac_key.pem`, `decryption/hmac_key.pem` | HMAC 비밀키 (임의 문자열, 두 파일 동일) | 직접 작성 |
| `ClientTest/public.pem`, `ClientTest/private.pem` | RSA 키 쌍 | `ClientTest/`에서 `python generate_keys.py` |
| `qr_server/private.pem`, `qr_server/public.pem` | RSA 키 쌍 | `qr_server/`에서 `python keygen.py` |
| `qr_server/sign_private.pem`, `sign_public.pem` | 서명용 RSA 키 쌍 | `keygen.py`로 생성 후 이름 변경 |

`ClientTest/Client.java`, `decryption/test.py`, `qr_server/Qr_Server.py`에는 HMAC 비밀키가 코드에 직접 들어 있습니다. `CHANGE_ME_HMAC_SECRET` 자리에 직접 정한 값을 넣으세요. 클라이언트와 서버의 값이 같아야 합니다.

## 실행 예시

`crypto-lab/` 폴더에서 실행합니다.

```bash
# 서버
python decryption/decryption.py

# Java 클라이언트 (Windows 기준)
javac -cp ".;encryptions/json-20230227.jar" Main.java encryptions/test_encryption.java
java  -cp ".;encryptions/json-20230227.jar" Main
```

macOS/Linux에서는 클래스패스 구분자 `;`를 `:`로 바꾸세요.
