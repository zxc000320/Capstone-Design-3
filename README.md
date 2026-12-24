# 서비스 네트워크 보안 강화: 공격·방어 시뮬레이션 기반 실습 연구

2025년도 2학기 캡스톤디자인 · 정보보안학과 · 팀 **ISAS** (지도교수: 함형민 교수님)

QR 기반 모바일 송금 서비스를 사례로, 관련 법제(개인정보보호법, 정보통신망법, 전자금융거래법, 전자금융감독규정)에서 보안 요구사항을 도출하고 실제 서비스 구조에 적용·검증한 프로젝트입니다.

> 이 저장소에는 **QR 결제 앱(Android)** 과 **서버 분리·방화벽(접근통제·망분리) 파트** 코드가 들어 있습니다.

## 앱 다운로드 및 설치

[**⬇ PAY_APP.apk 다운로드 (최신 릴리스)**](../../releases/latest/download/PAY_APP.apk)

링크가 열리지 않으면 저장소 오른쪽의 [**Releases**](../../releases) 에서 `PAY_APP.apk`를 받으세요.

1. Android 폰(Android 7.0 이상)에서 위 링크로 `PAY_APP.apk`를 내려받습니다.
2. 내려받은 파일을 열고, "출처를 알 수 없는 앱" 경고가 뜨면 **설정 → 이 출처 허용**을 켭니다.
3. Play 프로텍트 경고가 뜨면 **세부정보 더보기 → 무시하고 설치**를 누릅니다. (스토어에 등록되지 않은 디버그 빌드라 표시되는 경고입니다)
4. 앱을 실행하고 로그인 화면에서 **서버 IP**(실습망의 서버 PC 주소)와 계정을 입력합니다.
   - 앱과 서버가 같은 네트워크에 있어야 하고, 서버 PC 방화벽에서 폰 IP가 허용되어 있어야 합니다.
   - 카메라 권한은 QR 스캔에 사용됩니다.

## 팀 구성 및 역할

| 이름 | 역할 |
|---|---|
| 황수연 (팀장) | QR 송금 앱 기능 확장 — UI, Retrofit 통신, 로그인·잔액 조회·송금·QR 요청 |
| 김재민 · 최동명 | 법적 요구사항 분석, 암호화·2차 인증·재시도 제한·HMAC/nonce 무결성 검증 도입 |
| 김진웅 | 서버 별도 환경 분리, 방화벽 정책 적용, 접근통제·망분리 실습 |

## 저장소 구성

```
app/                    QR 결제 앱 (Android Studio 프로젝트, Kotlin)
firewall/
  login.py              콘솔 로그인 (PBKDF2 해시, 5회 실패 시 15분 잠금, 5분 세션, 감사 로그)
  firewall_manager.py   로그인 연동 Windows 방화벽 관리자 (Allow-list)
server/
  server.py             Flask 결제 서버 (RSA+AES 복호화, SHA-256·HMAC 검증, 요청 로그)
  requirements.txt
docs/
  아이디어.md            공격 시나리오·망 구성 설계 메모
```

## 망 구성 (설계)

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

기본 정책은 **인바운드 전체 차단 / 아웃바운드 허용**이고, 역할별로 허용된 IP만 해당 포트에 접근할 수 있습니다.

| 역할(`--role`) | 규칙 | 포트 |
|---|---|---|
| `serverpc` | flask / rdp | 8080 / 3389 |
| `db` | pg / mysql | 5432 / 3306 |
| `backup` | sftp / smb | 22 / 445 |

## 사용법

### 0. QR 결제 앱 (`app/`)

Android Studio에서 `app/` 폴더를 열어 빌드합니다. 빌드된 설치 파일(`PAY_APP.apk`, 디버그 빌드)은 GitHub **Releases**에 첨부되어 있습니다. (minSdk 24, targetSdk 36, Kotlin, Retrofit·OkHttp, ZXing)

