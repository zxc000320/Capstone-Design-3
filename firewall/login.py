# filename: login.py
import os, sys, csv, json, hmac, hashlib, time, getpass, secrets
from datetime import datetime, timedelta
from pathlib import Path

# ====== 설정 ======
AUDIT_LOG = "audit_log.csv"
AUTH_STATE_PATH = Path(r"C:\temp\auth_state.json")   # 다른 프로그램이 읽는 상태파일
AUTH_SECRET = os.environ.get("AUTH_SECRET", "change-this-hmac-secret")  # 반드시 바꿔 쓰기!
SESSION_TTL_SEC = 300     # 로그인 유효시간(초) = 5분
FAILED_LIMIT = 5          # 실패 허용 횟수
LOCK_MINUTES = 15         # 잠금 시간(분)

# 요청한 계정 그대로
ACCOUNTS = {
    "admin":    {"password": "password", "role": "admin"},
    "observer": {"password": "password", "role": "observer"},
}

# ====== 내부 상태 ======
_FAILED_COUNTER = {u: 0 for u in ACCOUNTS}
_LOCK_UNTIL     = {u: None for u in ACCOUNTS}
_CURRENT_USER   = None
_CURRENT_ROLE   = None
_LAST_ACTIVE_TS = None

# ====== 유틸(표준 라이브러리 PBKDF2) ======
def pbkdf2_hash(pw: str, salt: bytes = None, iters: int = 130_000) -> str:
    if salt is None:
        salt = secrets.token_bytes(16)
    dk = hashlib.pbkdf2_hmac("sha256", pw.encode("utf-8"), salt, iters)
    return f"pbkdf2${iters}${salt.hex()}${dk.hex()}"

def pbkdf2_verify(pw: str, encoded: str) -> bool:
    try:
        scheme, iters, salt_hex, dk_hex = encoded.split("$")
        assert scheme == "pbkdf2"
        iters = int(iters)
        salt = bytes.fromhex(salt_hex)
        want = bytes.fromhex(dk_hex)
        got = hashlib.pbkdf2_hmac("sha256", pw.encode("utf-8"), salt, iters)
        return hmac.compare_digest(want, got)
    except Exception:
        return False

# 실행 시 메모리 내 해시 준비(계정 비번을 해시로만 검증)
_PASSWORD_HASHES = {u: pbkdf2_hash(info["password"]) for u, info in ACCOUNTS.items()}

def now_iso():
    return datetime.now().isoformat(timespec="seconds")

def write_audit(username, role, action, success, detail=""):
    row = [now_iso(), username, role, action, int(bool(success)), detail]
    newfile = not os.path.exists(AUDIT_LOG)
    with open(AUDIT_LOG, "a", newline="", encoding="utf-8") as f:
        w = csv.writer(f)
        if newfile:
            w.writerow(["ts","username","role","action","success","detail"])
        w.writerow(row)

# ====== 상태파일(HMAC 서명) ======
def hmac_sign(payload_bytes: bytes) -> str:
    return hmac.new(AUTH_SECRET.encode("utf-8"), payload_bytes, hashlib.sha256).hexdigest()

def write_auth_state(username: str, role: str, ttl_sec: int = SESSION_TTL_SEC):
    AUTH_STATE_PATH.parent.mkdir(parents=True, exist_ok=True)
    exp = int(time.time()) + ttl_sec
    data = {"username": username, "role": role, "exp": exp}
    payload = json.dumps(data, ensure_ascii=False, separators=(",", ":")).encode("utf-8")
    sig = hmac_sign(payload)
    data["sig"] = sig
    with open(AUTH_STATE_PATH, "w", encoding="utf-8") as f:
        json.dump(data, f, ensure_ascii=False)
    return exp

def clear_auth_state():
    try:
        AUTH_STATE_PATH.unlink(missing_ok=True)
    except Exception:
        pass

def is_locked(username: str) -> bool:
    until = _LOCK_UNTIL.get(username)
    return until is not None and time.time() < until

def lock_until_str(username: str):
    until = _LOCK_UNTIL.get(username)
    if not until: return "-"
    return datetime.fromtimestamp(until).isoformat(sep=" ", timespec="seconds")

