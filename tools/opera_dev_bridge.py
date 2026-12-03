#!/usr/bin/env python3
r"""
OPERA Full Software-Developer Build Bridge
Exposes safe workspace-jailed source inspection, search, creation, editing, rollback,
and Gradle build + ADB deployment to Opera on the connected Android device.

Usage:
  python tools/opera_dev_bridge.py [--port 8765] [--project-root C:\VideoEditor]

With USB / wireless ADB connected:
  adb reverse tcp:8765 tcp:8765
Opera inside the phone can then reach http://127.0.0.1:8765 (or PC LAN IP:8765).
"""

import argparse
import http.server
import json
import os
import shutil
import socketserver
import subprocess
import sys
import threading
import time
import urllib.parse
from pathlib import Path

DEFAULT_PORT = 8765
PROJECT_ROOT = Path(__file__).resolve().parent.parent
BACKUP_DIR = PROJECT_ROOT / ".opera_backups"
IGNORED_DIRS = {".git", ".gradle", "build", ".idea", ".opera_backups", "captures", ".cxx"}
ALLOWED_TEXT_EXTS = {
    ".kt", ".java", ".xml", ".kts", ".gradle", ".properties", ".pro",
    ".json", ".txt", ".md", ".py", ".bat", ".sh"
}


def resolve_safe_path(rel_path: str) -> Path | None:
    if not rel_path or not isinstance(rel_path, str):
        return None
    cleaned = rel_path.strip().replace("\\", "/").lstrip("/")
    if not cleaned or ".." in cleaned.split("/"):
        return None
    candidate = (PROJECT_ROOT / cleaned).resolve()
    try:
        candidate.relative_to(PROJECT_ROOT.resolve())
    except ValueError:
        return None
    parts = set(candidate.relative_to(PROJECT_ROOT.resolve()).parts)
    if parts & IGNORED_DIRS:
        return None
    return candidate


def backup_file(target: Path) -> str | None:
    if not target.exists() or not target.is_file():
        return None
    rel = target.relative_to(PROJECT_ROOT.resolve())
    ts = int(time.time() * 1000)
    backup_target = BACKUP_DIR / f"{rel.as_posix().replace('/', '__')}.{ts}.bak"
    backup_target.parent.mkdir(parents=True, exist_ok=True)
    shutil.copy2(target, backup_target)
    return str(backup_target.relative_to(PROJECT_ROOT.resolve()))


def find_adb() -> str | None:
    which_adb = shutil.which("adb")
    if which_adb:
        return which_adb
    local_app = os.environ.get("LOCALAPPDATA", "")
    if local_app:
        cand = Path(local_app) / "Android" / "Sdk" / "platform-tools" / "adb.exe"
        if cand.exists():
            return str(cand)
    return None


def list_files_handler(body: dict) -> dict:
    subdir = (body.get("subdir") or "app/src/main").strip()
    ext_filter = (body.get("ext") or "").strip().lower()
    query = (body.get("query") or "").strip().lower()
    limit = min(int(body.get("limit") or 120), 300)

    base = PROJECT_ROOT if subdir in ("", ".", "/") else resolve_safe_path(subdir)
    if base is None or not base.exists():
        return {"ok": False, "error": f"Invalid directory: {subdir}"}

    results = []
    for root, dirs, files in os.walk(base):
        dirs[:] = [d for d in sorted(dirs) if d not in IGNORED_DIRS]
        for fname in sorted(files):
            fpath = Path(root) / fname
            rel = fpath.relative_to(PROJECT_ROOT.resolve()).as_posix()
            if ext_filter and not fname.lower().endswith(ext_filter):
                continue
            if query and query not in rel.lower():
                continue
            results.append(rel)
            if len(results) >= limit:
                return {"ok": True, "files": results, "truncated": True}
    return {"ok": True, "files": results, "truncated": False}