| 화면 | 역할 |
|---|---|
| `LoginActivity` | 서버 IP·ID·비밀번호 입력, 로그인 |
| `HomeActivity` | 잔액 조회, 메뉴 |
| `SendRequestActivity` / `QrDisplayActivity` | 결제 요청 생성, QR 코드 표시 |
| `SendByQrActivity` | QR 스캔 후 2차 비밀번호 확인, 송금 |

- 서버와 HTTPS(443)로 통신합니다: `/api/login`, `/api/balance`, `/api/payment_request`, `/api/transfer`
- `CryptoUtils.kt`: 요청 본문을 AES로 암호화하고, AES 키는 RSA 공개키(`res/raw/rsa_public.pem`)로 암호화, HMAC-SHA256으로 위·변조를 검증합니다.

### 1. 로그인 (`firewall/login.py`)

```powershell
$env:AUTH_SECRET = "충분히-긴-임의의-값"
python firewall/login.py
```

로그인에 성공하면 HMAC 서명과 만료 시각이 담긴 `C:\temp\auth_state.json`이 생성되고, 방화벽 관리자가 이 파일로 권한을 확인합니다. 로그인·로그아웃·실패 기록은 `audit_log.csv`에 남습니다.

### 2. 방화벽 관리 (`firewall/firewall_manager.py`)

Windows 전용입니다. 조회는 로그인 없이 가능하고, 변경은 `admin` 로그인과 관리자 권한 PowerShell이 필요합니다.

```powershell
python firewall/firewall_manager.py --role serverpc --status            # 구성 기준 허용 목록
python firewall/firewall_manager.py --role serverpc --verify            # 실제 적용 상태 검사
python firewall/firewall_manager.py --role db --add 10.0.0.10 --rule pg # 허용 IP 추가 후 재적용
python firewall/firewall_manager.py --role db --remove 10.0.0.10 --rule pg
python firewall/firewall_manager.py --role serverpc --apply             # 구성대로 재적용
```

### 3. 결제 서버 (`server/server.py`)

```bash
pip install -r server/requirements.txt
python server/server.py
```

실행하려면 같은 폴더에 RSA 개인키 `private.pem`이 있어야 합니다. 키는 저장소에 포함하지 않았습니다.

- `POST /` — 암호화된 결제 요청 수신 (HMAC → RSA로 AES 키 복호화 → AES 복호화 → SHA-256 해시 검증), 결제 번호 발급
- `POST /<number>` — 결제 번호로 송금 처리, 잔액 갱신

## 적용한 보안 요구사항

| 보안 목표 | 적용 기술 | 법적 근거 |
|---|---|---|
| 기밀성 | TLS, AES 암호화 | 정보통신망법 제28조의2 |
| 무결성 | SHA-256, HMAC 검증 | 전자금융거래법 제21조 |
| 인증 강화 | 2차 비밀번호, 로그인 제한 | 개인정보보호법 제29조 |
| 접근통제 | 방화벽, 논리적 망분리 | 전자금융감독규정 제15조 |
| 책임추적성 | 보안 로그, DB 기록 | 개인정보보호법 제30조 |

## 참고 (실습용 코드)

실습 환경용으로 작성된 코드라 다음 값들이 하드코딩되어 있습니다. 실제 환경에서는 바꿔서 사용해야 합니다.

- `login.py`의 테스트 계정 (`admin` / `observer`, 비밀번호 `password`)
- `AUTH_SECRET` 기본값 (`change-this-hmac-secret`) — 환경변수로 지정 권장
- `server.py`, 앱 `CryptoUtils.kt`의 `HMAC_SECRET` (양쪽 값이 같아야 함)
- 앱의 기본 서버 IP (`192.168.x.x`, 실습망 주소)

앱은 `/api/*` 경로를 쓰는 HTTPS 서버(`Qr_Server.py`)와 연동하도록 작성되어 있습니다. `server/server.py`는 그 이전 버전의 결제 서버로, 최종 서버 코드는 이 저장소에 포함되어 있지 않습니다.