# ====== 콘솔 UI ======
def do_login():
    global _CURRENT_USER, _CURRENT_ROLE, _LAST_ACTIVE_TS
    username = input("아이디: ").strip()
    password = getpass.getpass("비밀번호: ")

    if username not in ACCOUNTS:
        print("❌ 로그인 실패: 아이디/비밀번호 오류")
        write_audit(username, None, "login_fail_no_user", False)
        return

    if is_locked(username):
        print(f"⛔ 계정 잠김 — 해제 시각: {lock_until_str(username)}")
        write_audit(username, ACCOUNTS[username]["role"], "login_locked", False, lock_until_str(username))
        return

    if not pbkdf2_verify(password, _PASSWORD_HASHES[username]):
        _FAILED_COUNTER[username] += 1
        detail = f"failed={_FAILED_COUNTER[username]}"
        if _FAILED_COUNTER[username] >= FAILED_LIMIT:
            _LOCK_UNTIL[username] = time.time() + LOCK_MINUTES * 60
            detail += f";locked_until={lock_until_str(username)}"
            print(f"⛔ 실패 {FAILED_LIMIT}회로 {LOCK_MINUTES}분 잠금")
        else:
            print("❌ 로그인 실패: 아이디/비밀번호 오류")
        write_audit(username, ACCOUNTS[username]["role"], "login_fail", False, detail)
        return

    # 성공
    _FAILED_COUNTER[username] = 0
    _LOCK_UNTIL[username] = None
    _CURRENT_USER = username
    _CURRENT_ROLE = ACCOUNTS[username]["role"]
    _LAST_ACTIVE_TS = time.time()
    exp = write_auth_state(_CURRENT_USER, _CURRENT_ROLE, SESSION_TTL_SEC)
    write_audit(_CURRENT_USER, _CURRENT_ROLE, "login_success", True)
    print(f"✅ 로그인 성공: {username} ({_CURRENT_ROLE})")
    print(f"   세션 유효: {datetime.fromtimestamp(exp).isoformat(sep=' ', timespec='seconds')} 까지")

def do_whoami():
    global _CURRENT_USER, _CURRENT_ROLE, _LAST_ACTIVE_TS
    if not _CURRENT_USER:
        print("ℹ️  로그인되어 있지 않습니다.")
        return
    # 세션 타임아웃(비활동 기준 5분)
    if time.time() - _LAST_ACTIVE_TS > SESSION_TTL_SEC:
        print("⏰ 세션 만료(비활동)")
        write_audit(_CURRENT_USER, _CURRENT_ROLE, "session_timeout", True, "inactive>5min")
        do_logout(silent=True)
        return
    _LAST_ACTIVE_TS = time.time()
    print(f"👤 현재 사용자: {_CURRENT_USER} (role={_CURRENT_ROLE})")

def do_logout(silent=False):
    global _CURRENT_USER, _CURRENT_ROLE, _LAST_ACTIVE_TS
    if _CURRENT_USER and not silent:
        write_audit(_CURRENT_USER, _CURRENT_ROLE, "logout", True)
    _CURRENT_USER = None
    _CURRENT_ROLE = None
    _LAST_ACTIVE_TS = None
    clear_auth_state()
    if not silent:
        print("🚪 로그아웃 완료")

def menu():
    print("\n=== 로그인 프로그램 (콘솔) ===")
    print("[1] 로그인")
    print("[2] 내 상태(whoami)")
    print("[3] 로그아웃")
    print("[4] 종료")
    return input("선택: ").strip()

def main():
    print("콘솔 로그인 프로그램 시작")
    print("계정 예) admin/password, observer/password")
    try:
        while True:
            choice = menu()
            if choice == "1":
                do_login()
            elif choice == "2":
                do_whoami()
            elif choice == "3":
                do_logout()
            elif choice == "4":
                do_logout(silent=True)
                print("종료합니다.")
                break
            else:
                print("메뉴 번호를 선택하세요.")
    except KeyboardInterrupt:
        do_logout(silent=True)
        print("\n종료합니다.")

if __name__ == "__main__":
    main()