def search_handler(body: dict) -> dict:
    query = (body.get("query") or "").strip()
    if not query:
        return {"ok": False, "error": "Missing query"}
    subdir = (body.get("subdir") or "app/src/main").strip()
    base = PROJECT_ROOT if subdir in ("", ".", "/") else resolve_safe_path(subdir)
    if base is None or not base.exists():
        return {"ok": False, "error": f"Invalid directory: {subdir}"}

    q_lower = query.lower()
    matches = []
    limit = min(int(body.get("limit") or 40), 100)
    for root, dirs, files in os.walk(base):
        dirs[:] = [d for d in sorted(dirs) if d not in IGNORED_DIRS]
        for fname in sorted(files):
            fpath = Path(root) / fname
            if fpath.suffix.lower() not in ALLOWED_TEXT_EXTS:
                continue
            try:
                lines = fpath.read_text(encoding="utf-8", errors="ignore").splitlines()
            except Exception:
                continue
            rel = fpath.relative_to(PROJECT_ROOT.resolve()).as_posix()
            for idx, line in enumerate(lines, start=1):
                if q_lower in line.lower():
                    matches.append(f"{rel}:{idx}: {line.strip()[:140]}")
                    if len(matches) >= limit:
                        return {"ok": True, "matches": matches, "truncated": True}
    return {"ok": True, "matches": matches, "truncated": False}


def read_handler(body: dict) -> dict:
    rel_path = body.get("path") or ""
    target = resolve_safe_path(rel_path)
    if target is None or not target.exists() or not target.is_file():
        return {"ok": False, "error": f"File not found: {rel_path}"}
    start_line = max(1, int(body.get("startLine") or 1))
    end_line = max(start_line, int(body.get("endLine") or (start_line + 149)))
    if end_line - start_line > 250:
        end_line = start_line + 250

    lines = target.read_text(encoding="utf-8", errors="replace").splitlines()
    total = len(lines)
    selected = [
        f"{i}: {lines[i - 1]}"
        for i in range(start_line, min(end_line, total) + 1)
    ]
    return {
        "ok": True,
        "path": target.relative_to(PROJECT_ROOT.resolve()).as_posix(),
        "totalLines": total,
        "startLine": start_line,
        "endLine": min(end_line, total),
        "content": "\n".join(selected),
    }


def write_handler(body: dict) -> dict:
    rel_path = body.get("path") or ""
    content = body.get("content")
    if content is None:
        return {"ok": False, "error": "Missing content"}
    target = resolve_safe_path(rel_path)
    if target is None:
        return {"ok": False, "error": f"Blocked unsafe path: {rel_path}"}
    if target.suffix.lower() not in ALLOWED_TEXT_EXTS:
        return {"ok": False, "error": f"Unsupported file extension: {target.suffix}"}

    bak = backup_file(target)
    target.parent.mkdir(parents=True, exist_ok=True)
    target.write_text(str(content), encoding="utf-8")
    return {
        "ok": True,
        "path": target.relative_to(PROJECT_ROOT.resolve()).as_posix(),
        "backup": bak,
        "bytes": len(str(content).encode("utf-8")),
    }


def edit_handler(body: dict) -> dict:
    rel_path = body.get("path") or ""
    target_str = body.get("target")
    replacement_str = body.get("replacement")
    if target_str is None or replacement_str is None:
        return {"ok": False, "error": "Missing target or replacement"}

    target = resolve_safe_path(rel_path)
    if target is None or not target.exists() or not target.is_file():
        return {"ok": False, "error": f"File not found: {rel_path}"}

    original = target.read_text(encoding="utf-8")
    count = original.count(target_str)
    if count == 0:
        return {"ok": False, "error": "Target text not found verbatim in file. Read the exact lines first."}
    if count > 1 and not body.get("replaceAll", False):
        return {"ok": False, "error": f"Target text matched {count} times; provide more surrounding context."}

    bak = backup_file(target)
    updated = original.replace(target_str, replacement_str) if body.get("replaceAll") else original.replace(target_str, replacement_str, 1)
    target.write_text(updated, encoding="utf-8")
    return {
        "ok": True,
        "path": target.relative_to(PROJECT_ROOT.resolve()).as_posix(),
        "backup": bak,
        "replacements": count if body.get("replaceAll") else 1,
    }


