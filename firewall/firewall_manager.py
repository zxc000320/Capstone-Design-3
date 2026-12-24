# filename: firewall_manager.py
# -*- coding: utf-8 -*-
"""
로그인 프로그램(auth_state.json)과 연동되는 Windows 방화벽 관리자 (Allow-list 모델)
- 기본 정책: 인바운드 차단 / 아웃바운드 허용
- 역할(--role): serverpc | db | backup
- 권한:
    - 미로그인: 상태조회(--status/--list), 실제 적용검증(--verify)
    - observer: 조회 동일
    - admin   : 허용 IP 추가/삭제(--add/--remove), 재적용(--apply) 가능 (Windows 관리자 권한 콘솔 필요)

구성 저장:
  C:\temp\fw_config.json
  {
    "serverpc": {"flask": [], "rdp": []},
    "db":       {"pg": ["10.0.0.10"], "mysql": []},   # 예: ServerPC IP
    "backup":   {"sftp": ["10.0.0.10"], "smb": []}
  }

로그인 상태:
  C:\temp\auth_state.json  (login.py가 생성; HMAC 서명+만료 포함, AUTH_SECRET 같아야 함)
"""

import argparse
import ctypes
import json
import os
import platform
import subprocess
import sys
import time
from datetime import datetime
from pathlib import Path
from typing import List, Tuple

# ===== 경로/비밀키 =====
AUTH_STATE_PATH = Path(r"C:\temp\auth_state.json")
AUTH_SECRET = os.environ.get("AUTH_SECRET", "change-this-hmac-secret")  # login.py와 동일해야 함

# ===== 방화벽 로그 경로 =====
FW_LOG = r"C:\Windows\System32\LogFiles\Firewall\pfirewall.log"

# ===== 관리 대상 규칙(역할별 고정 키) =====
PORT_FLASK = 8080
PORT_RDP   = 3389
PORT_PG    = 5432
PORT_MYSQL = 3306
PORT_SFTP  = 22
PORT_SMB   = 445

RULES = {
    "serverpc": {
        "flask": {"name": f"Flask {PORT_FLASK} allow list", "port": PORT_FLASK},
        "rdp":   {"name": "RDP 3389 allow list",            "port": PORT_RDP},
    },
    "db": {
        "pg":    {"name": f"DB {PORT_PG} allow list",       "port": PORT_PG},
        "mysql": {"name": f"DB {PORT_MYSQL} allow list",     "port": PORT_MYSQL},
    },
    "backup": {
        "sftp":  {"name": f"SFTP {PORT_SFTP} allow list",   "port": PORT_SFTP},
        "smb":   {"name": f"SMB {PORT_SMB} allow list",     "port": PORT_SMB},
    }
}

# ===== 구성 파일 =====
CFG_PATH = Path(r"C:\temp\fw_config.json")
DEFAULT_CFG = {
    "serverpc": {"flask": [], "rdp": []},
    "db":       {"pg": ["10.0.0.10"], "mysql": []},  # 예: ServerPC IP
    "backup":   {"sftp": ["10.0.0.10"], "smb": []}
}

# ========= 공용 유틸 =========
def ensure_windows():
    if platform.system().lower() != "windows":
        print("❌ Windows에서만 동작합니다.", file=sys.stderr)
        sys.exit(1)

def is_admin() -> bool:
    try:
        return ctypes.windll.shell32.IsUserAnAdmin() != 0
    except Exception:
        return False

def run(cmd: List[str]) -> Tuple[int, str, str]:
    p = subprocess.run(cmd, stdout=subprocess.PIPE, stderr=subprocess.PIPE, text=True, shell=False)
    return p.returncode, (p.stdout or "").strip(), (p.stderr or "").strip()

def run_ps(script: str) -> Tuple[int, str, str]:
    return run(["powershell", "-NoProfile", "-ExecutionPolicy", "Bypass", script])

def has_ps_cmdlets() -> bool:
    code, out, _ = run_ps("Get-Command New-NetFirewallRule -ErrorAction SilentlyContinue | Out-Null; if($?){'OK'}")
    return code == 0 and out.strip() == "OK"

def now_ts() -> int:
    import time as _t
    return int(_t.time())

def now_str():
    return datetime.now().isoformat(sep=" ", timespec="seconds")

# ========= auth_state.json 검증 =========
import hashlib
import hmac as _hmac

