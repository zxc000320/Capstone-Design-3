# QR 결제 서비스 보안 — 통신 암호화부터 망분리까지

2025학년도 캡스톤디자인 (3학년 1·2학기) · 정보보안학과 · 팀 **ISAS** · 지도교수 함형민 교수님

QR 기반 모바일 결제·송금 서비스를 직접 만들고, 여기에 보안을 단계적으로 적용한 프로젝트입니다.
결제 데이터가 오가는 통신 구간을 **AES·RSA 하이브리드 암호화와 HMAC**으로 보호했습니다.
관련 법제(개인정보보호법, 정보통신망법, 전자금융거래법, 전자금융감독규정)에서 보안 요구사항을 도출해 **2차 인증, 로그인 제한, 방화벽 기반 접근통제, 망분리**까지 서비스 전체에 적용했습니다.

## 시연 영상 (2학기)

[![2학기 시연 영상](https://img.youtube.com/vi/eVUZjNDkcmc/hqdefault.jpg)](https://youtu.be/eVUZjNDkcmc)

2학기 최종 결과물(QR 송금 앱과 서버 연동) 시연 영상입니다. 1학기 시연 영상은 보관본을 찾지 못해 포함하지 않았습니다.

## 앱 다운로드 및 설치

[**⬇ PAY_APP.apk 다운로드 (최신 릴리스)**](https://github.com/zxc000320/Capstone-Design-3/releases/latest/download/PAY_APP.apk)

링크가 열리지 않으면 저장소 오른쪽의 [**Releases**](https://github.com/zxc000320/Capstone-Design-3/releases)에서 `PAY_APP.apk`를 받으세요.

1. Android 폰(Android 7.0 이상)에서 위 링크로 `PAY_APP.apk`를 내려받습니다.
2. 내려받은 파일을 엽니다. "출처를 알 수 없는 앱" 경고가 뜨면 **설정 → 이 출처 허용**을 켭니다.
3. Play 프로텍트 경고가 뜨면 **세부정보 더보기 → 무시하고 설치**를 누릅니다. 스토어에 등록되지 않은 디버그 빌드라서 뜨는 경고입니다.
4. 앱을 실행하고 로그인 화면에서 **서버 IP**(실습망의 서버 PC 주소)와 계정을 입력합니다.
   - 앱과 서버가 같은 네트워크에 있어야 합니다. 서버 PC 방화벽에서 폰 IP도 허용되어 있어야 합니다.
   - 카메라 권한은 QR 스캔에 사용됩니다.

## 전체 구조

```mermaid
sequenceDiagram
    participant Req as 요청자 앱 (결제 요청·QR 표시)
    participant S as 결제 서버
    participant Pay as 송금자 앱 (QR 스캔)

    Req->>Req: 결제 정보(JSON) AES 암호화<br/>AES 키·IV는 서버 RSA 공개키로 암호화<br/>SHA-256 해시 + HMAC 생성
    Req->>S: 암호화된 결제 요청
    S->>S: HMAC 검증 → RSA로 AES 키 복원<br/>→ AES 복호화 → 해시 검증
    S-->>Req: 결제 번호 발급
    Req->>Pay: 결제 번호를 QR로 표시
    Pay->>Pay: QR 스캔 + 2차 비밀번호 확인
    Pay->>S: 송금 요청
    S->>S: 잔액 정산 · 요청 로그 기록
    S-->>Pay: 송금 완료
```

서버는 방화벽 뒤에 분리된 망에 둡니다. 허용된 IP만 접근할 수 있습니다.

```
        [외부 인터넷 / 클라이언트]
                   |
  ==============[방화벽]==============
                   |
               [서버 PC]
                   |
  ==============[방화벽]==============
                   |
      [DB 서버] --> [백업 서버] --> [백업 서버]
```

## 저장소 구성

```
app/            QR 결제·송금 앱 (Android Studio 프로젝트, Kotlin)
server/         결제 서버 (Flask) — 복호화·검증, 결제 번호 발급, 잔액 정산
firewall/
  login.py              콘솔 로그인 (PBKDF2 해시, 5회 실패 시 15분 잠금, 5분 세션, 감사 로그)
  firewall_manager.py   로그인 연동 Windows 방화벽 관리자 (Allow-list)
crypto-lab/     암호화·복호화 모듈 개발 과정의 실험 코드 (Java · Python)
docs/
  아이디어.md            공격 시나리오·망 구성 설계 메모
```

## 진행 과정

이 프로젝트는 두 학기에 걸쳐 진행했습니다. 각 부분을 어느 학기에 만들었는지는 아래와 같습니다.

| 학기 | 과제명 | 한 일 | 해당 폴더 |
|---|---|---|---|
| **1학기** (2025.03 ~ 06) | IoT 해킹 대응 시스템 | 암호화·복호화 모듈을 Java·Python으로 만들어 맞춰 보고, 결제 서버에 AES·RSA·SHA-256·HMAC을 적용 | `crypto-lab/`, `server/` |
| **2학기** (2025.09 ~ 12) | 서비스 네트워크 보안 강화: 공격·방어 시뮬레이션 기반 실습 연구 | 법적 보안 요구사항 분석, 송금 앱 기능 확장, 2차 인증·로그인 제한, 서버 분리·방화벽·망분리 | `app/`, `firewall/`, `docs/` |

1학기 초기에는 IoT 해킹 탐지 시스템을 계획했습니다. 진행 중에 QR 결제 서비스의 통신 보안 적용으로 방향을 바꿨습니다.

### 팀 구성 및 역할

| 이름 | 1학기 | 2학기 |
|---|---|---|
| 황수연 (팀장) | QR 결제 앱 | QR 송금 앱 기능 확장 — UI, Retrofit 통신, 로그인·잔액 조회·송금·QR 요청 |
| 김재민 | 결제 서버 | 법적 요구사항 분석, 암호화·2차 인증·재시도 제한·HMAC/nonce 무결성 검증 도입 |
| 최동명 | 보안 — 암호화·복호화 모듈, 무결성 검증 | 법적 요구사항 분석, 암호화·2차 인증·재시도 제한·HMAC/nonce 무결성 검증 도입 |
| 김진웅 | 보안 — 암호화·복호화 모듈, 무결성 검증 | 서버 별도 환경 분리, 방화벽 정책 적용, 접근통제·망분리 실습 |

## 적용한 보안 요구사항

| 보안 목표 | 적용 기술 | 법적 근거 |
|---|---|---|
| 기밀성 | TLS, AES 암호화 (AES 키는 RSA-2048로 보호) | 정보통신망법 제28조의2 |
| 무결성 | SHA-256, HMAC 검증 | 전자금융거래법 제21조 |
| 인증 강화 | 2차 비밀번호, 로그인 제한 | 개인정보보호법 제29조 |
| 접근통제 | 방화벽, 논리적 망분리 | 전자금융감독규정 제15조 |
| 책임추적성 | 보안 로그, DB 기록 | 개인정보보호법 제30조 |

## 사용법

### 1. QR 결제 앱 (`app/`)

Android Studio에서 `app/` 폴더를 열어 빌드합니다. 빌드된 설치 파일(`PAY_APP.apk`, 디버그 빌드)은 GitHub **Releases**에 있습니다. (minSdk 24, targetSdk 36, Kotlin, Retrofit·OkHttp, ZXing)

| 화면 | 역할 |
|---|---|
| `LoginActivity` | 서버 IP·ID·비밀번호 입력, 로그인 |
| `HomeActivity` | 잔액 조회, 메뉴 |
| `SendRequestActivity` / `QrDisplayActivity` | 결제 요청 생성, QR 코드 표시 |
| `SendByQrActivity` | QR 스캔 후 2차 비밀번호 확인, 송금 |

- 서버와 HTTPS(443)로 통신합니다: `/api/login`, `/api/balance`, `/api/payment_request`, `/api/transfer`
- `CryptoUtils.kt`는 요청 본문을 AES로 암호화합니다. AES 키는 RSA 공개키(`res/raw/rsa_public.pem`)로 감싸고, HMAC-SHA256으로 위·변조를 검증합니다.

### 2. 결제 서버 (`server/`)

```bash
cd server
pip install -r requirements.txt
python keygen.py        # private.pem / public.pem 생성 (public.pem은 앱의 res/raw/rsa_public.pem으로)
python Qr_Server.py     # 80번 포트에서 실행
```

- `POST /` — 암호화된 결제 요청을 받습니다. HMAC 검증 → RSA로 AES 키 복원 → AES 복호화 → SHA-256 해시 검증 순서로 처리하고 결제 번호를 발급합니다.
- `POST /<number>` — 결제 번호로 송금을 처리하고 잔액을 갱신합니다.
- 실행하면 `test_memory.csv`(결제 대기 목록), `bank_balance.csv`(잔액), `server_log.csv`(요청 로그)가 자동으로 생성됩니다.

### 3. 로그인 (`firewall/login.py`)

```powershell
$env:AUTH_SECRET = "충분히-긴-임의의-값"
python firewall/login.py
```

로그인에 성공하면 HMAC 서명과 만료 시각이 담긴 `C:\temp\auth_state.json`이 생성됩니다. 방화벽 관리자는 이 파일로 권한을 확인합니다. 로그인·로그아웃·실패 기록은 `audit_log.csv`에 남습니다.

### 4. 방화벽 관리 (`firewall/firewall_manager.py`)

Windows 전용입니다. 조회는 로그인 없이 할 수 있습니다. 변경하려면 `admin` 로그인과 관리자 권한 PowerShell이 필요합니다.

```powershell
python firewall/firewall_manager.py --role serverpc --status            # 구성 기준 허용 목록
python firewall/firewall_manager.py --role serverpc --verify            # 실제 적용 상태 검사
python firewall/firewall_manager.py --role db --add 10.0.0.10 --rule pg # 허용 IP 추가 후 재적용
python firewall/firewall_manager.py --role db --remove 10.0.0.10 --rule pg
python firewall/firewall_manager.py --role serverpc --apply             # 구성대로 재적용
```

기본 정책은 **인바운드 전체 차단 / 아웃바운드 허용**입니다. 역할별로 허용된 IP만 해당 포트에 접근할 수 있습니다.

| 역할(`--role`) | 규칙 | 포트 |
|---|---|---|
| `serverpc` | flask / rdp | 8080 / 3389 |
| `db` | pg / mysql | 5432 / 3306 |
| `backup` | sftp / smb | 22 / 445 |

### 5. 암호화 모듈 실험 코드 (`crypto-lab/`)

결제 서버에 넣기 전에 암호화·복호화 방식을 단계별로 검증하던 코드입니다. 구성과 실행 방법은 [crypto-lab/README.md](crypto-lab/README.md)에 있습니다.

## 실행 전에 바꿔야 하는 값

실습 환경용 코드라서 다음 값들이 코드에 들어 있습니다. 실제로 실행하거나 배포할 때는 바꿔서 쓰세요.

- **HMAC 비밀키:** `server/Qr_Server.py`와 앱 `CryptoUtils.kt`의 `HMAC_SECRET`을 `CHANGE_ME_HMAC_SECRET`으로 비워 두었습니다. 직접 정한 값을 양쪽에 똑같이 넣어야 통신이 됩니다.
- **키 파일:** `*.pem` 키 파일은 저장소에 포함하지 않았습니다. 앱 빌드에 필요한 공개키 `rsa_public.pem`만 들어 있습니다. 직접 쓰려면 `server/keygen.py`로 새 키 쌍을 만들고, 공개키를 앱에도 바꿔 넣으세요.
- **`login.py` 테스트 계정:** `admin` / `observer`, 비밀번호 `password`
- **`AUTH_SECRET` 기본값:** `change-this-hmac-secret` — 환경변수로 지정하는 것을 권장합니다.
- **앱의 기본 서버 IP:** `192.168.x.x` (실습망 주소)

## 포함되지 않은 코드 (결손 사유)

이 저장소는 팀원 김진웅이 보관하던 코드로 정리했습니다.
프로젝트 당시 2학기 최종 결제 서버는 팀장 PC에서 운영·관리되었고, 각 팀원은 자신이 맡은 파트의 코드만 보관하고 있었습니다.
그래서 아래 코드와 자료는 이 저장소에 포함되어 있지 않습니다.

| 항목 | 내용 | 영향 |
|---|---|---|
| 2학기 최종 결제 서버 | 앱이 호출하는 `/api/login`, `/api/balance`, `/api/payment_request`, `/api/transfer` 경로를 가진 HTTPS(443) 서버 | 앱(APK)으로 로그인·송금 실습 불가 |
| 서버 실행 자료 | RSA 개인키, TLS 인증서, 계정·잔액 데이터 | 보안상 원래 저장소에 올리지 않는 파일 |

`server/Qr_Server.py`는 1학기에 만든 결제 서버로, `/`·`/<number>` 경로만 있는 HTTP(80) 버전입니다.
암호화(AES·RSA)와 무결성 검증(SHA-256·HMAC) 흐름은 최종 서버와 같아서, 이 부분을 확인하는 용도로 남겨 두었습니다.

**이 저장소만으로 할 수 있는 실습**
- 로그인 연동 방화벽 관리자 (`firewall/`) — Windows에서 단독 실행
- 암호화 모듈 실험 (`crypto-lab/`)
- 결제 서버 단독 실행 및 암호화 요청 검증 (`server/`)
- 앱 소스 확인 및 빌드 (`app/`)

## 한계와 개선할 점

- 앱의 `NetworkClient.kt`는 실습 편의상 서버 인증서를 검증하지 않고 모든 인증서를 신뢰하도록 되어 있습니다. HTTPS를 쓰더라도 중간자 공격(MITM)을 막으려면 인증서 고정(Certificate Pinning) 등을 적용해야 합니다.
- 방화벽 관리자는 서버 PC의 8080 포트(`PORT_FLASK`)만 허용하지만, `server/Qr_Server.py`는 80 포트로 실행됩니다. 함께 실습하려면 둘 중 한쪽 포트를 맞춰야 합니다.
- `server/`는 잔액 데이터를 DB가 아닌 CSV에 저장합니다. 동시에 요청이 들어오면 파일 충돌이 날 수 있습니다.
- 결제 번호가 0~255 범위의 난수라서 중복되거나 추측될 수 있습니다.
- `server/`는 HMAC 계산에 타임스탬프를 넣지 않습니다. 그래서 재전송 공격에 취약합니다.