def rollback_handler(body: dict) -> dict:
    rel_path = body.get("path") or ""
    target = resolve_safe_path(rel_path)
    if target is None:
        return {"ok": False, "error": f"Invalid path: {rel_path}"}
    rel_key = target.relative_to(PROJECT_ROOT.resolve()).as_posix().replace("/", "__")
    if not BACKUP_DIR.exists():
        return {"ok": False, "error": "No backups exist"}
    candidates = sorted(BACKUP_DIR.glob(f"{rel_key}.*.bak"))
    if not candidates:
        return {"ok": False, "error": f"No backup found for {rel_path}"}
    latest = candidates[-1]
    shutil.copy2(latest, target)
    return {
        "ok": True,
        "restoredPath": target.relative_to(PROJECT_ROOT.resolve()).as_posix(),
        "fromBackup": latest.name,
    }


def build_handler(body: dict) -> dict:
    should_install = bool(body.get("install", True))
    gradlew = PROJECT_ROOT / ("gradlew.bat" if os.name == "nt" else "gradlew")
    if not gradlew.exists():
        return {"ok": False, "error": "Gradle wrapper not found in workspace"}

    cmd = [str(gradlew), "assembleDebug", "--console=plain"]
    proc = subprocess.run(
        cmd,
        cwd=str(PROJECT_ROOT),
        capture_output=True,
        text=True,
        timeout=240,
    )
    combined = (proc.stdout or "") + "\n" + (proc.stderr or "")
    lines = [l for l in combined.splitlines() if l.strip()]

    if proc.returncode != 0:
        err_lines = [l for l in lines if l.startswith("e: ") or "FAILURE:" in l or "error:" in l.lower()]
        tail = err_lines[-20:] if err_lines else lines[-25:]
        return {
            "ok": False,
            "stage": "compile",
            "exitCode": proc.returncode,
            "errors": "\n".join(tail),
        }

    apk_path = PROJECT_ROOT / "app" / "build" / "outputs" / "apk" / "debug" / "app-debug.apk"
    install_note = "APK compiled cleanly."
    will_install = False
    if should_install and apk_path.exists():
        adb = find_adb()
        if adb:
            will_install = True
            install_note = "APK compiled cleanly! Deploying via ADB and relaunching OPERA in 1.5s..."
            def delayed_install():
                time.sleep(1.5)
                try:
                    inst = subprocess.run(
                        [adb, "install", "-r", str(apk_path)],
                        cwd=str(PROJECT_ROOT),
                        capture_output=True,
                        text=True,
                        timeout=90,
                    )
                    if inst.returncode == 0 and "Success" in (inst.stdout + inst.stderr):
                        subprocess.run(
                            [adb, "shell", "am", "start", "-n", "ai.jarvis.app/.MainActivity"],
                            check=False,
                            timeout=10,
                        )
                except Exception as exc:
                    sys.stderr.write(f"[OperaDevBridge] Delayed ADB install error: {exc}\n")

            threading.Thread(target=delayed_install, daemon=True).start()
        else:
            install_note = "APK built, ADB not found on PATH. Download from /apk/app-debug.apk to install."

    return {
        "ok": True,
        "stage": "complete",
        "installed": will_install,
        "message": install_note,
        "apkSizeMb": round(apk_path.stat().st_size / (1024 * 1024), 2) if apk_path.exists() else 0,
    }


