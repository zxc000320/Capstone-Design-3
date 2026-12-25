# 3-1 · QR 결제 서비스 통신 보안 적용 (AES · RSA · HMAC)

> 2025학년도 1학기 · 계획서상 과제명 "IoT 해킹 대응 시스템" · [전체 소개로 돌아가기](../README.md)

QR 결제 서비스에서 단말과 서버 사이에 오가는 결제 데이터에 **암호화와 무결성 검증을 적용하고 검증한** 단계입니다.

- **기밀성:** 결제 정보를 매번 새로 만든 AES 키로 암호화하고, 그 AES 키는 서버의 RSA 공개키로 감쌉니다.
- **무결성:** 평문의 SHA-256 해시로 내용이 바뀌었는지 확인합니다.
- **인증:** 공유 비밀키 기반 HMAC으로 위조된 요청을 걸러냅니다.

처음에는 Java·Python으로 암호화·복호화 모듈을 따로 만들어 맞춰 보았습니다. 그 뒤 최종 결제 서버(`final_qr_server/`)에 적용했습니다.
이 보안 구조는 [3-2](../3-2/README.md)의 QR 송금 앱과 서버에서 그대로 이어서 사용합니다.

## 전체 흐름

```mermaid
sequenceDiagram
    participant POS as 매장 단말 (POS/태블릿)
    participant S as QR 서버 (Flask)
    participant App as 소비자 QR 앱

    POS->>POS: 결제 정보(JSON) AES 암호화<br/>AES 키·IV는 서버 RSA 공개키로 암호화<br/>SHA-256 해시 + HMAC 생성
    POS->>S: POST /  {aes_key, data, hash, hmac}
    S->>S: HMAC 검증 → RSA로 AES 키 복원<br/>→ AES 복호화 → 해시 검증
    S-->>POS: 결제 번호(number) 발급
    POS->>App: 결제 번호를 QR로 표시
    App->>S: POST /{number}  {consumer_name}
    S->>S: 매장 잔액 +금액 / 소비자 잔액 −금액
    S-->>App: 결제 완료
```

### 결제 데이터 예시 (암호화 전 평문)

```json
{
  "storeId": "store_1007",
  "storeName": "카페카페",
  "terminalId": "tablet_02",
  "amount": "7000",
  "currency": "KRW",
  "timestamp": 1749614906341,
  "nonce": "x82fkd93f",
  "extraData": { "orderMemo": "아메리카노 1잔, 얼음 적게", "posOrderId": "POS20250523-0012" }
}
```

## 폴더 구성

### ✅ 최종 결과물

| 경로 | 설명 |
|---|---|
| `final_qr_server/Qr_Server.py` | **최종 QR 결제 서버.** `POST /`는 암호화된 결제 요청을 받아 복호화·검증하고 결제 번호를 발급합니다. `POST /<number>`는 소비자 승인을 받아 잔액을 정산합니다. |

3-1 당시의 QR 앱 소스는 남아 있지 않습니다. 기능을 확장한 앱은 [`3-2/app`](../3-2/app)에 있습니다.

### 🧪 개발 과정 (암호화 모듈 실험)

최종 서버를 만들기 전에 암호화·복호화 방식을 단계별로 검증하던 코드입니다.

| 경로 | 설명 | 짝이 되는 서버 |
|---|---|---|
| `Main.java`, `client.java` | Java 클라이언트 1차 버전. `encryptions/test_encryption`으로 암호화합니다. | `decryption/decryption.py` |
| `encryptions/test_encryption.java` | AES/RSA/HMAC/SHA-256 암호화 유틸리티 | — |
| `decryption/decryption.py` | 복호화 서버 1차 버전 | — |
| `decryption/test_decryption.py` | 복호화 헬퍼 함수 | — |
| `ClientTest/Client.java` | 단독 실행형 Java 클라이언트. 앱에 넣기 전 테스트용입니다. | `server.py` |
| `decryption/test.py` | Python 테스트 클라이언트 (RSA 서명 포함) | `server.py` |
| `server.py` | 수신 서버 2차 버전 (CSV/로그 저장, `/results` 조회) | — |
| `qr_server/Qr_Server.py` | 최종 서버의 직전 버전 | — |
| `*/generate_keys.py`, `*/keygen.py` | RSA 키 쌍 생성 스크립트 | — |