def verify_auth_state() -> dict | None:
    """
    auth_state.json 구조:
      {"username":"...", "role":"admin|observer", "exp": <epoch>, "sig":"<hmac>"}
    """
    try:
        raw = AUTH_STATE_PATH.read_text(encoding="utf-8")
        data = json.loads(raw)
        sig = data.pop("sig")
        payload = json.dumps(data, ensure_ascii=False, separators=(",", ":")).encode("utf-8")
        good = _hmac.new(AUTH_SECRET.encode("utf-8"), payload, hashlib.sha256).hexdigest()
        if not _hmac.compare_digest(sig, good):
            return None
        if int(data["exp"]) < now_ts():
            return None
        return data  # {"username":..., "role":..., "exp":...}
    except Exception:
        return None

# ========= 구성 파일 로드/저장 =========
def load_cfg() -> dict:
    if not CFG_PATH.exists():
        CFG_PATH.parent.mkdir(parents=True, exist_ok=True)
        CFG_PATH.write_text(json.dumps(DEFAULT_CFG, indent=2, ensure_ascii=False), encoding="utf-8")
        return json.loads(CFG_PATH.read_text(encoding="utf-8"))
    try:
        return json.loads(CFG_PATH.read_text(encoding="utf-8"))
    except Exception:
        # 손상 시 기본으로 복구
        CFG_PATH.write_text(json.dumps(DEFAULT_CFG, indent=2, ensure_ascii=False), encoding="utf-8")
        return json.loads(CFG_PATH.read_text(encoding="utf-8"))

def save_cfg(cfg: dict):
    CFG_PATH.parent.mkdir(parents=True, exist_ok=True)
    CFG_PATH.write_text(json.dumps(cfg, indent=2, ensure_ascii=False), encoding="utf-8")

# ========= 방화벽 조작 =========
def set_profile_defaults():
    # 인바운드 차단 / 아웃바운드 허용 + 로깅
    if has_ps_cmdlets():
        run_ps(
            "Set-NetFirewallProfile -Profile Domain,Private,Public "
            f"-Enabled True -DefaultInboundAction Block -DefaultOutboundAction Allow "
            f"-LogAllowed True -LogBlocked True -LogFileName '{FW_LOG}' -LogMaxSizeKilobytes 16384"
        )
    else:
        run(["netsh", "advfirewall", "set", "allprofiles", "state", "on"])
        run(["netsh", "advfirewall", "set", "allprofiles", "firewallpolicy", "blockinbound,allowoutbound"])
        run(["netsh", "advfirewall", "set", "currentprofile", "logging", "filename", FW_LOG, "maxfilesize", "16384"])
        run(["netsh", "advfirewall", "set", "currentprofile", "logging", "droppedconnections", "enable"])
        run(["netsh", "advfirewall", "set", "currentprofile", "logging", "allowedconnections", "enable"])

def cidr_to_netmask(remote: str) -> str:
    # netsh가 CIDR을 못 먹을 때를 위해 10.0.0.0/24 -> 10.0.0.0/255.255.255.0 변환
    if "/" not in remote:
        return remote
    try:
        ip, prefix = remote.split("/")
        prefix = int(prefix)
        mask = (0xffffffff << (32 - prefix)) & 0xffffffff
        netmask = f"{(mask>>24)&255}.{(mask>>16)&255}.{(mask>>8)&255}.{mask&255}"
        return f"{ip}/{netmask}"
    except Exception:
        return remote

def remove_rule(name: str):
    if has_ps_cmdlets():
        run_ps(f"Get-NetFirewallRule -DisplayName '{name}' -ErrorAction SilentlyContinue | Remove-NetFirewallRule")
    else:
        run(["netsh", "advfirewall", "firewall", "delete", "rule", f"name={name}"])

def add_rule(name: str, port: int, remotes: List[str]):
    """
    Allow 규칙 생성. remotes가 비면 규칙 삭제(=기본 인바운드 차단 상태 유지).
    """
    remove_rule(name)
    if not remotes:
        return
    if has_ps_cmdlets():
        remote_arg = ",".join(remotes)
        run_ps(
            f"New-NetFirewallRule -DisplayName '{name}' -Direction Inbound -Action Allow "
            f"-Protocol TCP -LocalPort {port} -RemoteAddress {remote_arg}"
        )
    else:
        converted = [cidr_to_netmask(r) for r in remotes]
        remote_arg = ",".join(converted)
        run(["netsh", "advfirewall", "firewall", "add", "rule",
             f"name={name}", "dir=in", "action=allow", "protocol=TCP",
             f"localport={port}", f"remoteip={remote_arg}"])