class DevBridgeHandler(http.server.BaseHTTPRequestHandler):
    def _send_json(self, code: int, payload: dict):
        data = json.dumps(payload, indent=2).encode("utf-8")
        self.send_response(code)
        self.send_header("Content-Type", "application/json; charset=utf-8")
        self.send_header("Content-Length", str(len(data)))
        self.end_headers()
        self.wfile.write(data)

    def do_GET(self):
        parsed = urllib.parse.urlparse(self.path)
        if parsed.path == "/status":
            adb = find_adb()
            devices = []
            if adb:
                try:
                    out = subprocess.check_output([adb, "devices"], text=True, timeout=5)
                    for line in out.splitlines()[1:]:
                        if "\tdevice" in line:
                            devices.append(line.split("\t")[0])
                except Exception:
                    pass
            self._send_json(200, {
                "ok": True,
                "service": "OPERA Full-Repo Dev Bridge",
                "projectRoot": str(PROJECT_ROOT),
                "adbAvailable": adb is not None,
                "connectedDevices": devices,
                "gradlewExists": (PROJECT_ROOT / "gradlew.bat").exists() or (PROJECT_ROOT / "gradlew").exists(),
            })
        elif parsed.path == "/apk/app-debug.apk":
            apk_path = PROJECT_ROOT / "app" / "build" / "outputs" / "apk" / "debug" / "app-debug.apk"
            if not apk_path.exists():
                self._send_json(404, {"ok": False, "error": "APK not built yet"})
                return
            data = apk_path.read_bytes()
            self.send_response(200)
            self.send_header("Content-Type", "application/vnd.android.package-archive")
            self.send_header("Content-Length", str(len(data)))
            self.end_headers()
            self.wfile.write(data)
        else:
            self._send_json(404, {"ok": False, "error": "Unknown GET endpoint"})

    def do_POST(self):
        length = int(self.headers.get("Content-Length") or 0)
        raw = self.rfile.read(length) if length > 0 else b"{}"
        try:
            body = json.loads(raw.decode("utf-8"))
        except Exception:
            self._send_json(400, {"ok": False, "error": "Invalid JSON body"})
            return

        routes = {
            "/list": list_files_handler,
            "/search": search_handler,
            "/read": read_handler,
            "/write": write_handler,
            "/edit": edit_handler,
            "/rollback": rollback_handler,
            "/build": build_handler,
        }
        handler = routes.get(self.path)
        if not handler:
            self._send_json(404, {"ok": False, "error": f"Unknown endpoint: {self.path}"})
            return

        try:
            res = handler(body)
            self._send_json(200 if res.get("ok") else 400, res)
        except Exception as exc:
            self._send_json(500, {"ok": False, "error": str(exc)})

    def log_message(self, format, *args):
        sys.stderr.write(f"[OperaDevBridge] {self.address_string()} - {format % args}\n")


class ReusableTCPServer(socketserver.ThreadingMixIn, socketserver.TCPServer):
    allow_reuse_address = True


def main():
    global PROJECT_ROOT, BACKUP_DIR
    parser = argparse.ArgumentParser(description="OPERA Full-Repo Dev Bridge")
    parser.add_argument("--port", type=int, default=DEFAULT_PORT)
    parser.add_argument("--project-root", type=str, default=str(PROJECT_ROOT))
    args = parser.parse_args()

    PROJECT_ROOT = Path(args.project_root).resolve()
    BACKUP_DIR = PROJECT_ROOT / ".opera_backups"

    adb = find_adb()
    if adb:
        try:
            subprocess.run([adb, "reverse", f"tcp:{args.port}", f"tcp:{args.port}"], check=False, timeout=5)
        except Exception:
            pass

    print(f"OPERA Dev Bridge running on 0.0.0.0:{args.port} for {PROJECT_ROOT}")
    with ReusableTCPServer(("0.0.0.0", args.port), DevBridgeHandler) as httpd:
        try:
            httpd.serve_forever()
        except KeyboardInterrupt:
            print("\nShutting down Dev Bridge.")


if __name__ == "__main__":
    main()