## 보안 설계

| 위협 | 대응 |
|---|---|
| 결제 내용 도청 | 매 요청마다 랜덤 AES-128 키·IV로 암호화(CBC) |
| AES 키 탈취 | AES 키 + IV를 서버 RSA-2048 공개키로 암호화 (개인키는 서버만 보유) |
| 데이터 위변조 | 평문 SHA-256 해시 비교 |
| 위조된 요청 | 공유 비밀키 기반 HMAC-SHA256 검증 |
| 재전송 공격 | 타임스탬프 검증 (실험 버전 서버에서 5분 유효) |

## 실행 방법 (최종 서버)

```bash
cd final_qr_server
pip install -r requirements.txt
python ../qr_server/keygen.py      # private.pem / public.pem 생성 (public.pem은 POS 앱에 넣기)
python Qr_Server.py                # 80번 포트에서 실행
```

- `Qr_Server.py`의 `CHANGE_ME_HMAC_SECRET` 자리에 **직접 정한 값**을 넣으세요. 앱(`3-2/app/.../CryptoUtils.kt`)의 값과 같아야 합니다.
- 실행하면 `test_memory.csv`(결제 대기 목록), `bank_balance.csv`(잔액), `server_log.csv`(요청 로그)가 자동으로 생성됩니다.

## 키 준비 (저장소에 포함되어 있지 않음)

키 파일(`*.pem`)은 보안상 저장소에서 제외했습니다. 실행하려면 **각자 임의의 키를 만들어서** 아래 위치에 두세요.

| 파일 | 내용 | 만드는 법 |
|---|---|---|
| `final_qr_server/private.pem`, `public.pem` | RSA 2048 키 쌍 | `keygen.py` |
| `encryptions/public_key.pem` / `decryption/private_key.pem` | RSA 2048 키 쌍 | `keygen.py` 실행 후 이름 변경 |
| `encryptions/aes_key.pem` | AES-128 키 (HEX 32자리 텍스트) | `python -c "import os;print(os.urandom(16).hex())"` |
| `encryptions/hmac_key.pem`, `decryption/hmac_key.pem` | HMAC 비밀키 (임의 문자열, 두 파일 동일) | 직접 작성 |
| `ClientTest/*.pem`, `qr_server/*.pem` | RSA 키 쌍 | 각 폴더의 키 생성 스크립트 |

`ClientTest/Client.java`, `decryption/test.py`, `qr_server/Qr_Server.py`의 `CHANGE_ME_HMAC_SECRET`도 같은 방식으로 바꿔 주세요.

Java 실험 코드는 `org.json`이 필요합니다. [json-20230227.jar](https://repo1.maven.org/maven2/org/json/json/20230227/json-20230227.jar)를 내려받아 `encryptions/`와 `ClientTest/`에 넣으세요. 컴파일 명령어는 `encryptions/tip.txt`에 있습니다.

## 한계와 개선할 점

- 잔액 데이터를 DB가 아닌 CSV에 저장합니다. 동시에 요청이 들어오면 파일 충돌이 날 수 있습니다.
- 결제 번호가 0~255 범위의 난수라서 중복되거나 추측될 수 있습니다.
- 최종 서버는 HMAC 계산에 타임스탬프를 넣지 않습니다. 그래서 재전송 공격을 막지 못합니다.
- 서버가 HTTP로 동작합니다. 실제 서비스라면 TLS(HTTPS)를 함께 써야 합니다.