# ========= 실제 적용 상태 검사 =========
def fw_profiles_state() -> dict:
    """방화벽 프로필 상태 요약 (on/off, inbound/outbound)"""
    if has_ps_cmdlets():
        code, out, _ = run_ps("Get-NetFirewallProfile | Select-Object Name, Enabled, DefaultInboundAction, DefaultOutboundAction | ConvertTo-Json")
        if code == 0 and out:
            try:
                data = json.loads(out)
                if isinstance(data, dict): data = [data]
                return {row["Name"]: {"Enabled": row["Enabled"], "In": row["DefaultInboundAction"], "Out": row["DefaultOutboundAction"]} for row in data}
            except Exception:
                pass
    # netsh fallback
    state = {}
    code, out, _ = run(["netsh", "advfirewall", "show", "allprofiles"])
    if code == 0:
        cur = None
        for line in out.splitlines():
            s = line.strip()
            if s.endswith("Profile Settings:"):
                cur = s.split()[0]  # Domain/Private/Public
                state[cur] = {}
            if ":" in s and cur:
                k, v = [x.strip() for x in s.split(":", 1)]
                if k == "State":
                    state[cur]["Enabled"] = (v.lower() == "on")
                if k == "Inbound connections":
                    state[cur]["In"] = v
                if k == "Outbound connections":
                    state[cur]["Out"] = v
    return state

def rule_effect(name: str) -> dict:
    """규칙 존재/활성/RemoteAddress 목록 추출"""
    if has_ps_cmdlets():
        code, out, _ = run_ps(
            f"$r=Get-NetFirewallRule -DisplayName '{name}' -ErrorAction SilentlyContinue; "
            f"if($r){{ $a = ($r | Get-NetFirewallAddressFilter).RemoteAddress; "
            f" [pscustomobject]@{{Exists=$true; Enabled=$($r.Enabled); Action=$($r.Action); Remote=($a -join ',')}} | ConvertTo-Json }} "
            f"else {{ [pscustomobject]@{{Exists=$false}} | ConvertTo-Json }}"
        )
        if code == 0 and out:
            try: return json.loads(out)
            except Exception: pass
    # netsh fallback
    code, out, _ = run(["netsh", "advfirewall", "firewall", "show", "rule", f"name={name}", "verbose"])
    if code != 0 or "No rules match" in out:
        return {"Exists": False}
    exists = True
    enabled = "Yes" in out.split("Enabled:")[-1].splitlines()[0] if "Enabled:" in out else None
    action = out.split("Action:")[-1].splitlines()[0].strip() if "Action:" in out else None
    remote = None
    if "RemoteIP:" in out:
        remote = out.split("RemoteIP:")[-1].splitlines()[0].strip()
    return {"Exists": exists, "Enabled": enabled, "Action": action, "Remote": remote}

# ========= 동작 =========
def show_status(role: str, cfg: dict, auth: dict | None):
    print(f"\n=== 방화벽 상태(구성 기준) @ {now_str()} ===")
    print(f"- 현재 역할: {role}")
    who = "미로그인"
    if auth:
        who = f"{auth['username']} (role={auth['role']}, exp={auth['exp']})"
    print(f"- 로그인 상태: {who}")
    print("\n[허용 IP 목록 - 구성 파일]")
    for key, meta in RULES[role].items():
        lst = cfg[role].get(key, [])
        print(f"  - {key:6s} → {lst if lst else '[] (규칙 비활성/차단)'}")
    print("\n* 실제 적용 여부는 --verify 로 확인")

def show_verify(role: str, cfg: dict):
    print(f"\n=== 방화벽 실제 적용 검사 @ {now_str()} ===")
    prof = fw_profiles_state()
    if prof:
        print("[프로필 요약]")
        for k, v in prof.items():
            print(f"  - {k:7s}: Enabled={v.get('Enabled')}  In={v.get('In')}  Out={v.get('Out')}")
    else:
        print("  (프로필 상태를 읽지 못했습니다)")

    print("\n[규칙 존재/활성/원격주소]")
    for key, meta in RULES[role].items():
        name = meta["name"]
        want = cfg[role].get(key, [])
        eff = rule_effect(name)
        exists = eff.get("Exists", False)
        enabled = eff.get("Enabled", None)
        action = eff.get("Action", None)
        remote = eff.get("Remote", None)
        print(f"  - {key:6s} | Rule='{name}'")
        print(f"      구성목록  : {want if want else '[] (없으면 규칙 비활성=차단)'}")
        if not exists:
            print(f"      실제상태  : ❌ 규칙 없음")
        else:
            print(f"      실제상태  : ✅ Exists, Enabled={enabled}, Action={action}, Remote={remote or '(없음)'}")
        if want and not exists:
            print(f"      ▶ 권고: 구성엔 IP가 있는데 규칙이 없습니다. --apply 로 재적용 해주세요.")
        if not want and exists:
            print(f"      ▶ 권고: 구성은 비어있는데 규칙이 남아 있습니다. --apply 로 정리하세요.")

def apply_rules(role: str, cfg: dict):
    # 기본 인바운드 차단 + 허용 목록만 Allow 규칙으로 생성
    set_profile_defaults()
    for key, meta in RULES[role].items():
        name = meta["name"]; port = meta["port"]
        remotes = cfg[role].get(key, [])
        add_rule(name, port, remotes)
    print("[+] 방화벽 규칙 재적용 완료")

def ensure_admin_for_changes(auth: dict | None):
    if not auth:
        print("❌ 이 작업은 로그인 필요합니다. (observer/admin)", file=sys.stderr); sys.exit(1)
    if auth.get("role") != "admin":
        print("❌ 이 작업은 admin 권한이 필요합니다.", file=sys.stderr); sys.exit(1)
    if not is_admin():
        print("⚠ Windows 관리자 권한 PowerShell에서 재실행해야 규칙을 적용/수정할 수 있습니다.", file=sys.stderr); sys.exit(1)

# ========= 메인 =========
def main():
    ensure_windows()

    parser = argparse.ArgumentParser(description="로그인 연동 방화벽 관리자 (Allow-list)")
    parser.add_argument("--role", required=True, choices=["serverpc", "db", "backup"], help="이 머신의 역할")
    parser.add_argument("--status", action="store_true", help="구성 기준 목록 출력(로그인 불필요)")
    parser.add_argument("--verify", action="store_true", help="실제 방화벽 적용 상태 검사(로그인 불필요)")
    parser.add_argument("--list",   action="store_true", help="= --status")
    parser.add_argument("--apply",  action="store_true", help="구성대로 규칙 재적용(admin+관리자권한)")
    parser.add_argument("--add",    metavar="IP_OR_CIDR", help="허용 IP 추가(admin+관리자권한)")
    parser.add_argument("--remove", metavar="IP_OR_CIDR", help="허용 IP 제거(admin+관리자권한)")
    parser.add_argument("--rule",   choices=["flask","rdp","pg","mysql","sftp","smb"], help="대상 규칙(추가/삭제 시 필수)")
    args = parser.parse_args()

    role = args.role
    if args.rule and args.rule not in RULES[role]:
        print(f"❌ 이 역할({role})에는 사용할 수 없는 규칙키입니다: {args.rule}", file=sys.stderr)
        sys.exit(1)

    cfg = load_cfg()
    auth = verify_auth_state()  # None | {"username","role","exp"}

    # 조회/검증은 로그인·관리자권한 없이 허용
    if args.status or args.list or (not any([args.apply, args.add, args.remove])):
        show_status(role, cfg, auth); sys.exit(0)

    if args.verify:
        show_verify(role, cfg); sys.exit(0)

    # 여기부터는 admin + 관리자권한 필요
    ensure_admin_for_changes(auth)

    if args.add:
        if not args.rule:
            print("❌ --add 사용 시 --rule 필요합니다.", file=sys.stderr); sys.exit(1)
        lst = cfg[role].setdefault(args.rule, [])
        if args.add in lst:
            print(f"ℹ️ 이미 존재: {args.add}")
        else:
            lst.append(args.add); save_cfg(cfg)
            print(f"[+] 추가됨: {role}.{args.rule} <= {args.add}")
        apply_rules(role, cfg); sys.exit(0)

    if args.remove:
        if not args.rule:
            print("❌ --remove 사용 시 --rule 필요합니다.", file=sys.stderr); sys.exit(1)
        lst = cfg[role].setdefault(args.rule, [])
        if args.remove in lst:
            lst.remove(args.remove); save_cfg(cfg)
            print(f"[+] 제거됨: {role}.{args.rule} - {args.remove}")
        else:
            print("ℹ️ 목록에 없습니다.")
        apply_rules(role, cfg); sys.exit(0)

    if args.apply:
        apply_rules(role, cfg); sys.exit(0)

if __name__ == "__main__":
    main()


#C:\Users\zxc00\AppData\Local\Microsoft\WindowsApps\python3.11.exe "c:\Users\zxc00\OneDrive\바탕 화면\JIN\University\캡스톤\2학기\firewall_manager.py" --role serverpc --status
#    "--role",   choices=["serverpc", "db", "backup"], help="이 머신의 역할")
#    "--status", help="구성 기준 목록 출력(로그인 불필요)")
#    "--verify", help="실제 방화벽 적용 상태 검사(로그인 불필요)")
#    "--list",   help="= --status")
#    "--apply",  help="구성대로 규칙 재적용(admin+관리자권한)")
#    "--add",    help="허용 IP 추가(admin+관리자권한)")
#    "--remove", help="허용 IP 제거(admin+관리자권한)")
#    "--rule",   choices=["flask","rdp","pg","mysql","sftp","smb"], help="대상 규칙(추가/삭제 시 필수)")