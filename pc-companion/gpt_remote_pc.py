#!/usr/bin/env python3
"""
GPT Remote PC - Windows/macOS/Linux Desktop Companion App
Provides:
1. Dark Desktop Dashboard GUI + System Tray Icon
2. Remote Mouse, Touchpad, Absolute Tap, Keyboard, Media & App Launch (TCP 58765)
3. UDP Auto-Discovery (UDP 58766)
4. Live PC-to-Phone Screen Streaming (TCP 58767)
5. Two-Way File Transfer & Phone-to-PC Screen Viewer (HTTP 58768)
"""

import ctypes
import http.client
import http.server
import io
import json
import os
import platform
import shutil
import socket
import socketserver
import struct
import subprocess
import sys
import threading
import time
import urllib.error
import urllib.parse
import urllib.request
import uuid
import webbrowser

TCP_PORT = 58765
UDP_DISCOVERY_PORT = 58766
TV_BEACON_PORT = 58769
SCREEN_PORT = 58767
FILE_HTTP_PORT = 58768
DISCOVER_MAGIC = b"GPT_REMOTE_DISCOVER_V1"
CONFIG_FILE = os.path.join(os.path.expanduser("~"), ".gpt_remote_pc.json")


def load_pc_config() -> dict:
    try:
        if os.path.isfile(CONFIG_FILE):
            with open(CONFIG_FILE, "r", encoding="utf-8") as fh:
                data = json.load(fh)
                if isinstance(data, dict):
                    return data
    except Exception:
        pass
    return {}


def save_pc_config(data: dict) -> None:
    try:
        cur = load_pc_config()
        cur.update(data)
        with open(CONFIG_FILE, "w", encoding="utf-8") as fh:
            json.dump(cur, fh, indent=2)
    except Exception:
        pass


def default_shared_dir() -> str:
    cfg_dir = str(load_pc_config().get("shared_dir", "")).strip()
    if cfg_dir:
        try:
            os.makedirs(cfg_dir, exist_ok=True)
            if os.path.isdir(cfg_dir):
                return cfg_dir
        except OSError:
            pass
    downloads = os.path.join(os.path.expanduser("~"), "Downloads", "GptRemote")
    os.makedirs(downloads, exist_ok=True)
    return downloads


# ---- Input Backends ----

class InputBackend:
    def move(self, dx: int, dy: int) -> None:
        raise NotImplementedError

    def move_abs(self, nx: float, ny: float, click: bool = False) -> None:
        raise NotImplementedError

    def scroll(self, dy: int) -> None:
        raise NotImplementedError

    def click(self, btn: str) -> None:
        raise NotImplementedError

    def key(self, code: str) -> None:
        raise NotImplementedError

    def text(self, s: str) -> None:
        raise NotImplementedError

    def launch(self, app: str) -> None:
        urls = {
            "browser": "https://www.google.com",
            "youtube": "https://www.youtube.com",
            "netflix": "https://www.netflix.com",
        }
        if app in urls:
            webbrowser.open(urls[app])
            return
        system = platform.system()
        if system == "Windows":
            cmds = {
                "files": ["explorer.exe"],
                "calc": ["calc.exe"],
                "terminal": ["cmd.exe"],
                "taskmgr": ["taskmgr.exe"],
                "settings": ["cmd.exe", "/c", "start", "ms-settings:"],
            }
            if app in cmds:
                subprocess.Popen(cmds[app])
        elif system == "Darwin":
            mac_apps = {
                "files": ["open", "."],
                "calc": ["open", "-a", "Calculator"],
                "terminal": ["open", "-a", "Terminal"],
                "settings": ["open", "x-apple.systempreferences:"],
            }
            if app in mac_apps:
                subprocess.Popen(mac_apps[app])
        else:
            linux_apps = {
                "files": ["xdg-open", "."],
                "calc": ["gnome-calculator"],
                "terminal": ["x-terminal-emulator"],
            }
            if app in linux_apps:
                subprocess.Popen(linux_apps[app])

    def close_app(self, app: str) -> None:
        system = platform.system()
        if system == "Windows":
            proc_map = {
                "calc": ["CalculatorApp.exe", "calc.exe"],
                "terminal": ["cmd.exe", "WindowsTerminal.exe"],
                "taskmgr": ["Taskmgr.exe"],
                "settings": ["SystemSettings.exe"],
                "browser": ["chrome.exe", "msedge.exe", "firefox.exe", "brave.exe"],
                "youtube": ["chrome.exe", "msedge.exe"],
                "netflix": ["chrome.exe", "msedge.exe"],
            }
            targets = proc_map.get(app, [])
            killed = False
            for exe in targets:
                try:
                    res = subprocess.run(
                        ["taskkill", "/F", "/IM", exe],
                        capture_output=True,
                        creationflags=0x08000000,
                    )
                    if res.returncode == 0:
                        killed = True
                except Exception:
                    pass
            if not killed:
                try:
                    # Fallback: close foreground window cleanly via Alt+F4
                    user32 = ctypes.windll.user32
                    user32.keybd_event(0x12, 0, 0, 0)
                    user32.keybd_event(0x73, 0, 0, 0)
                    user32.keybd_event(0x73, 0, 2, 0)
                    user32.keybd_event(0x12, 0, 2, 0)
                except Exception:
                    pass
        elif system == "Darwin":
            mac_procs = {"calc": "Calculator", "terminal": "Terminal", "browser": "Safari"}
            name = mac_procs.get(app)
            if name:
                subprocess.Popen(["pkill", "-x", name])
        else:
            linux_procs = {"calc": "gnome-calculator", "terminal": "x-terminal-emulator"}
            name = linux_procs.get(app)
            if name:
                subprocess.Popen(["pkill", "-f", name])


def create_backend() -> InputBackend:
    if platform.system() == "Windows":
        return WindowsBackend()
    return PynputBackend()


class WindowsBackend(InputBackend):
    """Zero-dependency Windows mouse/keyboard backend via user32.SendInput."""

    INPUT_MOUSE = 0
    INPUT_KEYBOARD = 1
    MOUSEEVENTF_MOVE = 0x0001
    MOUSEEVENTF_LEFTDOWN = 0x0002
    MOUSEEVENTF_LEFTUP = 0x0004
    MOUSEEVENTF_RIGHTDOWN = 0x0008
    MOUSEEVENTF_RIGHTUP = 0x0010
    MOUSEEVENTF_MIDDLEDOWN = 0x0020
    MOUSEEVENTF_MIDDLEUP = 0x0040
    MOUSEEVENTF_WHEEL = 0x0800
    MOUSEEVENTF_ABSOLUTE = 0x8000
    KEYEVENTF_KEYUP = 0x0002
    KEYEVENTF_UNICODE = 0x0004

    VK_MAP = {
        "backspace": 0x08,
        "tab": 0x09,
        "enter": 0x0D,
        "esc": 0x1B,
        "page_up": 0x21,
        "page_down": 0x22,
        "left": 0x25,
        "up": 0x26,
        "right": 0x27,
        "down": 0x28,
        "win": 0x5B,
        "menu": 0x5D,
        "mute": 0xAD,
        "vol_down": 0xAE,
        "vol_up": 0xAF,
        "next": 0xB0,
        "prev": 0xB1,
        "stop": 0xB2,
        "play_pause": 0xB3,
        "search": 0xAA,
        **{str(i): 0x30 + i for i in range(10)},
    }

    def __init__(self) -> None:
        from ctypes import wintypes

        class MOUSEINPUT(ctypes.Structure):
            _fields_ = [
                ("dx", wintypes.LONG),
                ("dy", wintypes.LONG),
                ("mouseData", wintypes.DWORD),
                ("dwFlags", wintypes.DWORD),
                ("time", wintypes.DWORD),
                ("dwExtraInfo", ctypes.POINTER(ctypes.c_ulong)),
            ]

        class KEYBDINPUT(ctypes.Structure):
            _fields_ = [
                ("wVk", wintypes.WORD),
                ("wScan", wintypes.WORD),
                ("dwFlags", wintypes.DWORD),
                ("time", wintypes.DWORD),
                ("dwExtraInfo", ctypes.POINTER(ctypes.c_ulong)),
            ]

        class HARDWAREINPUT(ctypes.Structure):
            _fields_ = [
                ("uMsg", wintypes.DWORD),
                ("wParamL", wintypes.WORD),
                ("wParamH", wintypes.WORD),
            ]

        class _INPUT_UNION(ctypes.Union):
            _fields_ = [("mi", MOUSEINPUT), ("ki", KEYBDINPUT), ("hi", HARDWAREINPUT)]

        class INPUT(ctypes.Structure):
            _fields_ = [("type", wintypes.DWORD), ("union", _INPUT_UNION)]

        self._INPUT = INPUT
        self._MOUSEINPUT = MOUSEINPUT
        self._KEYBDINPUT = KEYBDINPUT
        self._user32 = ctypes.windll.user32

    def _send(self, *inputs) -> None:
        arr = (self._INPUT * len(inputs))(*inputs)
        self._user32.SendInput(len(inputs), arr, ctypes.sizeof(self._INPUT))

    def _mouse(self, flags: int, dx: int = 0, dy: int = 0, data: int = 0) -> None:
        inp = self._INPUT(type=self.INPUT_MOUSE)
        inp.union.mi = self._MOUSEINPUT(dx=dx, dy=dy, mouseData=data, dwFlags=flags, time=0, dwExtraInfo=None)
        self._send(inp)

    def _vk(self, vk: int, key_up: bool = False) -> object:
        inp = self._INPUT(type=self.INPUT_KEYBOARD)
        flags = self.KEYEVENTF_KEYUP if key_up else 0
        inp.union.ki = self._KEYBDINPUT(wVk=vk, wScan=0, dwFlags=flags, time=0, dwExtraInfo=None)
        return inp

    def _combo(self, mod_vk: int, key_vk: int) -> None:
        self._send(
            self._vk(mod_vk, False),
            self._vk(key_vk, False),
            self._vk(key_vk, True),
            self._vk(mod_vk, True),
        )

    def move(self, dx: int, dy: int) -> None:
        self._mouse(self.MOUSEEVENTF_MOVE, dx=dx, dy=dy)

    def move_abs(self, nx: float, ny: float, click: bool = False) -> None:
        nx = max(0.0, min(1.0, nx))
        ny = max(0.0, min(1.0, ny))
        ax = int(nx * 65535)
        ay = int(ny * 65535)
        self._mouse(self.MOUSEEVENTF_MOVE | self.MOUSEEVENTF_ABSOLUTE, dx=ax, dy=ay)
        if click:
            self.click("left")

    def scroll(self, dy: int) -> None:
        self._mouse(self.MOUSEEVENTF_WHEEL, data=int(dy * 120) & 0xFFFFFFFF)

    def click(self, btn: str) -> None:
        if btn == "right":
            self._mouse(self.MOUSEEVENTF_RIGHTDOWN)
            self._mouse(self.MOUSEEVENTF_RIGHTUP)
        elif btn == "middle":
            self._mouse(self.MOUSEEVENTF_MIDDLEDOWN)
            self._mouse(self.MOUSEEVENTF_MIDDLEUP)
        else:
            self._mouse(self.MOUSEEVENTF_LEFTDOWN)
            self._mouse(self.MOUSEEVENTF_LEFTUP)

    def key(self, code: str) -> None:
        if code == "alt_tab":
            self._combo(0x12, 0x09)
        elif code == "copy":
            self._combo(0x11, 0x43)
        elif code == "paste":
            self._combo(0x11, 0x56)
        elif code == "desktop":
            self._combo(0x5B, 0x44)
        elif code == "settings":
            self._combo(0x5B, 0x49)
        elif code == "lock":
            self._user32.LockWorkStation()
        elif code in self.VK_MAP:
            vk = self.VK_MAP[code]
            self._send(self._vk(vk, False), self._vk(vk, True))

    def text(self, s: str) -> None:
        events = []
        for ch in s:
            if ch == "\n":
                events.extend([self._vk(0x0D, False), self._vk(0x0D, True)])
            else:
                code_unit = ord(ch)
                down = self._INPUT(type=self.INPUT_KEYBOARD)
                down.union.ki = self._KEYBDINPUT(0, code_unit, self.KEYEVENTF_UNICODE, 0, None)
                up = self._INPUT(type=self.INPUT_KEYBOARD)
                up.union.ki = self._KEYBDINPUT(0, code_unit, self.KEYEVENTF_UNICODE | self.KEYEVENTF_KEYUP, 0, None)
                events.extend([down, up])
        if events:
            self._send(*events)


class PynputBackend(InputBackend):
    """Cross-platform backend for macOS / Linux using pynput."""

    def __init__(self) -> None:
        try:
            from pynput.keyboard import Controller as KbController, Key
            from pynput.mouse import Button, Controller as MouseController
        except ImportError as exc:
            raise SystemExit("Install pynput on macOS/Linux: pip install pynput") from exc

        self.mouse = MouseController()
        self.kb = KbController()
        self.Button = Button
        self.Key = Key
        self.key_map = {
            "enter": Key.enter,
            "esc": Key.esc,
            "backspace": Key.backspace,
            "tab": Key.tab,
            "up": Key.up,
            "down": Key.down,
            "left": Key.left,
            "right": Key.right,
            "win": Key.cmd,
            "menu": Key.menu,
            "vol_up": Key.media_volume_up,
            "vol_down": Key.media_volume_down,
            "mute": Key.media_volume_mute,
            "play_pause": Key.media_play_pause,
            "next": Key.media_next,
            "prev": Key.media_previous,
            "page_up": Key.page_up,
            "page_down": Key.page_down,
        }

    def move(self, dx: int, dy: int) -> None:
        self.mouse.move(dx, dy)

    def move_abs(self, nx: float, ny: float, click: bool = False) -> None:
        # Basic fallback without screen dimensions
        if click:
            self.click("left")

    def scroll(self, dy: int) -> None:
        self.mouse.scroll(0, dy)

    def click(self, btn: str) -> None:
        target = {"right": self.Button.right, "middle": self.Button.middle}.get(btn, self.Button.left)
        self.mouse.click(target)

    def key(self, code: str) -> None:
        if code in self.key_map:
            k = self.key_map[code]
            self.kb.press(k)
            self.kb.release(k)
        elif len(code) == 1:
            self.kb.type(code)

    def text(self, s: str) -> None:
        self.kb.type(s)


# ---- Screen Capture Helper ----

def _overlay_windows_cursor(
    img,
    mon_left: int = 0,
    mon_top: int = 0,
    mon_w: int = 0,
    mon_h: int = 0,
):
    """Draws the live Windows mouse cursor arrow onto the captured screen image."""
    if platform.system() != "Windows":
        return img
    try:
        from ctypes import wintypes
        from PIL import ImageDraw

        class _CURSORINFO(ctypes.Structure):
            _fields_ = [
                ("cbSize", wintypes.DWORD),
                ("flags", wintypes.DWORD),
                ("hCursor", wintypes.HANDLE),
                ("ptScreenPos", wintypes.POINT),
            ]

        user32 = ctypes.windll.user32
        user32.GetCursorInfo.argtypes = [ctypes.c_void_p]
        user32.GetCursorInfo.restype = wintypes.BOOL
        ci = _CURSORINFO()
        ci.cbSize = ctypes.sizeof(_CURSORINFO)
        if not user32.GetCursorInfo(ctypes.byref(ci)):
            return img
        if (ci.flags & 0x00000001) == 0:
            return img

        px = ci.ptScreenPos.x - mon_left
        py = ci.ptScreenPos.y - mon_top
        if mon_w > 0 and mon_h > 0:
            cx = int(round(px * (img.width / float(mon_w))))
            cy = int(round(py * (img.height / float(mon_h))))
        else:
            cx, cy = int(px), int(py)
        if not (0 <= cx < img.width and 0 <= cy < img.height):
            return img

        draw = ImageDraw.Draw(img)
        sc = max(1.0, img.height / 760.0)
        pts = [
            (cx, cy),
            (cx, cy + int(round(19 * sc))),
            (cx + int(round(4.5 * sc)), cy + int(round(14.5 * sc))),
            (cx + int(round(7.8 * sc)), cy + int(round(21.5 * sc))),
            (cx + int(round(10.5 * sc)), cy + int(round(20.2 * sc))),
            (cx + int(round(7.2 * sc)), cy + int(round(13.2 * sc))),
            (cx + int(round(13.5 * sc)), cy + int(round(13.2 * sc))),
        ]
        draw.polygon(pts, fill=(255, 255, 255), outline=(15, 23, 42))
    except Exception:
        pass
    return img


def capture_pc_jpeg(
    max_width: int = 1920,
    quality: int = 76,
    sct_ctx=None,
) -> bytes | None:
    """Captures the primary PC screen as JPEG bytes with live cursor overlay."""
    try:
        from PIL import Image
    except ImportError:
        return None

    img = None
    mon_left, mon_top, mon_w, mon_h = 0, 0, 0, 0
    try:
        if sct_ctx is not None:
            mon = sct_ctx.monitors[1] if len(sct_ctx.monitors) > 1 else sct_ctx.monitors[0]
            raw = sct_ctx.grab(mon)
            mon_left = int(mon.get("left", 0))
            mon_top = int(mon.get("top", 0))
            mon_w = int(mon.get("width", raw.size[0]))
            mon_h = int(mon.get("height", raw.size[1]))
            img = Image.frombytes("RGB", raw.size, raw.bgra, "raw", "BGRX")
        else:
            import mss  # type: ignore
            with mss.mss() as sct:
                mon = sct.monitors[1] if len(sct.monitors) > 1 else sct.monitors[0]
                raw = sct.grab(mon)
                mon_left = int(mon.get("left", 0))
                mon_top = int(mon.get("top", 0))
                mon_w = int(mon.get("width", raw.size[0]))
                mon_h = int(mon.get("height", raw.size[1]))
                img = Image.frombytes("RGB", raw.size, raw.bgra, "raw", "BGRX")
    except Exception:
        try:
            from PIL import ImageGrab
            img = ImageGrab.grab()
            mon_w, mon_h = img.size
        except Exception:
            img = None

    if img is None:
        return None

    img = _overlay_windows_cursor(img, mon_left, mon_top, mon_w, mon_h)

    w, h = img.size
    if w > max_width:
        new_h = max(1, int(h * (max_width / float(w))))
        img = img.resize((max_width, new_h), Image.Resampling.BILINEAR)

    buf = io.BytesIO()
    img.save(buf, format="JPEG", quality=quality, optimize=False)
    return buf.getvalue()


# ---- Networking Helpers & State ----

def get_local_ips() -> list[str]:
    ips: list[str] = []
    try:
        probe = socket.socket(socket.AF_INET, socket.SOCK_DGRAM)
        probe.connect(("8.8.8.8", 80))
        primary = probe.getsockname()[0]
        probe.close()
        if primary and not primary.startswith("127."):
            ips.append(primary)
    except OSError:
        pass
    try:
        for info in socket.getaddrinfo(socket.gethostname(), None, socket.AF_INET):
            ip = info[4][0]
            if ip and not ip.startswith("127.") and ip not in ips:
                ips.append(ip)
    except OSError:
        pass
    return ips


def format_speed(bps: float) -> str:
    if bps <= 0:
        return "0 KB/s"
    kbps = bps / 1024.0
    if kbps < 1024.0:
        return f"{kbps:.0f} KB/s"
    return f"{kbps / 1024.0:.2f} MB/s"


class RemoteServerState:
    def __init__(self) -> None:
        self._lock = threading.Lock()
        self.active_clients: set[str] = set()
        self.shared_dir: str = default_shared_dir()
        cfg = load_pc_config()
        self.tv_host: str = str(cfg.get("tv_host", "")).strip()
        self.tv_pair_code: str = str(cfg.get("tv_pair_code", "")).strip()
        self.tv_transfer_history: list[dict] = []
        self.allow_pc_screen_share: bool = True
        self.latest_phone_frame: bytes | None = None
        self.latest_phone_frame_ts: float = 0.0
        self.bind_errors: list[str] = []
        self.transfer_info: dict | None = None
        self.transfer_history: list[dict] = []
        self.transfer_cancel_event = threading.Event()
        self.cancelled_sessions: set[str] = set()
        self.paused_sessions: set[str] = set()
        self.session_control_commands: dict[str, str] = {}
        self.active_transfer_session: str | None = None
        self.upload_parts: dict[str, tuple[str, str]] = {}
        self.on_change = None
        self.on_files_change = None
        self.on_phone_frame = None
        self.on_transfer = None

    def request_pause_or_resume_transfer(self, session_id: str = "") -> None:
        with self._lock:
            target_sid = session_id or self.active_transfer_session or ""
            info = self.transfer_info
            if not info:
                return
            was_paused = bool(info.get("paused")) or (bool(target_sid) and target_sid in self.paused_sessions)
            info_name = info.get("filename", "transfer")
            info_done = int(info.get("done", 0))
            info_total = int(info.get("total", max(1, info_done)))
            if was_paused:
                if target_sid:
                    self.paused_sessions.discard(target_sid)
                    self.session_control_commands[target_sid] = "resume"
                new_dir = "Receiving from Phone"
                new_paused = False
            else:
                if target_sid:
                    self.paused_sessions.add(target_sid)
                    self.session_control_commands[target_sid] = "pause"
                new_dir = "Paused"
                new_paused = True
        self.update_transfer(new_dir, info_name, info_done, info_total, True, 0.0, paused=new_paused)

    def set_remote_paused(self, session_id: str, paused: bool) -> None:
        with self._lock:
            target_sid = session_id or self.active_transfer_session or ""
            if target_sid:
                if paused:
                    self.paused_sessions.add(target_sid)
                else:
                    self.paused_sessions.discard(target_sid)
            info = self.transfer_info
            if not info:
                return
            info_name = info.get("filename", "transfer")
            info_done = int(info.get("done", 0))
            info_total = int(info.get("total", max(1, info_done)))
        if paused:
            self.update_transfer("Paused", info_name, info_done, info_total, True, 0.0, paused=True)
        else:
            self.update_transfer("Receiving from Phone", info_name, info_done, info_total, True, 0.0, paused=False)

    def pop_control_command(self, session_id: str) -> tuple[str, bool]:
        sid = session_id.strip()
        with self._lock:
            if not sid:
                return "none", False
            action = self.session_control_commands.pop(sid, "none")
            is_paused = sid in self.paused_sessions
            return action, is_paused

    def request_cancel_transfer(self, session_id: str = "") -> None:
        target_sid = session_id or self.active_transfer_session or ""
        info_name = "transfer"
        info_done = 0
        with self._lock:
            if target_sid:
                self.cancelled_sessions.add(target_sid)
                self.paused_sessions.discard(target_sid)
                self.session_control_commands[target_sid] = "cancel"
            else:
                self.transfer_cancel_event.set()
            if self.transfer_info:
                info_name = self.transfer_info.get("filename", "transfer")
                info_done = int(self.transfer_info.get("done", 0))
            part_entry = self.upload_parts.pop(target_sid, None) if target_sid else None
        if part_entry and os.path.isfile(part_entry[0]):
            try:
                os.remove(part_entry[0])
            except OSError:
                pass
        if info_name:
            self.update_transfer("Cancelled", info_name, info_done, max(1, info_done), False, 0.0, paused=False)
            self.record_history("cancelled", info_name, info_done, "", 0.0)

    def report_bind_error(self, msg: str) -> None:
        with self._lock:
            self.bind_errors.append(msg)
            cb = self.on_change
        if cb:
            cb()

    def update_transfer(
        self,
        direction: str,
        filename: str,
        done_bytes: int,
        total_bytes: int,
        active: bool = True,
        speed_bps: float = 0.0,
        paused: bool = False,
    ) -> None:
        with self._lock:
            self.transfer_info = {
                "direction": direction,
                "filename": filename,
                "done": done_bytes,
                "total": total_bytes,
                "active": active,
                "speed_bps": speed_bps,
                "paused": paused,
            }
            cb = self.on_transfer
        if cb:
            cb()

    def record_history(
        self,
        kind: str,
        filename: str,
        size_bytes: int,
        path: str,
        speed_bps: float = 0.0,
    ) -> None:
        with self._lock:
            self.transfer_history.insert(
                0,
                {
                    "kind": kind,
                    "filename": filename,
                    "size": size_bytes,
                    "path": path,
                    "speed_bps": speed_bps,
                    "ts": time.strftime("%H:%M"),
                },
            )
            if len(self.transfer_history) > 100:
                del self.transfer_history[100:]
            cb_files = self.on_files_change
        if cb_files:
            cb_files()

    def record_tv_history(
        self,
        kind: str,
        filename: str,
        size_bytes: int,
        path: str,
        speed_bps: float = 0.0,
        status: str = "Completed",
    ) -> None:
        with self._lock:
            self.tv_transfer_history.insert(
                0,
                {
                    "kind": kind,
                    "filename": filename,
                    "size": size_bytes,
                    "path": path,
                    "speed_bps": speed_bps,
                    "status": status,
                    "ts": time.strftime("%H:%M"),
                },
            )
            if len(self.tv_transfer_history) > 120:
                del self.tv_transfer_history[120:]

    def add_client(self, addr_str: str) -> None:
        with self._lock:
            self.active_clients.add(addr_str)
            cb = self.on_change
        if cb:
            cb()

    def remove_client(self, addr_str: str) -> None:
        with self._lock:
            self.active_clients.discard(addr_str)
            cb = self.on_change
        if cb:
            cb()

    def count(self) -> int:
        with self._lock:
            return len(self.active_clients)

    def notify_files_changed(self) -> None:
        cb = self.on_files_change
        if cb:
            cb()

    def update_phone_frame(self, jpeg_bytes: bytes) -> None:
        with self._lock:
            self.latest_phone_frame = jpeg_bytes
            self.latest_phone_frame_ts = time.time()
            cb = self.on_phone_frame
        if cb:
            cb(jpeg_bytes)


def _bind_server_sock(sock: socket.socket) -> None:
    if platform.system() == "Windows" and hasattr(socket, "SO_EXCLUSIVEADDRUSE"):
        sock.setsockopt(socket.SOL_SOCKET, socket.SO_EXCLUSIVEADDRUSE, 1)
    else:
        sock.setsockopt(socket.SOL_SOCKET, socket.SO_REUSEADDR, 1)


def udp_discovery_loop(state: RemoteServerState, stop_event: threading.Event) -> None:
    sock = socket.socket(socket.AF_INET, socket.SOCK_DGRAM)
    _bind_server_sock(sock)
    sock.settimeout(1.0)
    try:
        sock.bind(("", UDP_DISCOVERY_PORT))
    except OSError as exc:
        state.report_bind_error(f"UDP {UDP_DISCOVERY_PORT}: {exc}")
        sock.close()
        return
    announce = json.dumps({
        "type": "announce",
        "name": socket.gethostname(),
        "os": platform.system(),
        "port": TCP_PORT,
        "screenPort": SCREEN_PORT,
        "filePort": FILE_HTTP_PORT,
    }).encode("utf-8")

    try:
        while not stop_event.is_set():
            try:
                data, addr = sock.recvfrom(1024)
                if data.strip() == DISCOVER_MAGIC:
                    sock.sendto(announce, addr)
            except socket.timeout:
                continue
            except OSError:
                break
    finally:
        sock.close()


def handle_client(
    conn: socket.socket,
    addr: tuple,
    backend: InputBackend,
    state: RemoteServerState,
) -> None:
    tag = f"{addr[0]}:{addr[1]}"
    state.add_client(tag)
    conn.setsockopt(socket.IPPROTO_TCP, socket.TCP_NODELAY, 1)
    try:
        conn.setsockopt(socket.SOL_SOCKET, socket.SO_KEEPALIVE, 1)
    except OSError:
        pass
    try:
        hello = json.dumps({
            "type": "announce",
            "name": socket.gethostname(),
            "os": platform.system(),
            "port": TCP_PORT,
            "screenPort": SCREEN_PORT,
            "filePort": FILE_HTTP_PORT,
        }) + "\n"
        conn.sendall(hello.encode("utf-8"))
    except OSError:
        pass

    buf = ""
    try:
        while True:
            chunk = conn.recv(4096)
            if not chunk:
                break
            buf += chunk.decode("utf-8", errors="ignore")
            while "\n" in buf:
                line, buf = buf.split("\n", 1)
                if not line.strip():
                    continue
                try:
                    msg = json.loads(line)
                except Exception:
                    continue
                t = msg.get("t")
                if t == "move":
                    backend.move(int(msg.get("dx", 0)), int(msg.get("dy", 0)))
                elif t == "tap_abs":
                    backend.move_abs(float(msg.get("nx", 0.5)), float(msg.get("ny", 0.5)), click=True)
                elif t == "move_abs":
                    backend.move_abs(float(msg.get("nx", 0.5)), float(msg.get("ny", 0.5)), click=False)
                elif t == "scroll":
                    backend.scroll(int(msg.get("dy", 0)))
                elif t == "click":
                    backend.click(msg.get("btn", "left"))
                elif t == "key":
                    backend.key(msg.get("code", ""))
                elif t == "text":
                    backend.text(msg.get("s", ""))
                elif t == "launch":
                    backend.launch(msg.get("app", ""))
                elif t == "close_app":
                    backend.close_app(msg.get("app", ""))
                elif t == "ping":
                    conn.sendall(b'{"type":"pong"}\n')
    except (ConnectionResetError, ConnectionAbortedError, BrokenPipeError, OSError):
        pass
    finally:
        conn.close()
        state.remove_client(tag)


def tcp_server_loop(
    backend: InputBackend,
    state: RemoteServerState,
    stop_event: threading.Event,
) -> None:
    server = socket.socket(socket.AF_INET, socket.SOCK_STREAM)
    _bind_server_sock(server)
    server.settimeout(1.0)
    try:
        server.bind(("0.0.0.0", TCP_PORT))
        server.listen(8)
    except OSError as exc:
        state.report_bind_error(f"TCP {TCP_PORT}: {exc}")
        server.close()
        return

    try:
        while not stop_event.is_set():
            try:
                conn, addr = server.accept()
                threading.Thread(
                    target=handle_client,
                    args=(conn, addr, backend, state),
                    daemon=True,
                ).start()
            except socket.timeout:
                continue
            except OSError:
                break
    finally:
        server.close()


def handle_screen_viewer(
    conn: socket.socket,
    state: RemoteServerState,
    stop_event: threading.Event,
) -> None:
    conn.setsockopt(socket.IPPROTO_TCP, socket.TCP_NODELAY, 1)
    try:
        conn.setsockopt(socket.SOL_SOCKET, socket.SO_SNDBUF, 1024 * 1024)
    except OSError:
        pass
    sct_ctx = None
    try:
        import mss  # type: ignore
        sct_ctx = mss.mss()
    except Exception:
        sct_ctx = None
    try:
        while not stop_event.is_set():
            if not state.allow_pc_screen_share:
                time.sleep(0.2)
                continue
            t0 = time.monotonic()
            jpeg = capture_pc_jpeg(max_width=1920, quality=76, sct_ctx=sct_ctx)
            if jpeg:
                header = struct.pack(">I", len(jpeg))
                conn.sendall(header + jpeg)
            elapsed = time.monotonic() - t0
            sleep_for = max(0.002, (1.0 / 26.0) - elapsed)
            time.sleep(sleep_for)
    except (ConnectionResetError, ConnectionAbortedError, BrokenPipeError, OSError):
        pass
    finally:
        if sct_ctx is not None:
            try:
                sct_ctx.close()
            except Exception:
                pass
        conn.close()


def screen_server_loop(state: RemoteServerState, stop_event: threading.Event) -> None:
    server = socket.socket(socket.AF_INET, socket.SOCK_STREAM)
    _bind_server_sock(server)
    server.settimeout(1.0)
    try:
        server.bind(("0.0.0.0", SCREEN_PORT))
        server.listen(4)
    except OSError as exc:
        state.report_bind_error(f"Screen {SCREEN_PORT}: {exc}")
        server.close()
        return

    try:
        while not stop_event.is_set():
            try:
                conn, _ = server.accept()
                threading.Thread(
                    target=handle_screen_viewer,
                    args=(conn, state, stop_event),
                    daemon=True,
                ).start()
            except socket.timeout:
                continue
            except OSError:
                break
    finally:
        server.close()


def sanitize_filename(raw: str) -> str:
    base = os.path.basename(raw or "received_file.bin").strip()
    if not base or base in (".", ".."):
        base = "received_file.bin"
    return "".join(ch if ch not in '<>:"/\\|?*' else "_" for ch in base)


def unique_target_path(folder: str, filename: str) -> str:
    os.makedirs(folder, exist_ok=True)
    candidate = os.path.join(folder, filename)
    if not os.path.exists(candidate):
        return candidate
    stem, ext = os.path.splitext(filename)
    idx = 1
    while os.path.exists(candidate):
        candidate = os.path.join(folder, f"{stem} ({idx}){ext}")
        idx += 1
    return candidate


TRANSFER_CHUNK_SIZE = 4 * 1024 * 1024


class ThreadingHttpServer(socketserver.ThreadingMixIn, http.server.HTTPServer):
    daemon_threads = True
    request_queue_size = 32
    allow_reuse_address = True


def _extract_windows_shell_image(path: str, size: int = 48):
    """Uses IShellItemImageFactory::GetImage on Windows to extract native Explorer thumbnails (videos/APKs/docs)."""
    if platform.system() != "Windows" or not os.path.exists(path):
        return None
    try:
        from ctypes import wintypes
        from PIL import Image

        class _SIZE(ctypes.Structure):
            _fields_ = [("cx", ctypes.c_long), ("cy", ctypes.c_long)]

        class _GUID(ctypes.Structure):
            _fields_ = [
                ("Data1", wintypes.DWORD),
                ("Data2", wintypes.WORD),
                ("Data3", wintypes.WORD),
                ("Data4", ctypes.c_ubyte * 8),
            ]

        class _BITMAP(ctypes.Structure):
            _fields_ = [
                ("bmType", ctypes.c_long),
                ("bmWidth", ctypes.c_long),
                ("bmHeight", ctypes.c_long),
                ("bmWidthBytes", ctypes.c_long),
                ("bmPlanes", wintypes.WORD),
                ("bmBitsPixel", wintypes.WORD),
                ("bmBits", ctypes.c_void_p),
            ]

        class _BITMAPINFOHEADER(ctypes.Structure):
            _fields_ = [
                ("biSize", wintypes.DWORD),
                ("biWidth", ctypes.c_long),
                ("biHeight", ctypes.c_long),
                ("biPlanes", wintypes.WORD),
                ("biBitCount", wintypes.WORD),
                ("biCompression", wintypes.DWORD),
                ("biSizeImage", wintypes.DWORD),
                ("biXPelsPerMeter", ctypes.c_long),
                ("biYPelsPerMeter", ctypes.c_long),
                ("biClrUsed", wintypes.DWORD),
                ("biClrImportant", wintypes.DWORD),
            ]

        iid = _GUID(0xBCC18B79, 0xBA16, 0x442F, (ctypes.c_ubyte * 8)(0x80, 0xC4, 0x8A, 0x59, 0xC3, 0x0C, 0x46, 0x3B))
        ole32 = ctypes.windll.ole32
        shell32 = ctypes.windll.shell32
        gdi32 = ctypes.windll.gdi32
        user32 = ctypes.windll.user32

        ole32.CoInitializeEx.argtypes = [ctypes.c_void_p, wintypes.DWORD]
        ole32.CoInitializeEx.restype = ctypes.c_long
        shell32.SHCreateItemFromParsingName.argtypes = [
            wintypes.LPCWSTR,
            ctypes.c_void_p,
            ctypes.POINTER(_GUID),
            ctypes.POINTER(ctypes.c_void_p),
        ]
        shell32.SHCreateItemFromParsingName.restype = ctypes.c_long
        gdi32.GetObjectW.argtypes = [ctypes.c_void_p, ctypes.c_int, ctypes.c_void_p]
        gdi32.GetObjectW.restype = ctypes.c_int
        gdi32.GetDIBits.argtypes = [
            ctypes.c_void_p,
            ctypes.c_void_p,
            wintypes.UINT,
            wintypes.UINT,
            ctypes.c_void_p,
            ctypes.c_void_p,
            wintypes.UINT,
        ]
        gdi32.GetDIBits.restype = ctypes.c_int
        gdi32.DeleteObject.argtypes = [ctypes.c_void_p]
        gdi32.DeleteObject.restype = wintypes.BOOL
        user32.GetDC.argtypes = [ctypes.c_void_p]
        user32.GetDC.restype = ctypes.c_void_p
        user32.ReleaseDC.argtypes = [ctypes.c_void_p, ctypes.c_void_p]
        user32.ReleaseDC.restype = ctypes.c_int

        ole32.CoInitializeEx(None, 0x2)
        item_ptr = ctypes.c_void_p()
        hr = shell32.SHCreateItemFromParsingName(
            os.path.abspath(path), None, ctypes.byref(iid), ctypes.byref(item_ptr)
        )
        if hr != 0 or not item_ptr.value:
            return None

        try:
            vtable = ctypes.cast(item_ptr, ctypes.POINTER(ctypes.c_void_p))[0]
            fn_ptr = ctypes.cast(vtable, ctypes.POINTER(ctypes.c_void_p))[3]  # GetImage
            GET_IMAGE = ctypes.WINFUNCTYPE(ctypes.c_long, ctypes.c_void_p, _SIZE, ctypes.c_int, ctypes.POINTER(wintypes.HBITMAP))
            get_image = GET_IMAGE(fn_ptr)

            hbmp = wintypes.HBITMAP()
            hr_img = get_image(item_ptr, _SIZE(size, size), 0x00000000, ctypes.byref(hbmp))
            if hr_img != 0 or not hbmp.value:
                return None

            try:
                bm = _BITMAP()
                if not gdi32.GetObjectW(hbmp, ctypes.sizeof(_BITMAP), ctypes.byref(bm)):
                    return None
                w, h = bm.bmWidth, bm.bmHeight
                if w <= 0 or h <= 0:
                    return None

                bmi = _BITMAPINFOHEADER()
                bmi.biSize = ctypes.sizeof(_BITMAPINFOHEADER)
                bmi.biWidth = w
                bmi.biHeight = -h
                bmi.biPlanes = 1
                bmi.biBitCount = 32
                bmi.biCompression = 0  # BI_RGB

                buf = (ctypes.c_ubyte * (w * h * 4))()
                hdc = user32.GetDC(None)
                try:
                    lines = gdi32.GetDIBits(hdc, hbmp, 0, h, buf, ctypes.byref(bmi), 0)
                finally:
                    user32.ReleaseDC(None, hdc)
                if lines == 0:
                    return None
                return Image.frombuffer("RGBA", (w, h), bytes(buf), "raw", "BGRA", 0, 1).convert("RGB")
            finally:
                gdi32.DeleteObject(hbmp)
        finally:
            vtable = ctypes.cast(item_ptr, ctypes.POINTER(ctypes.c_void_p))[0]
            rel_ptr = ctypes.cast(vtable, ctypes.POINTER(ctypes.c_void_p))[2]  # IUnknown::Release
            RELEASE = ctypes.WINFUNCTYPE(ctypes.c_ulong, ctypes.c_void_p)
            RELEASE(rel_ptr)(item_ptr)
    except Exception:
        return None


def generate_file_preview_pil(path: str, size: int = 44):
    """Returns a PIL RGB/RGBA thumbnail for image/video/file with rounded stylized fallback."""
    try:
        from PIL import Image, ImageDraw, ImageOps
    except ImportError:
        return None

    ext = os.path.splitext(path)[1].lower()
    is_img = ext in (".jpg", ".jpeg", ".png", ".webp", ".gif", ".bmp")
    img = None
    if is_img and os.path.isfile(path):
        try:
            with Image.open(path) as im:
                im = ImageOps.exif_transpose(im)
                img = ImageOps.fit(im.convert("RGB"), (size, size), Image.Resampling.BILINEAR)
        except Exception:
            img = None

    if img is None and os.path.isfile(path):
        shell_im = _extract_windows_shell_image(path, max(64, size * 2))
        if shell_im is not None:
            try:
                img = ImageOps.fit(shell_im, (size, size), Image.Resampling.BILINEAR)
            except Exception:
                img = None

    if img is None:
        bg_hex, label = ("#17324F", "FILE")
        if ext in (".mp4", ".mkv", ".mov", ".webm", ".avi", ".m4v"):
            bg_hex, label = ("#0F3B5C", "VID")
        elif is_img:
            bg_hex, label = ("#4A1C3C", "IMG")
        elif ext == ".apk":
            bg_hex, label = ("#123D2B", "APK")
        elif ext == ".pdf":
            bg_hex, label = ("#4B1B22", "PDF")
        elif ext in (".zip", ".rar", ".7z", ".tar", ".gz"):
            bg_hex, label = ("#473311", "ZIP")
        elif ext in (".mp3", ".wav", ".m4a", ".aac", ".flac"):
            bg_hex, label = ("#12423D", "AUD")
        elif ext in (".exe", ".msi"):
            bg_hex, label = ("#322354", "APP")

        img = Image.new("RGB", (size, size), bg_hex)
        draw = ImageDraw.Draw(img)
        draw.rectangle([1, 1, size - 2, size - 2], outline="#3B4963", width=1)
        tx = max(4, (size - len(label) * 7) // 2)
        ty = max(6, (size - 10) // 2)
        draw.text((tx, ty), label, fill="#F8FAFC")

    return img


def file_http_server_loop(state: RemoteServerState, stop_event: threading.Event) -> None:
    class Handler(http.server.BaseHTTPRequestHandler):
        rbufsize = TRANSFER_CHUNK_SIZE
        wbufsize = 0
        protocol_version = "HTTP/1.1"

        def setup(self):
            # Initialize self.connection / rfile / wfile BEFORE touching socket options
            super().setup()
            try:
                self.connection.setsockopt(socket.IPPROTO_TCP, socket.TCP_NODELAY, 1)
                self.connection.setsockopt(socket.SOL_SOCKET, socket.SO_RCVBUF, 4 * 1024 * 1024)
                self.connection.setsockopt(socket.SOL_SOCKET, socket.SO_SNDBUF, 4 * 1024 * 1024)
            except OSError:
                pass

        def log_message(self, format, *args):
            return

        def _send_json(self, code: int, payload: dict) -> None:
            body = json.dumps(payload).encode("utf-8")
            self.send_response(code)
            self.send_header("Content-Type", "application/json")
            self.send_header("Content-Length", str(len(body)))
            self.send_header("Connection", "close")
            self.end_headers()
            self.wfile.write(body)
            self.wfile.flush()

        def do_GET(self):
            parsed = urllib.parse.urlparse(self.path)
            if parsed.path == "/files":
                folder = state.shared_dir
                os.makedirs(folder, exist_ok=True)
                items = []
                for entry in sorted(os.listdir(folder)):
                    if entry.endswith(".gptpart"):
                        continue
                    full = os.path.join(folder, entry)
                    if os.path.isfile(full):
                        st = os.stat(full)
                        items.append({
                            "name": entry,
                            "size": st.st_size,
                            "modifiedMs": int(st.st_mtime * 1000),
                        })
                self._send_json(200, {"folder": folder, "files": items})
            elif parsed.path == "/upload-status":
                params = urllib.parse.parse_qs(parsed.query)
                sid = params.get("session", [""])[0].strip()
                existing = 0
                if sid:
                    part_entry = state.upload_parts.get(sid)
                    if part_entry and os.path.isfile(part_entry[0]):
                        existing = os.path.getsize(part_entry[0])
                self._send_json(200, {"bytes": existing})
            elif parsed.path == "/transfer-control":
                params = urllib.parse.parse_qs(parsed.query)
                sid = params.get("session", [""])[0].strip()
                action, is_paused = state.pop_control_command(sid)
                self._send_json(200, {"action": action, "paused": is_paused})
            elif parsed.path == "/thumb":
                params = urllib.parse.parse_qs(parsed.query)
                safe_name = sanitize_filename(params.get("name", [""])[0])
                full = os.path.join(state.shared_dir, safe_name)
                pil_img = generate_file_preview_pil(full, 96)
                if pil_img is None:
                    self.send_error(404)
                    return
                buf = io.BytesIO()
                pil_img.save(buf, format="JPEG", quality=82)
                raw = buf.getvalue()
                self.send_response(200)
                self.send_header("Content-Type", "image/jpeg")
                self.send_header("Content-Length", str(len(raw)))
                self.send_header("Connection", "close")
                self.end_headers()
                self.wfile.write(raw)
                self.wfile.flush()
            elif parsed.path == "/download":
                params = urllib.parse.parse_qs(parsed.query)
                raw_name = params.get("name", [""])[0]
                safe_name = sanitize_filename(raw_name)
                full = os.path.join(state.shared_dir, safe_name)
                if not os.path.isfile(full):
                    self.send_error(404, "File not found")
                    return
                size = os.path.getsize(full)
                range_hdr = self.headers.get("Range", "")
                start_offset = 0
                end_offset = max(0, size - 1)
                is_partial = False
                if range_hdr.startswith("bytes="):
                    spec = range_hdr[6:].split(",")[0].strip()
                    p_start, _, p_end = spec.partition("-")
                    if p_start.isdigit():
                        start_offset = min(int(p_start), size)
                        if p_end.isdigit():
                            end_offset = min(int(p_end), max(0, size - 1))
                        is_partial = True

                to_send = max(0, end_offset - start_offset + 1) if size > 0 else 0
                state.transfer_cancel_event.clear()
                self.send_response(206 if is_partial else 200)
                self.send_header("Content-Type", "application/octet-stream")
                self.send_header("Accept-Ranges", "bytes")
                if is_partial and size > 0:
                    self.send_header("Content-Range", f"bytes {start_offset}-{end_offset}/{size}")
                self.send_header("Content-Disposition", f'attachment; filename="{safe_name}"')
                self.send_header("Content-Length", str(to_send))
                self.send_header("Connection", "close")
                self.end_headers()

                sent_this_conn = 0
                last_emit_ts = time.monotonic()
                start_ts = last_emit_ts
                state.update_transfer("Sending to Phone", safe_name, start_offset, size, True, 0.0)
                cancelled = False
                try:
                    with open(full, "rb") as fh:
                        if start_offset > 0:
                            fh.seek(start_offset)
                        remaining = to_send
                        while remaining > 0:
                            if state.transfer_cancel_event.is_set():
                                cancelled = True
                                break
                            chunk = fh.read(min(TRANSFER_CHUNK_SIZE, remaining))
                            if not chunk:
                                break
                            self.wfile.write(chunk)
                            sent_this_conn += len(chunk)
                            remaining -= len(chunk)
                            total_done = start_offset + sent_this_conn
                            now_ts = time.monotonic()
                            if now_ts - last_emit_ts >= 0.22 or remaining == 0:
                                last_emit_ts = now_ts
                                spd = sent_this_conn / max(0.001, now_ts - start_ts)
                                state.update_transfer("Sending to Phone", safe_name, total_done, size, True, spd)
                    self.wfile.flush()
                except (ConnectionResetError, ConnectionAbortedError, BrokenPipeError, OSError):
                    cancelled = state.transfer_cancel_event.is_set()
                finally:
                    total_done = start_offset + sent_this_conn
                    final_spd = sent_this_conn / max(0.001, time.monotonic() - start_ts)
                    if cancelled:
                        state.update_transfer("Cancelled", safe_name, total_done, size, False, 0.0)
                        state.record_history("cancelled", safe_name, total_done, full, 0.0)
                    elif total_done >= size:
                        state.update_transfer("Sent to Phone", safe_name, total_done, size, False, final_spd)
                        state.record_history("sent", safe_name, total_done, full, final_spd)
                    else:
                        state.update_transfer("Paused / Incomplete", safe_name, total_done, size, False, 0.0)
            else:
                self.send_error(404)

        def do_POST(self):
            parsed = urllib.parse.urlparse(self.path)
            params = urllib.parse.parse_qs(parsed.query)
            length = int(self.headers.get("Content-Length", "0"))
            if parsed.path == "/transfer-cancel":
                sid = params.get("session", [""])[0].strip()
                if not sid and 0 < length < 65536:
                    body_bytes = self.rfile.read(length)
                    try:
                        sid = str(json.loads(body_bytes.decode("utf-8")).get("session", "")).strip()
                    except Exception:
                        pass
                state.request_cancel_transfer(sid)
                self._send_json(200, {"ok": True, "cancelled": True})
                return

            if parsed.path == "/transfer-pause":
                sid = params.get("session", [""])[0].strip()
                if 0 < length < 65536:
                    self.rfile.read(length)
                state.set_remote_paused(sid, True)
                self._send_json(200, {"ok": True, "paused": True})
                return

            if parsed.path == "/transfer-resume":
                sid = params.get("session", [""])[0].strip()
                if 0 < length < 65536:
                    self.rfile.read(length)
                state.set_remote_paused(sid, False)
                self._send_json(200, {"ok": True, "paused": False})
                return

            if parsed.path == "/upload":
                sid = params.get("session", [""])[0].strip()
                offset = max(0, int(params.get("offset", ["0"])[0] or "0"))
                total_param = max(0, int(params.get("total", [str(length)])[0] or str(length)))
                total_expected = max(total_param, offset + length)

                raw_name = urllib.parse.unquote(self.headers.get("X-Filename", "shared_file.bin"))
                safe_name = sanitize_filename(raw_name)
                os.makedirs(state.shared_dir, exist_ok=True)
                if sid:
                    state.cancelled_sessions.discard(sid)
                    state.paused_sessions.discard(sid)
                    state.session_control_commands.pop(sid, None)
                    part_entry = state.upload_parts.get(sid)
                    part_path = part_entry[0] if part_entry else os.path.join(state.shared_dir, f".upload_{sanitize_filename(sid)}.gptpart")
                    state.upload_parts[sid] = (part_path, safe_name)
                    state.active_transfer_session = sid
                else:
                    state.transfer_cancel_event.clear()
                    part_path = unique_target_path(state.shared_dir, safe_name)

                remaining = length
                received = 0
                start_ts = time.monotonic()
                last_emit_ts = start_ts
                state.update_transfer("Receiving from Phone", safe_name, offset, total_expected, True, 0.0, paused=False)
                cancelled = False
                completed = False
                saved_path = part_path
                try:
                    mode = "r+b" if (offset > 0 and os.path.exists(part_path)) else "wb"
                    with open(part_path, mode) as out:
                        if offset > 0 and mode == "r+b":
                            out.seek(offset)
                        while remaining > 0:
                            is_cancelled = (sid in state.cancelled_sessions) if sid else state.transfer_cancel_event.is_set()
                            if is_cancelled:
                                cancelled = True
                                break
                            chunk = self.rfile.read(min(TRANSFER_CHUNK_SIZE, remaining))
                            if not chunk:
                                break
                            out.write(chunk)
                            remaining -= len(chunk)
                            received += len(chunk)
                            overall_done = offset + received
                            now_ts = time.monotonic()
                            if (now_ts - last_emit_ts >= 0.22 or remaining == 0) and not (sid and sid in state.paused_sessions):
                                last_emit_ts = now_ts
                                spd = received / max(0.001, now_ts - start_ts)
                                state.update_transfer("Receiving from Phone", safe_name, overall_done, total_expected, True, spd, paused=False)
                    overall_done = offset + received
                    if cancelled or (sid and sid in state.cancelled_sessions):
                        if sid:
                            state.cancelled_sessions.discard(sid)
                        try:
                            if sid:
                                state.upload_parts.pop(sid, None)
                            if os.path.exists(part_path):
                                os.remove(part_path)
                        except OSError:
                            pass
                        state.update_transfer("Cancelled", safe_name, overall_done, total_expected, False, 0.0)
                        state.record_history("cancelled", safe_name, overall_done, "", 0.0)
                        self._send_json(200, {"ok": False, "cancelled": True})
                        return

                    final_spd = received / max(0.001, time.monotonic() - start_ts)
                    if sid and (total_expected <= 0 or overall_done >= total_expected):
                        final_dest = unique_target_path(state.shared_dir, safe_name)
                        os.replace(part_path, final_dest)
                        state.upload_parts.pop(sid, None)
                        saved_path = final_dest
                        completed = True
                    elif not sid and remaining == 0:
                        completed = True

                    saved_name = os.path.basename(saved_path if completed else safe_name)
                    if completed:
                        state.update_transfer("Received from Phone", saved_name, overall_done, total_expected, False, final_spd)
                        state.record_history("received", saved_name, overall_done, saved_path, final_spd)
                        state.notify_files_changed()
                        self._send_json(200, {"ok": True, "savedAs": saved_name, "received": overall_done})
                    else:
                        state.update_transfer("Paused", safe_name, overall_done, total_expected, False, 0.0)
                        self._send_json(200, {"ok": True, "paused": True, "received": overall_done})
                except (ConnectionResetError, ConnectionAbortedError, BrokenPipeError, OSError):
                    overall_done = offset + received
                    was_cancelled = (sid in state.cancelled_sessions) if sid else state.transfer_cancel_event.is_set()
                    if was_cancelled and os.path.exists(part_path):
                        if sid:
                            state.cancelled_sessions.discard(sid)
                        try:
                            os.remove(part_path)
                        except OSError:
                            pass
                        state.update_transfer("Cancelled", safe_name, overall_done, total_expected, False, 0.0)
                    elif sid:
                        state.update_transfer("Paused", safe_name, overall_done, total_expected, False, 0.0)
                    else:
                        state.update_transfer("Failed", safe_name, overall_done, total_expected, False, 0.0)
            elif parsed.path == "/phone-frame":
                if length <= 0 or length > 5 * 1024 * 1024:
                    self.send_error(400)
                    return
                data = self.rfile.read(length)
                state.update_phone_frame(data)
                self.send_response(200)
                self.send_header("Content-Length", "2")
                self.send_header("Connection", "close")
                self.end_headers()
                self.wfile.write(b"OK")
                self.wfile.flush()
            else:
                self.send_error(404)

    try:
        httpd = ThreadingHttpServer(("0.0.0.0", FILE_HTTP_PORT), Handler)
    except OSError as exc:
        state.report_bind_error(f"HTTP {FILE_HTTP_PORT}: {exc}")
        return
    httpd.timeout = 0.5
    try:
        while not stop_event.is_set():
            httpd.handle_request()
    finally:
        httpd.server_close()


# ---- Windows Startup, Install & Firewall Helpers ----

def _startup_shortcut_path() -> str:
    appdata = os.environ.get("APPDATA", os.path.expanduser("~"))
    return os.path.join(
        appdata, "Microsoft", "Windows", "Start Menu", "Programs", "Startup", "GptRemotePC.lnk"
    )


def _installed_exe_path() -> str:
    local_appdata = os.environ.get("LOCALAPPDATA", os.path.expanduser("~"))
    return os.path.join(local_appdata, "Programs", "GPT Remote PC", "GptRemotePC.exe")


def is_autostart_enabled() -> bool:
    return os.path.exists(_startup_shortcut_path())


def toggle_autostart() -> tuple[bool, str]:
    shortcut = _startup_shortcut_path()
    if os.path.exists(shortcut):
        os.remove(shortcut)
        return False, "Auto-start at Windows login removed."

    is_frozen = getattr(sys, "frozen", False)
    if is_frozen:
        target_exe = os.path.abspath(sys.executable)
        if "temp" in target_exe.lower():
            dest_exe = _installed_exe_path()
            os.makedirs(os.path.dirname(dest_exe), exist_ok=True)
            if os.path.abspath(dest_exe) != target_exe:
                shutil.copy2(target_exe, dest_exe)
            target_exe = dest_exe
        target_path = target_exe
        args = "--tray"
        workdir = os.path.dirname(target_exe)
    else:
        script_dir = os.path.dirname(os.path.abspath(__file__))
        vbs = os.path.join(script_dir, "start_hidden.vbs")
        target_path = "wscript.exe"
        args = f'"{vbs}"'
        workdir = script_dir

    ps_cmd = (
        "$ws = New-Object -ComObject WScript.Shell; "
        f"$s = $ws.CreateShortcut('{shortcut}'); "
        f"$s.TargetPath = '{target_path}'; "
        f"$s.Arguments = '{args}'; "
        f"$s.WorkingDirectory = '{workdir}'; "
        "$s.Save()"
    )
    subprocess.run(
        ["powershell", "-NoProfile", "-WindowStyle", "Hidden", "-Command", ps_cmd],
        creationflags=0x08000000,
        check=True,
    )
    return True, f"Auto-start enabled for:\n{target_path}"


def allow_windows_firewall() -> None:
    cmd = (
        'netsh advfirewall firewall delete rule name="gptremotepc.exe" >nul 2>&1 & '
        'netsh advfirewall firewall delete rule name="GPT Remote PC TCP 58765" >nul 2>&1 & '
        'netsh advfirewall firewall delete rule name="GPT Remote PC UDP 58766" >nul 2>&1 & '
        'netsh advfirewall firewall delete rule name="GPT Remote PC Screen 58767" >nul 2>&1 & '
        'netsh advfirewall firewall delete rule name="GPT Remote PC Files 58768" >nul 2>&1 & '
        'netsh advfirewall firewall add rule name="GPT Remote PC TCP 58765" dir=in action=allow protocol=TCP localport=58765 profile=any & '
        'netsh advfirewall firewall add rule name="GPT Remote PC UDP 58766" dir=in action=allow protocol=UDP localport=58766 profile=any & '
        'netsh advfirewall firewall add rule name="GPT Remote PC Screen 58767" dir=in action=allow protocol=TCP localport=58767 profile=any & '
        'netsh advfirewall firewall add rule name="GPT Remote PC Files 58768" dir=in action=allow protocol=TCP localport=58768 profile=any'
    )
    ctypes.windll.shell32.ShellExecuteW(None, "runas", "cmd.exe", f"/c {cmd}", None, 0)


def stop_stale_windows_instances() -> None:
    """Terminate older GptRemotePC.exe instances so one clean instance owns all ports."""
    if platform.system() != "Windows":
        return
    my_pid = os.getpid()
    parent_pid = os.getppid()
    try:
        subprocess.run(
            [
                "taskkill",
                "/F",
                "/FI",
                f"PID ne {my_pid}",
                "/FI",
                f"PID ne {parent_pid}",
                "/IM",
                "GptRemotePC.exe",
            ],
            creationflags=0x08000000,
            stdout=subprocess.DEVNULL,
            stderr=subprocess.DEVNULL,
            timeout=4,
        )
        time.sleep(0.35)
    except Exception:
        pass


# ---- Windows Desktop GUI + System Tray ----

def run_windows_desktop_app(
    state: RemoteServerState,
    stop_event: threading.Event,
    start_minimized: bool = False,
) -> None:
    import tkinter as tk
    from tkinter import filedialog, messagebox, ttk

    root = tk.Tk()
    root.title("GPT Remote PC")
    root.geometry("940x560")
    root.minsize(880, 520)
    root.configure(bg="#0B0E14")

    def resolve_ico_path() -> str | None:
        base_dir = getattr(sys, "_MEIPASS", os.path.dirname(os.path.abspath(__file__)))
        for cand in [
            os.path.join(base_dir, "gpt_remote.ico"),
            os.path.join(os.path.dirname(os.path.abspath(__file__)), "gpt_remote.ico"),
        ]:
            if os.path.isfile(cand):
                return cand
        return None

    ico_file = resolve_ico_path()
    if ico_file:
        try:
            root.iconbitmap(ico_file)
        except Exception:
            pass

    BG = "#0B0E14"
    CARD = "#151A24"
    ELEV = "#1F2735"
    BORDER = "#2B3548"
    ORANGE = "#FF6900"
    BLUE = "#38BDF8"
    GREEN = "#34D399"
    TXT = "#F8FAFC"
    SUB = "#94A3B8"

    def quit_completely():
        stop_event.set()
        root.quit()
        root.destroy()

    def minimize_to_tray():
        root.withdraw()

    root.protocol("WM_DELETE_WINDOW", minimize_to_tray)

    # Top Landscape Header Bar
    hdr = tk.Frame(root, bg=BG)
    hdr.pack(fill="x", padx=22, pady=(16, 10))

    title_col = tk.Frame(hdr, bg=BG)
    title_col.pack(side="left")
    tk.Label(
        title_col,
        text="GPT Remote PC",
        bg=BG,
        fg=TXT,
        font=("Segoe UI", 20, "bold"),
    ).pack(anchor="w")
    tk.Label(
        title_col,
        text="Mouse, Touchpad, Screen Mirror, QR Connect & Two-Way File Share",
        bg=BG,
        fg=SUB,
        font=("Segoe UI", 9),
    ).pack(anchor="w")

    qr_visible = tk.BooleanVar(value=False)

    btn_hdr = tk.Frame(hdr, bg=BG)
    btn_hdr.pack(side="right", pady=4)

    qr_toggle_btn = tk.Button(
        btn_hdr,
        text="Show QR Code",
        bg=ORANGE,
        fg="#FFFFFF",
        activebackground="#E05D00",
        activeforeground="#FFFFFF",
        relief="flat",
        font=("Segoe UI", 9, "bold"),
        padx=14,
        pady=7,
        cursor="hand2",
    )
    qr_toggle_btn.pack(side="left")

    # Main 2-Column Landscape Grid
    main_row = tk.Frame(root, bg=BG)
    main_row.pack(fill="both", expand=True, padx=22, pady=(4, 18))

    left_col = tk.Frame(main_row, bg=BG, width=410)
    left_col.pack(side="left", fill="y", padx=(0, 14))
    left_col.pack_propagate(False)

    right_col = tk.Frame(main_row, bg=BG)
    right_col.pack(side="left", fill="both", expand=True)

    # ---- Left Top: Connection Hub Card (with toggleable QR Code) ----
    conn_card = tk.Frame(left_col, bg=CARD, highlightbackground=BORDER, highlightthickness=1)
    conn_card.pack(fill="x", pady=(0, 12))

    conn_top = tk.Frame(conn_card, bg=CARD)
    conn_top.pack(fill="x", padx=16, pady=(14, 6))
    tk.Label(conn_top, text="Connection Hub", bg=CARD, fg=TXT, font=("Segoe UI", 12, "bold")).pack(
        side="left"
    )
    status_badge_lbl = tk.Label(
        conn_top,
        text="Waiting for phone",
        bg=ELEV,
        fg=SUB,
        font=("Segoe UI", 8, "bold"),
        padx=10,
        pady=3,
    )
    status_badge_lbl.pack(side="right")

    info_panel = tk.Frame(conn_card, bg=CARD)
    info_panel.pack(fill="x", padx=16, pady=(0, 14))

    ip_var = tk.StringVar()
    ports_var = tk.StringVar()
    selected_ip_idx = {"i": 0}

    def current_primary_ip() -> str:
        ips = get_local_ips()
        if not ips:
            return ""
        idx = selected_ip_idx["i"] % len(ips)
        return ips[idx]

    def copy_ip():
        ip = current_primary_ip()
        if ip:
            root.clipboard_clear()
            root.clipboard_append(ip)
            ip_var.set(f"Copied Wi-Fi IP: {ip}")
            root.after(1600, refresh_status)

    def cycle_ip():
        selected_ip_idx["i"] += 1
        refresh_status()
        if qr_visible.get():
            draw_qr_code()

    tk.Label(info_panel, textvariable=ip_var, bg=CARD, fg=BLUE, font=("Segoe UI", 11, "bold")).pack(
        anchor="w", pady=(2, 2)
    )
    tk.Label(info_panel, textvariable=ports_var, bg=CARD, fg=SUB, font=("Segoe UI", 9)).pack(
        anchor="w", pady=(0, 10)
    )

    ip_btn_row = tk.Frame(info_panel, bg=CARD)
    ip_btn_row.pack(fill="x")
    tk.Button(
        ip_btn_row,
        text="Copy IP",
        command=copy_ip,
        bg=ELEV,
        fg=TXT,
        relief="flat",
        font=("Segoe UI", 9, "bold"),
        padx=10,
        pady=5,
        cursor="hand2",
    ).pack(side="left", padx=(0, 8))
    tk.Button(
        ip_btn_row,
        text="Switch Network IP",
        command=cycle_ip,
        bg=ELEV,
        fg=SUB,
        relief="flat",
        font=("Segoe UI", 9),
        padx=10,
        pady=5,
        cursor="hand2",
    ).pack(side="left")

    # Inline QR Panel (hidden until Show QR Code clicked)
    qr_panel = tk.Frame(conn_card, bg=CARD)
    qr_canvas = tk.Canvas(qr_panel, width=196, height=196, bg="#FFFFFF", highlightthickness=0)
    qr_canvas.pack(pady=(4, 6))
    qr_caption = tk.Label(qr_panel, text="", bg=CARD, fg=SUB, font=("Segoe UI", 8))
    qr_caption.pack(pady=(0, 12))

    def draw_qr_code():
        qr_canvas.delete("all")
        ip = current_primary_ip()
        if not ip:
            qr_caption.configure(text="Connect PC to Wi-Fi first to generate QR code")
            return
        host_name = urllib.parse.quote(socket.gethostname())
        payload = f"gptremote://pc?host={ip}&port={TCP_PORT}&name={host_name}"
        try:
            import qrcode
            qr = qrcode.QRCode(
                version=None,
                error_correction=qrcode.constants.ERROR_CORRECT_M,
                box_size=1,
                border=2,
            )
            qr.add_data(payload)
            qr.make(fit=True)
            matrix = qr.get_matrix()
            n = len(matrix)
            size = 196
            cell = size / n
            qr_canvas.create_rectangle(0, 0, size, size, fill="#FFFFFF", outline="")
            for r, row_vals in enumerate(matrix):
                for c, val in enumerate(row_vals):
                    if val:
                        x0 = c * cell
                        y0 = r * cell
                        qr_canvas.create_rectangle(
                            x0, y0, x0 + cell + 0.5, y0 + cell + 0.5, fill="#0B0E14", outline=""
                        )
            qr_caption.configure(text=f"Scan in phone app -> Connect PC -> Scan QR  ({ip})")
        except Exception as exc:
            qr_canvas.create_text(
                98,
                98,
                text=f"QR requires 'qrcode'\n{exc}\nUse IP: {ip}",
                fill="#0B0E14",
                font=("Segoe UI", 9),
                justify="center",
            )
            qr_caption.configure(text=f"Enter IP manually on phone: {ip}")

    def toggle_qr():
        show = not qr_visible.get()
        qr_visible.set(show)
        if show:
            info_panel.pack_forget()
            qr_panel.pack(fill="x", padx=16, pady=(0, 6))
            draw_qr_code()
            qr_toggle_btn.configure(text="Hide QR Code", bg=ELEV, fg=TXT)
        else:
            qr_panel.pack_forget()
            info_panel.pack(fill="x", padx=16, pady=(0, 14))
            qr_toggle_btn.configure(text="Show QR Code", bg=ORANGE, fg="#FFFFFF")

    qr_toggle_btn.configure(command=toggle_qr)

    def refresh_status():
        ips = get_local_ips()
        primary = current_primary_ip()
        host = socket.gethostname()
        ip_var.set(f"{host}   •   {primary if primary else 'No Wi-Fi'}")
        if len(ips) > 1:
            ports_var.set(f"All IPs: {', '.join(ips)}   •   Ports {TCP_PORT}/{SCREEN_PORT}/{FILE_HTTP_PORT}")
        else:
            ports_var.set(f"Ports: Control {TCP_PORT} • Screen {SCREEN_PORT} • Files {FILE_HTTP_PORT}")

        if state.bind_errors:
            status_badge_lbl.configure(text="Port Conflict!", bg="#3B1A1E", fg="#F87171")
            ports_var.set("Port error: " + "; ".join(state.bind_errors))
        else:
            c = state.count()
            if c > 0:
                status_badge_lbl.configure(text=f"Connected ({c})", bg="#123829", fg=GREEN)
            else:
                status_badge_lbl.configure(text="Ready on Wi-Fi", bg=ELEV, fg=BLUE)

    # ---- Left Bottom: Screen Share & Startup Card ----
    scr_card = tk.Frame(left_col, bg=CARD, highlightbackground=BORDER, highlightthickness=1)
    scr_card.pack(fill="both", expand=True)
    tk.Label(scr_card, text="Screen & Startup", bg=CARD, fg=TXT, font=("Segoe UI", 12, "bold")).pack(
        anchor="w", padx=16, pady=(14, 6)
    )

    allow_screen_var = tk.BooleanVar(value=state.allow_pc_screen_share)

    def on_toggle_screen():
        state.allow_pc_screen_share = allow_screen_var.get()

    tk.Checkbutton(
        scr_card,
        text="Share PC Screen with Phone",
        variable=allow_screen_var,
        command=on_toggle_screen,
        bg=CARD,
        fg=TXT,
        selectcolor=ELEV,
        activebackground=CARD,
        activeforeground=TXT,
        font=("Segoe UI", 9),
    ).pack(anchor="w", padx=12, pady=(0, 6))

    autostart_var = tk.BooleanVar(value=is_autostart_enabled())

    def on_toggle_autostart():
        try:
            enabled, msg = toggle_autostart()
            autostart_var.set(enabled)
            messagebox.showinfo("GPT Remote Startup", msg)
        except Exception as exc:
            autostart_var.set(is_autostart_enabled())
            messagebox.showerror("Error", f"Could not update startup: {exc}")

    tk.Checkbutton(
        scr_card,
        text="Launch minimized to Tray on Windows login",
        variable=autostart_var,
        command=on_toggle_autostart,
        bg=CARD,
        fg=TXT,
        selectcolor=ELEV,
        activebackground=CARD,
        activeforeground=TXT,
        font=("Segoe UI", 9),
    ).pack(anchor="w", padx=12, pady=(0, 12))

    phone_win_ref: dict[str, tk.Toplevel | None] = {"win": None}
    phone_label_ref: dict[str, tk.Label | None] = {"lbl": None}
    phone_photo_ref: dict[str, object | None] = {"img": None}

    def open_phone_mirror_window():
        existing = phone_win_ref["win"]
        if existing and existing.winfo_exists():
            existing.lift()
            return
        win = tk.Toplevel(root)
        win.title("Phone Screen Mirror")
        win.geometry("400x720")
        win.configure(bg="#000000")
        lbl = tk.Label(
            win,
            text="Waiting for phone screen cast...\n\nOn your phone, open:\nPC Remote -> Screen -> Cast Screen",
            bg="#000000",
            fg=SUB,
            font=("Segoe UI", 10),
        )
        lbl.pack(fill="both", expand=True)
        phone_win_ref["win"] = win
        phone_label_ref["lbl"] = lbl
        if state.latest_phone_frame:
            render_phone_frame(state.latest_phone_frame)

    def render_phone_frame(jpeg_bytes: bytes):
        win = phone_win_ref.get("win")
        lbl = phone_label_ref.get("lbl")
        if not win or not win.winfo_exists() or not lbl:
            return
        try:
            from PIL import Image, ImageTk
            img = Image.open(io.BytesIO(jpeg_bytes))
            w = max(240, win.winfo_width() - 12)
            h = max(360, win.winfo_height() - 12)
            img.thumbnail((w, h), Image.Resampling.BILINEAR)
            photo = ImageTk.PhotoImage(img)
            phone_photo_ref["img"] = photo
            lbl.configure(image=photo, text="")
        except Exception:
            pass

    tk.Button(
        scr_card,
        text="Open Phone Screen Viewer",
        command=open_phone_mirror_window,
        bg=ELEV,
        fg=TXT,
        activebackground=BORDER,
        activeforeground=TXT,
        relief="flat",
        font=("Segoe UI", 9, "bold"),
        padx=14,
        pady=8,
        cursor="hand2",
    ).pack(anchor="w", padx=16, pady=(0, 14))

    # ---- Right Top: Live File Transfer Progress Card ----
    prog_card = tk.Frame(right_col, bg=CARD, highlightbackground=BORDER, highlightthickness=1)
    prog_card.pack(fill="x", pady=(0, 12))

    prog_hdr = tk.Frame(prog_card, bg=CARD)
    prog_hdr.pack(fill="x", padx=16, pady=(12, 6))
    transfer_title_var = tk.StringVar(value="File Transfer Idle")
    transfer_pct_var = tk.StringVar(value="0%")
    tk.Label(prog_hdr, textvariable=transfer_title_var, bg=CARD, fg=TXT, font=("Segoe UI", 10, "bold")).pack(
        side="left"
    )

    transfer_cancel_btn = tk.Button(
        prog_hdr,
        text="Cancel",
        command=lambda: state.request_cancel_transfer(),
        bg="#3B1A1E",
        fg="#F87171",
        activebackground="#5A2229",
        activeforeground="#FFFFFF",
        relief="flat",
        font=("Segoe UI", 8, "bold"),
        padx=8,
        pady=2,
        cursor="hand2",
    )

    transfer_pause_btn = tk.Button(
        prog_hdr,
        text="Pause",
        command=lambda: state.request_pause_or_resume_transfer(),
        bg=ELEV,
        fg=BLUE,
        activebackground=BORDER,
        activeforeground=TXT,
        relief="flat",
        font=("Segoe UI", 8, "bold"),
        padx=8,
        pady=2,
        cursor="hand2",
    )

    transfer_pct_lbl = tk.Label(
        prog_hdr, textvariable=transfer_pct_var, bg=CARD, fg=ORANGE, font=("Segoe UI", 13, "bold")
    )
    transfer_pct_lbl.pack(side="right")

    prog_canvas = tk.Canvas(prog_card, height=14, bg=ELEV, highlightthickness=0)
    prog_canvas.pack(fill="x", padx=16, pady=(0, 6))
    transfer_detail_var = tk.StringVar(value="Select or send any file between Phone and PC")
    tk.Label(prog_card, textvariable=transfer_detail_var, bg=CARD, fg=SUB, font=("Segoe UI", 8)).pack(
        anchor="w", padx=16, pady=(0, 12)
    )

    def draw_progress_bar(fraction: float, active: bool, paused: bool = False):
        prog_canvas.delete("all")
        w = prog_canvas.winfo_width()
        if w < 10:
            w = 430
        h = 14
        fill_w = max(0, min(w, int(w * fraction)))
        prog_canvas.create_rectangle(0, 0, w, h, fill=ELEV, outline="")
        if fill_w > 0:
            color = "#FBBF24" if paused else (ORANGE if active else GREEN)
            prog_canvas.create_rectangle(0, 0, fill_w, h, fill=color, outline="")

    def refresh_transfer():
        info = state.transfer_info
        if not info:
            transfer_pause_btn.pack_forget()
            transfer_cancel_btn.pack_forget()
            transfer_title_var.set("File Transfer Ready")
            transfer_pct_var.set("")
            transfer_detail_var.set("Progress appears here when sending or receiving files")
            draw_progress_bar(0.0, False)
            return
        is_paused = bool(info.get("paused"))
        if info.get("active"):
            transfer_cancel_btn.pack(side="right", padx=(0, 6))
            transfer_pause_btn.configure(
                text="Resume" if is_paused else "Pause",
                fg=GREEN if is_paused else BLUE,
            )
            transfer_pause_btn.pack(side="right", padx=(0, 6))
        else:
            transfer_pause_btn.pack_forget()
            transfer_cancel_btn.pack_forget()
        total = max(1, info["total"])
        done = info["done"]
        frac = min(1.0, done / total) if info["total"] > 0 else (1.0 if not info["active"] else 0.5)
        pct = int(round(frac * 100))
        done_mb = done / (1024.0 * 1024.0)
        tot_mb = total / (1024.0 * 1024.0)
        speed_txt = "Paused" if is_paused else format_speed(info.get("speed_bps", 0.0))
        transfer_title_var.set(f"{info['direction']}: {info['filename']}")
        transfer_pct_var.set(f"{pct}%")
        d_lower = str(info.get("direction", "")).lower()
        pct_color = "#FBBF24" if (is_paused or "pause" in d_lower or "cancel" in d_lower) else (ORANGE if info["active"] else GREEN)
        transfer_pct_lbl.configure(fg=pct_color)
        transfer_detail_var.set(f"{done_mb:.2f} MB / {tot_mb:.2f} MB   •   {speed_txt}")
        draw_progress_bar(frac, info["active"], paused=is_paused)

    prog_canvas.bind("<Configure>", lambda _e: refresh_transfer())

    # ---- Right Bottom: Two-Way File Share & History Hub ----
    file_card = tk.Frame(right_col, bg=CARD, highlightbackground=BORDER, highlightthickness=1)
    file_card.pack(fill="both", expand=True)

    file_hdr = tk.Frame(file_card, bg=CARD)
    file_hdr.pack(fill="x", padx=16, pady=(14, 6))
    tk.Label(file_hdr, text="Shared Files & History", bg=CARD, fg=TXT, font=("Segoe UI", 12, "bold")).pack(
        side="left"
    )
    btn_row = tk.Frame(file_hdr, bg=CARD)
    btn_row.pack(side="right")

    history_mode = tk.StringVar(value="all")
    visible_paths: list[str] = []

    tab_row = tk.Frame(file_card, bg=CARD)
    tab_row.pack(fill="x", padx=16, pady=(0, 8))

    tab_all_btn = tk.Button(tab_row, text="All Files", relief="flat", font=("Segoe UI", 8, "bold"), padx=10, pady=4, cursor="hand2")
    tab_sent_btn = tk.Button(tab_row, text="Sent", relief="flat", font=("Segoe UI", 8, "bold"), padx=10, pady=4, cursor="hand2")
    tab_recv_btn = tk.Button(tab_row, text="Received", relief="flat", font=("Segoe UI", 8, "bold"), padx=10, pady=4, cursor="hand2")
    tab_all_btn.pack(side="left", padx=(0, 6))
    tab_sent_btn.pack(side="left", padx=(0, 6))
    tab_recv_btn.pack(side="left")

    view_all_hist_btn = tk.Button(
        tab_row,
        text="View All Queue & History",
        bg=ELEV,
        fg=BLUE,
        activebackground=BORDER,
        activeforeground=TXT,
        relief="flat",
        font=("Segoe UI", 8, "bold"),
        padx=10,
        pady=4,
        cursor="hand2",
    )
    view_all_hist_btn.pack(side="right")

    files_list_wrap = tk.Frame(file_card, bg=ELEV)
    files_canvas = tk.Canvas(files_list_wrap, bg=ELEV, highlightthickness=0, borderwidth=0)
    files_scroll = tk.Scrollbar(files_list_wrap, orient="vertical", command=files_canvas.yview)
    files_inner = tk.Frame(files_canvas, bg=ELEV)
    files_canvas_win = files_canvas.create_window((0, 0), window=files_inner, anchor="nw")
    files_canvas.configure(yscrollcommand=files_scroll.set)
    files_canvas.pack(side="left", fill="both", expand=True)
    files_scroll.pack(side="right", fill="y")

    def _on_inner_cfg(_e=None):
        files_canvas.configure(scrollregion=files_canvas.bbox("all"))

    def _on_canvas_cfg(event):
        files_canvas.itemconfigure(files_canvas_win, width=event.width)

    files_inner.bind("<Configure>", _on_inner_cfg)
    files_canvas.bind("<Configure>", _on_canvas_cfg)

    def _on_wheel(event):
        try:
            files_canvas.yview_scroll(int(-1 * (event.delta / 120)), "units")
        except Exception:
            pass

    files_canvas.bind("<MouseWheel>", _on_wheel)

    thumb_photo_cache: dict[str, object] = {}

    def format_size_short(sz: int) -> str:
        if sz >= 1024 * 1024:
            return f"{sz / (1024.0 * 1024.0):.1f} MB"
        return f"{max(1, sz // 1024)} KB"

    def file_badge_and_color(filename: str) -> tuple[str, str]:
        ext = os.path.splitext(filename)[1].lower()
        if ext in (".mp4", ".mkv", ".mov", ".webm", ".avi", ".m4v"):
            return "VID", "#38BDF8"
        if ext in (".jpg", ".jpeg", ".png", ".webp", ".gif", ".bmp"):
            return "IMG", "#F472B6"
        if ext == ".apk":
            return "APK", "#34D399"
        if ext == ".pdf":
            return "PDF", "#F87171"
        if ext in (".zip", ".rar", ".7z", ".tar", ".gz"):
            return "ZIP", "#FBBF24"
        if ext in (".mp3", ".wav", ".m4a", ".aac", ".flac"):
            return "AUD", "#2DD4BF"
        if ext in (".exe", ".msi"):
            return "APP", "#A78BFA"
        return "FILE", TXT

    def open_path_directly(path: str):
        if path and os.path.exists(path):
            try:
                os.startfile(path)
            except Exception as exc:
                messagebox.showerror("Open File", f"Could not open file: {exc}")
        else:
            messagebox.showwarning("File Missing", f"File no longer exists:\n{path}")

    def attach_thumb_async(lbl_widget: tk.Label, full_path: str):
        cached = thumb_photo_cache.get(full_path)
        if cached is not None:
            lbl_widget.configure(image=cached, text="", width=40, height=40)
            return

        def worker():
            pil_im = generate_file_preview_pil(full_path, 40)
            if pil_im is None:
                return

            def apply_ui():
                if not lbl_widget.winfo_exists():
                    return
                try:
                    from PIL import ImageTk
                    photo = ImageTk.PhotoImage(pil_im)
                    if len(thumb_photo_cache) > 120:
                        thumb_photo_cache.clear()
                    thumb_photo_cache[full_path] = photo
                    lbl_widget.configure(image=photo, text="", width=40, height=40)
                except Exception:
                    pass

            try:
                root.after(0, apply_ui)
            except Exception:
                pass

        threading.Thread(target=worker, daemon=True).start()

    def build_file_row(name: str, sub_txt: str, full_path: str):
        badge, color = file_badge_and_color(name)
        row_card = tk.Frame(files_inner, bg=CARD, highlightbackground=BORDER, highlightthickness=1, cursor="hand2")
        row_card.pack(fill="x", padx=8, pady=4)

        thumb_lbl = tk.Label(
            row_card,
            text=badge,
            bg=ELEV,
            fg=color,
            font=("Segoe UI", 8, "bold"),
            width=5,
            height=2,
        )
        thumb_lbl.pack(side="left", padx=(8, 10), pady=6)
        if full_path and os.path.isfile(full_path):
            attach_thumb_async(thumb_lbl, full_path)

        text_col = tk.Frame(row_card, bg=CARD)
        text_col.pack(side="left", fill="both", expand=True, pady=6)
        name_lbl = tk.Label(text_col, text=name, bg=CARD, fg=TXT, font=("Segoe UI", 9, "bold"), anchor="w")
        name_lbl.pack(fill="x")
        sub_lbl = tk.Label(text_col, text=sub_txt, bg=CARD, fg=SUB, font=("Segoe UI", 8), anchor="w")
        sub_lbl.pack(fill="x")

        open_btn = tk.Button(
            row_card,
            text="Open",
            command=lambda p=full_path: open_path_directly(p),
            bg=ELEV,
            fg=BLUE,
            activebackground=BORDER,
            activeforeground=TXT,
            relief="flat",
            font=("Segoe UI", 8, "bold"),
            padx=10,
            pady=4,
            cursor="hand2",
        )
        open_btn.pack(side="right", padx=(6, 10))

        for w_item in (row_card, thumb_lbl, text_col, name_lbl, sub_lbl):
            w_item.bind("<Double-Button-1>", lambda _e, p=full_path: open_path_directly(p))
            w_item.bind("<MouseWheel>", _on_wheel)

    def refresh_files():
        for child in files_inner.winfo_children():
            child.destroy()
        visible_paths.clear()
        os.makedirs(state.shared_dir, exist_ok=True)
        mode = history_mode.get()

        sent_count = sum(1 for h in state.transfer_history if h["kind"] == "sent")
        recv_count = sum(1 for h in state.transfer_history if h["kind"] == "received")
        tab_all_btn.configure(
            bg=ORANGE if mode == "all" else ELEV,
            fg="#FFFFFF" if mode == "all" else SUB,
        )
        tab_sent_btn.configure(
            text=f"Sent ({sent_count})",
            bg=ORANGE if mode == "sent" else ELEV,
            fg="#FFFFFF" if mode == "sent" else SUB,
        )
        tab_recv_btn.configure(
            text=f"Received ({recv_count})",
            bg=ORANGE if mode == "received" else ELEV,
            fg="#FFFFFF" if mode == "received" else SUB,
        )

        if mode == "all":
            entries = sorted(
                e for e in os.listdir(state.shared_dir)
                if not e.endswith(".gptpart") and os.path.isfile(os.path.join(state.shared_dir, e))
            )
            if not entries:
                tk.Label(
                    files_inner,
                    text="Folder empty — click + Share File or send from phone",
                    bg=ELEV,
                    fg=SUB,
                    font=("Segoe UI", 9),
                    pady=24,
                ).pack(fill="x")
            else:
                for e in entries:
                    full = os.path.join(state.shared_dir, e)
                    sz = os.path.getsize(full)
                    visible_paths.append(full)
                    build_file_row(e, format_size_short(sz), full)
        else:
            items = [h for h in state.transfer_history if h["kind"] == mode]
            if not items:
                label = "sent to phone" if mode == "sent" else "received from phone"
                tk.Label(
                    files_inner,
                    text=f"No files {label} in this session yet",
                    bg=ELEV,
                    fg=SUB,
                    font=("Segoe UI", 9),
                    pady=24,
                ).pack(fill="x")
            else:
                for h in items:
                    spd = format_speed(h.get("speed_bps", 0.0))
                    visible_paths.append(h["path"])
                    build_file_row(
                        h["filename"],
                        f"{h['ts']}  •  {format_size_short(h['size'])}  •  {spd}",
                        h["path"],
                    )
        files_canvas.yview_moveto(0.0)

    def set_history_mode(mode: str):
        history_mode.set(mode)
        refresh_files()

    tab_all_btn.configure(command=lambda: set_history_mode("all"))
    tab_sent_btn.configure(command=lambda: set_history_mode("sent"))
    tab_recv_btn.configure(command=lambda: set_history_mode("received"))

    def open_shared_folder():
        os.makedirs(state.shared_dir, exist_ok=True)
        os.startfile(state.shared_dir)

    folder_bar_var = tk.StringVar(value=f"Save Folder: {state.shared_dir}")

    def choose_download_folder():
        chosen = filedialog.askdirectory(
            title="Select Download & Share Folder",
            initialdir=state.shared_dir if os.path.isdir(state.shared_dir) else os.path.expanduser("~"),
        )
        if not chosen:
            return
        try:
            os.makedirs(chosen, exist_ok=True)
        except OSError as exc:
            messagebox.showerror("Folder Error", f"Could not use folder:\n{exc}")
            return
        state.shared_dir = chosen
        save_pc_config({"shared_dir": chosen})
        folder_bar_var.set(f"Save Folder: {chosen}")
        refresh_files()

    def send_files_to_phone():
        picked = filedialog.askopenfilenames(title="Select file(s) to send to Phone")
        if not picked:
            return
        selected = list(picked)

        def worker():
            os.makedirs(state.shared_dir, exist_ok=True)
            for src in selected:
                try:
                    name = os.path.basename(src)
                    total_sz = max(1, os.path.getsize(src))
                    safe_name = sanitize_filename(name)
                    if os.path.abspath(os.path.dirname(src)) == os.path.abspath(state.shared_dir):
                        dest = src
                        spd = float(total_sz)
                        state.update_transfer("Ready for Phone", safe_name, total_sz, total_sz, False, spd)
                    else:
                        dest = unique_target_path(state.shared_dir, safe_name)
                        t0 = time.monotonic()
                        done = 0
                        last_ui = t0
                        state.update_transfer("Sending to Phone", name, 0, total_sz, True, 0.0)
                        with open(src, "rb") as f_in, open(dest, "wb") as f_out:
                            while True:
                                buf = f_in.read(1024 * 1024)
                                if not buf:
                                    break
                                f_out.write(buf)
                                done += len(buf)
                                now = time.monotonic()
                                if now - last_ui >= 0.18 or done >= total_sz:
                                    last_ui = now
                                    spd = done / max(0.001, now - t0)
                                    state.update_transfer("Staging for Phone", name, done, total_sz, True, spd)
                        spd = total_sz / max(0.001, time.monotonic() - t0)
                    saved = os.path.basename(dest)
                    state.update_transfer("Ready for Phone (Open Files on Phone)", saved, total_sz, total_sz, False, spd)
                    state.record_history("sent", saved, total_sz, dest, spd)
                except Exception as exc:
                    root.after(0, lambda m=str(exc): messagebox.showerror("Send to Phone", f"Failed to stage file:\n{m}"))
            root.after(0, refresh_files)

        threading.Thread(target=worker, daemon=True).start()

    def open_history_queue_dialog():
        win = tk.Toplevel(root)
        win.title("All Transfers & Queue History")
        win.geometry("760x480")
        win.configure(bg=BG)

        hdr_f = tk.Frame(win, bg=BG)
        hdr_f.pack(fill="x", padx=16, pady=(14, 8))
        tk.Label(hdr_f, text="Transfer History (Phone & TV)", bg=BG, fg=TXT, font=("Segoe UI", 14, "bold")).pack(
            side="left"
        )
        tk.Button(
            hdr_f,
            text="Open Save Folder",
            command=open_shared_folder,
            bg=ELEV,
            fg=BLUE,
            relief="flat",
            font=("Segoe UI", 9, "bold"),
            padx=10,
            pady=4,
            cursor="hand2",
        ).pack(side="right")

        style = ttk.Style(win)
        try:
            style.theme_use("clam")
        except Exception:
            pass
        style.configure("Gpt.Treeview", background=ELEV, foreground=TXT, fieldbackground=ELEV, borderwidth=0, rowheight=28)
        style.configure("Gpt.Treeview.Heading", background=CARD, foreground=BLUE, relief="flat", font=("Segoe UI", 9, "bold"))
        style.map("Gpt.Treeview", background=[("selected", "#1D4ED8")], foreground=[("selected", "#FFFFFF")])

        cols = ("target", "dir", "name", "size", "speed", "time")
        tree = ttk.Treeview(win, columns=cols, show="headings", style="Gpt.Treeview")
        for col_id, col_lbl, col_w in [
            ("target", "Device", 76),
            ("dir", "Type", 82),
            ("name", "File Name", 280),
            ("size", "Size", 86),
            ("speed", "Speed", 90),
            ("time", "Time", 66),
        ]:
            tree.heading(col_id, text=col_lbl)
            tree.column(col_id, width=col_w, anchor="w")
        tree.pack(fill="both", expand=True, padx=16, pady=(0, 14))

        row_paths: dict[str, str] = {}
        for h in state.transfer_history:
            iid = tree.insert(
                "",
                "end",
                values=(
                    "Phone",
                    h.get("kind", "").title(),
                    h.get("filename", ""),
                    format_size_short(int(h.get("size", 0))),
                    format_speed(float(h.get("speed_bps", 0.0))),
                    h.get("ts", ""),
                ),
            )
            row_paths[iid] = h.get("path", "")
        for h in state.tv_transfer_history:
            iid = tree.insert(
                "",
                "end",
                values=(
                    "TV",
                    f"{h.get('kind', '').title()} ({h.get('status', '')})",
                    h.get("filename", ""),
                    format_size_short(int(h.get("size", 0))),
                    format_speed(float(h.get("speed_bps", 0.0))),
                    h.get("ts", ""),
                ),
            )
            row_paths[iid] = h.get("path", "")

        def on_dbl(_e):
            sel = tree.selection()
            if sel:
                p = row_paths.get(sel[0], "")
                if p and os.path.exists(p):
                    open_path_directly(p)

        tree.bind("<Double-1>", on_dbl)

    view_all_hist_btn.configure(command=open_history_queue_dialog)

    def discover_tv_companions() -> list[dict]:
        found: dict[str, dict] = {}
        # 1) Send active UDP discovery probe on port 58766
        try:
            sock = socket.socket(socket.AF_INET, socket.SOCK_DGRAM)
            sock.setsockopt(socket.SOL_SOCKET, socket.SO_BROADCAST, 1)
            sock.settimeout(0.6)
            targets = ["255.255.255.255"]
            for ip in get_local_ips():
                parts = ip.split(".")
                if len(parts) == 4:
                    targets.append(f"{parts[0]}.{parts[1]}.{parts[2]}.255")
            for dst in set(targets):
                try:
                    sock.sendto(DISCOVER_MAGIC, (dst, UDP_DISCOVERY_PORT))
                except OSError:
                    pass
            end_ts = time.monotonic() + 0.85
            while time.monotonic() < end_ts:
                try:
                    data, addr = sock.recvfrom(4096)
                    info = json.loads(data.decode("utf-8", errors="ignore"))
                    if info.get("service") == "gpt_remote_tv":
                        host_ip = str(info.get("host") or addr[0]).strip()
                        if host_ip:
                            found[host_ip] = info
                except socket.timeout:
                    break
                except Exception:
                    pass
            sock.close()
        except Exception:
            pass
        # 2) Listen briefly for TV beacon broadcasts on port 58769
        try:
            bsock = socket.socket(socket.AF_INET, socket.SOCK_DGRAM)
            bsock.setsockopt(socket.SOL_SOCKET, socket.SO_REUSEADDR, 1)
            bsock.bind(("0.0.0.0", TV_BEACON_PORT))
            bsock.settimeout(0.55)
            try:
                data, addr = bsock.recvfrom(4096)
                info = json.loads(data.decode("utf-8", errors="ignore"))
                if info.get("service") == "gpt_remote_tv":
                    host_ip = str(info.get("host") or addr[0]).strip()
                    if host_ip:
                        found[host_ip] = info
            except Exception:
                pass
            bsock.close()
        except Exception:
            pass
        return list(found.values())

    tv_win_ref: dict[str, tk.Toplevel | None] = {"win": None}

    def open_connect_tv_dialog():
        existing = tv_win_ref["win"]
        if existing and existing.winfo_exists():
            existing.deiconify()
            existing.lift()
            return

        tv_win = tk.Toplevel(root)
        tv_win.title("Connect TV — Two-Way File Share & Storage Explorer")
        tv_win.geometry("880x620")
        tv_win.minsize(780, 540)
        tv_win.configure(bg=BG)
        tv_win_ref["win"] = tv_win

        style = ttk.Style(tv_win)
        try:
            style.theme_use("clam")
        except Exception:
            pass
        style.configure("Tv.Treeview", background=ELEV, foreground=TXT, fieldbackground=ELEV, borderwidth=0, rowheight=27)
        style.configure("Tv.Treeview.Heading", background=CARD, foreground=BLUE, relief="flat", font=("Segoe UI", 9, "bold"))
        style.map("Tv.Treeview", background=[("selected", "#0369A1")], foreground=[("selected", "#FFFFFF")])
        style.configure("Tv.TNotebook", background=BG, borderwidth=0)
        style.configure("Tv.TNotebook.Tab", background=CARD, foreground=SUB, padding=(14, 6), font=("Segoe UI", 9, "bold"))
        style.map("Tv.TNotebook.Tab", background=[("selected", ELEV)], foreground=[("selected", BLUE)])

        tv_ip_var = tk.StringVar(value=state.tv_host)
        tv_code_var = tk.StringVar(value=state.tv_pair_code)
        tv_status_var = tk.StringVar(value="Enter TV Wi-Fi IP & Pair Code or wait for auto-discovery...")
        tv_path_var = tk.StringVar(value="/storage/emulated/0")
        tv_save_var = tk.StringVar(value=f"Download to: {state.shared_dir}")
        tv_prog_var = tk.StringVar(value="Idle")
        tv_pct_var = tk.StringVar(value="")

        tv_entries_map: dict[str, dict] = {}
        tv_apps_map: dict[str, dict] = {}
        discovered_by_label: dict[str, dict] = {}

        # Top Bar: Title + Send Files to TV + View All
        top_bar = tk.Frame(tv_win, bg=BG)
        top_bar.pack(fill="x", padx=16, pady=(12, 8))
        tk.Label(top_bar, text="Connect Android TV", bg=BG, fg=TXT, font=("Segoe UI", 16, "bold")).pack(side="left")

        top_actions = tk.Frame(top_bar, bg=BG)
        top_actions.pack(side="right")

        send_tv_btn = tk.Button(
            top_actions,
            text="Send Files to TV",
            bg=ORANGE,
            fg="#FFFFFF",
            activebackground="#E05D00",
            activeforeground="#FFFFFF",
            relief="flat",
            font=("Segoe UI", 9, "bold"),
            padx=14,
            pady=6,
            cursor="hand2",
        )
        send_tv_btn.pack(side="left", padx=(0, 8))

        tk.Button(
            top_actions,
            text="View All History",
            command=open_history_queue_dialog,
            bg=ELEV,
            fg=BLUE,
            relief="flat",
            font=("Segoe UI", 9, "bold"),
            padx=10,
            pady=6,
            cursor="hand2",
        ).pack(side="left")

        # Connection Card
        conn_f = tk.Frame(tv_win, bg=CARD, highlightbackground=BORDER, highlightthickness=1)
        conn_f.pack(fill="x", padx=16, pady=(0, 8))

        row1 = tk.Frame(conn_f, bg=CARD)
        row1.pack(fill="x", padx=12, pady=(10, 6))
        tk.Label(row1, text="TV Wi-Fi IP:", bg=CARD, fg=SUB, font=("Segoe UI", 9, "bold")).pack(side="left")
        ip_entry = tk.Entry(row1, textvariable=tv_ip_var, width=18, bg=ELEV, fg=TXT, insertbackground=TXT, relief="flat", font=("Segoe UI", 10))
        ip_entry.pack(side="left", padx=(6, 12), ipady=4)

        tk.Label(row1, text="Pair Code:", bg=CARD, fg=SUB, font=("Segoe UI", 9, "bold")).pack(side="left")
        code_entry = tk.Entry(row1, textvariable=tv_code_var, width=10, bg=ELEV, fg=TXT, insertbackground=TXT, relief="flat", font=("Segoe UI", 10))
        code_entry.pack(side="left", padx=(6, 12), ipady=4)

        connect_btn = tk.Button(
            row1,
            text="Connect / Refresh",
            bg="#0284C7",
            fg="#FFFFFF",
            activebackground="#0369A1",
            activeforeground="#FFFFFF",
            relief="flat",
            font=("Segoe UI", 9, "bold"),
            padx=12,
            pady=4,
            cursor="hand2",
        )
        connect_btn.pack(side="left", padx=(0, 8))

        scan_btn = tk.Button(
            row1,
            text="Auto-Find TV",
            bg=ELEV,
            fg=BLUE,
            relief="flat",
            font=("Segoe UI", 9, "bold"),
            padx=10,
            pady=4,
            cursor="hand2",
        )
        scan_btn.pack(side="left")

        row_disc = tk.Frame(conn_f, bg=CARD)
        row_disc.pack(fill="x", padx=12, pady=(0, 8))
        disc_var = tk.StringVar(value="Detected TVs on Wi-Fi appear here")
        disc_menu = ttk.Combobox(row_disc, textvariable=disc_var, state="readonly", width=36)
        disc_menu.pack(side="left")
        status_lbl = tk.Label(row_disc, textvariable=tv_status_var, bg=CARD, fg=GREEN, font=("Segoe UI", 9))
        status_lbl.pack(side="left", padx=(12, 0))

        # Helper to make friendly error message (prevents confusing raw WinError 10060 popups)
        def friendly_net_error(exc: Exception) -> str:
            msg = str(exc)
            if "10060" in msg or "timed out" in msg.lower():
                return "Connection timed out — ensure TV & PC are on same Wi-Fi and GPT Remote TV is open."
            if "401" in msg or "unauthorized" in msg.lower():
                return "Invalid Pair Code — check the 6-digit code shown on TV."
            if "10061" in msg or "refused" in msg.lower():
                return "Connection refused — open GPT Remote TV app on your TV first."
            return f"Network error: {msg}"

        def tv_request_json(path_and_query: str, timeout_s: float = 4.0) -> dict:
            host = tv_ip_var.get().strip()
            token = tv_code_var.get().strip()
            if not host:
                raise RuntimeError("Enter TV Wi-Fi IP first.")
            req = urllib.request.Request(
                f"http://{host}:{FILE_HTTP_PORT}{path_and_query}",
                headers={"X-Auth-Token": token},
            )
            try:
                with urllib.request.urlopen(req, timeout=timeout_s) as resp:
                    return json.loads(resp.read().decode("utf-8"))
            except urllib.error.HTTPError as exc:
                if exc.code == 401:
                    raise RuntimeError("HTTP 401 Unauthorized: Wrong Pair Code.")
                raise RuntimeError(f"HTTP {exc.code}: {exc.reason}")

        # Notebook Tabs: Storage Explorer | TV Apps (.apk) | TV Transfer History
        nb = ttk.Notebook(tv_win, style="Tv.TNotebook")
        nb.pack(fill="both", expand=True, padx=16, pady=(0, 6))

        tab_storage = tk.Frame(nb, bg=BG)
        tab_apps = tk.Frame(nb, bg=BG)
        tab_hist = tk.Frame(nb, bg=BG)
        nb.add(tab_storage, text="  TV Storage Explorer  ")
        nb.add(tab_apps, text="  Installed TV Apps (.apk)  ")
        nb.add(tab_hist, text="  TV Sent / Received History  ")

        # --- Tab 1: TV Storage Explorer ---
        nav_bar = tk.Frame(tab_storage, bg=CARD)
        nav_bar.pack(fill="x", pady=(6, 6))
        up_btn = tk.Button(nav_bar, text="Up ↑", bg=ELEV, fg=TXT, relief="flat", font=("Segoe UI", 8, "bold"), padx=10, pady=4, cursor="hand2")
        up_btn.pack(side="left", padx=(6, 6), pady=4)
        home_btn = tk.Button(nav_bar, text="TV Home", bg=ELEV, fg=BLUE, relief="flat", font=("Segoe UI", 8, "bold"), padx=10, pady=4, cursor="hand2")
        home_btn.pack(side="left", padx=(0, 8), pady=4)
        tk.Label(nav_bar, textvariable=tv_path_var, bg=CARD, fg=TXT, font=("Segoe UI", 9), anchor="w").pack(side="left", fill="x", expand=True)

        storage_wrap = tk.Frame(tab_storage, bg=ELEV)
        storage_wrap.pack(fill="both", expand=True)
        storage_tree = ttk.Treeview(
            storage_wrap,
            columns=("kind", "size"),
            show="tree headings",
            selectmode="extended",
            style="Tv.Treeview",
        )
        storage_tree.heading("#0", text="Name (Double-click folder to open)")
        storage_tree.heading("kind", text="Type")
        storage_tree.heading("size", text="Size")
        storage_tree.column("#0", width=480, anchor="w")
        storage_tree.column("kind", width=110, anchor="w")
        storage_tree.column("size", width=120, anchor="e")
        st_scroll = tk.Scrollbar(storage_wrap, orient="vertical", command=storage_tree.yview)
        storage_tree.configure(yscrollcommand=st_scroll.set)
        storage_tree.pack(side="left", fill="both", expand=True)
        st_scroll.pack(side="right", fill="y")

        # --- Tab 2: Installed TV Apps ---
        apps_bar = tk.Frame(tab_apps, bg=CARD)
        apps_bar.pack(fill="x", pady=(6, 6))
        load_apps_btn = tk.Button(apps_bar, text="Refresh TV Apps", bg=ELEV, fg=BLUE, relief="flat", font=("Segoe UI", 8, "bold"), padx=12, pady=4, cursor="hand2")
        load_apps_btn.pack(side="left", padx=6, pady=4)
        tk.Label(apps_bar, text="Select TV app(s) and click Download Selected below to pull APK to PC", bg=CARD, fg=SUB, font=("Segoe UI", 9)).pack(side="left", padx=8)

        apps_wrap = tk.Frame(tab_apps, bg=ELEV)
        apps_wrap.pack(fill="both", expand=True)
        apps_tree = ttk.Treeview(
            apps_wrap,
            columns=("package", "size"),
            show="tree headings",
            selectmode="extended",
            style="Tv.Treeview",
        )
        apps_tree.heading("#0", text="App Name")
        apps_tree.heading("package", text="Package ID")
        apps_tree.heading("size", text="APK Size")
        apps_tree.column("#0", width=260, anchor="w")
        apps_tree.column("package", width=330, anchor="w")
        apps_tree.column("size", width=120, anchor="e")
        ap_scroll = tk.Scrollbar(apps_wrap, orient="vertical", command=apps_tree.yview)
        apps_tree.configure(yscrollcommand=ap_scroll.set)
        apps_tree.pack(side="left", fill="both", expand=True)
        ap_scroll.pack(side="right", fill="y")

        # --- Tab 3: TV Transfer History ---
        hist_wrap = tk.Frame(tab_hist, bg=ELEV)
        hist_wrap.pack(fill="both", expand=True, pady=(6, 0))
        tv_hist_tree = ttk.Treeview(
            hist_wrap,
            columns=("dir", "size", "speed", "status", "time"),
            show="tree headings",
            style="Tv.Treeview",
        )
        tv_hist_tree.heading("#0", text="File")
        tv_hist_tree.heading("dir", text="Direction")
        tv_hist_tree.heading("size", text="Size")
        tv_hist_tree.heading("speed", text="Speed")
        tv_hist_tree.heading("status", text="Status")
        tv_hist_tree.heading("time", text="Time")
        tv_hist_tree.column("#0", width=290, anchor="w")
        tv_hist_tree.column("dir", width=90, anchor="w")
        tv_hist_tree.column("size", width=90, anchor="e")
        tv_hist_tree.column("speed", width=95, anchor="e")
        tv_hist_tree.column("status", width=110, anchor="w")
        tv_hist_tree.column("time", width=65, anchor="w")
        tv_hist_tree.pack(fill="both", expand=True)

        def refresh_tv_hist_view():
            if not tv_win.winfo_exists():
                return
            for item in tv_hist_tree.get_children():
                tv_hist_tree.delete(item)
            for h in state.tv_transfer_history:
                tv_hist_tree.insert(
                    "",
                    "end",
                    text=h.get("filename", ""),
                    values=(
                        h.get("kind", "").title(),
                        format_size_short(int(h.get("size", 0))),
                        format_speed(float(h.get("speed_bps", 0.0))),
                        h.get("status", ""),
                        h.get("ts", ""),
                    ),
                )

        refresh_tv_hist_view()

        # Footer: Progress + Download Location + Download Selected
        ftr = tk.Frame(tv_win, bg=CARD, highlightbackground=BORDER, highlightthickness=1)
        ftr.pack(fill="x", padx=16, pady=(4, 14))

        ftr_top = tk.Frame(ftr, bg=CARD)
        ftr_top.pack(fill="x", padx=12, pady=(8, 4))
        tk.Label(ftr_top, textvariable=tv_prog_var, bg=CARD, fg=TXT, font=("Segoe UI", 9, "bold")).pack(side="left")
        tk.Label(ftr_top, textvariable=tv_pct_var, bg=CARD, fg=ORANGE, font=("Segoe UI", 10, "bold")).pack(side="right")

        tv_pb = tk.Canvas(ftr, height=10, bg=ELEV, highlightthickness=0)
        tv_pb.pack(fill="x", padx=12, pady=(0, 8))

        def draw_tv_pb(frac: float, active: bool):
            if not tv_win.winfo_exists():
                return
            tv_pb.delete("all")
            w = max(300, tv_pb.winfo_width())
            fw = max(0, min(w, int(w * frac)))
            tv_pb.create_rectangle(0, 0, w, 10, fill=ELEV, outline="")
            if fw > 0:
                tv_pb.create_rectangle(0, 0, fw, 10, fill=ORANGE if active else GREEN, outline="")

        ftr_bot = tk.Frame(ftr, bg=CARD)
        ftr_bot.pack(fill="x", padx=12, pady=(0, 10))
        tk.Label(ftr_bot, textvariable=tv_save_var, bg=CARD, fg=SUB, font=("Segoe UI", 8)).pack(side="left")

        def change_tv_save_dir():
            choose_download_folder()
            tv_save_var.set(f"Download to: {state.shared_dir}")

        tk.Button(ftr_bot, text="Change Folder", command=change_tv_save_dir, bg=ELEV, fg=BLUE, relief="flat", font=("Segoe UI", 8, "bold"), padx=8, pady=4, cursor="hand2").pack(side="left", padx=(8, 6))
        tk.Button(ftr_bot, text="Open Folder", command=open_shared_folder, bg=ELEV, fg=TXT, relief="flat", font=("Segoe UI", 8, "bold"), padx=8, pady=4, cursor="hand2").pack(side="left")

        dl_sel_btn = tk.Button(
            ftr_bot,
            text="Download Selected from TV",
            bg="#0EA5E9",
            fg="#062033",
            activebackground="#0284C7",
            activeforeground="#FFFFFF",
            relief="flat",
            font=("Segoe UI", 9, "bold"),
            padx=14,
            pady=5,
            cursor="hand2",
        )
        dl_sel_btn.pack(side="right")

        def browse_tv(path: str = ""):
            tv_status_var.set("Loading TV folder...")
            status_lbl.configure(fg=BLUE)

            def worker():
                try:
                    data = tv_request_json(f"/browse?path={urllib.parse.quote(path)}", timeout_s=4.5)
                    state.tv_host = tv_ip_var.get().strip()
                    state.tv_pair_code = tv_code_var.get().strip()
                    save_pc_config({"tv_host": state.tv_host, "tv_pair_code": state.tv_pair_code})

                    def apply():
                        if not tv_win.winfo_exists():
                            return
                        tv_path_var.set(data.get("path", path or "/storage/emulated/0"))
                        tv_entries_map.clear()
                        for iid in storage_tree.get_children():
                            storage_tree.delete(iid)
                        for entry in data.get("entries", []):
                            is_d = bool(entry.get("is_dir"))
                            sz_txt = "" if is_d else format_size_short(int(entry.get("size", 0)))
                            tp_txt = "Folder" if is_d else (os.path.splitext(entry.get("name", ""))[1].upper().lstrip(".") or "File")
                            iid = storage_tree.insert("", "end", text=("📁 " if is_d else "📄 ") + entry.get("name", ""), values=(tp_txt, sz_txt))
                            tv_entries_map[iid] = entry
                        tv_status_var.set(f"Connected to TV ({state.tv_host}) • {len(tv_entries_map)} items")
                        status_lbl.configure(fg=GREEN)

                    tv_win.after(0, apply)
                except Exception as exc:
                    msg = friendly_net_error(exc)
                    tv_win.after(0, lambda m=msg: (tv_status_var.set(m), status_lbl.configure(fg="#F87171")))

            threading.Thread(target=worker, daemon=True).start()

        def load_tv_apps():
            tv_status_var.set("Loading installed TV apps...")
            status_lbl.configure(fg=BLUE)

            def worker():
                try:
                    data = tv_request_json("/tv-apps", timeout_s=6.0)

                    def apply():
                        if not tv_win.winfo_exists():
                            return
                        tv_apps_map.clear()
                        for iid in apps_tree.get_children():
                            apps_tree.delete(iid)
                        for app in data.get("apps", []):
                            sz_txt = format_size_short(int(app.get("size", 0)))
                            iid = apps_tree.insert("", "end", text=app.get("name", ""), values=(app.get("package", ""), sz_txt))
                            tv_apps_map[iid] = app
                        tv_status_var.set(f"Loaded {len(tv_apps_map)} installed TV apps")
                        status_lbl.configure(fg=GREEN)

                    tv_win.after(0, apply)
                except Exception as exc:
                    msg = friendly_net_error(exc)
                    tv_win.after(0, lambda m=msg: (tv_status_var.set(m), status_lbl.configure(fg="#F87171")))

            threading.Thread(target=worker, daemon=True).start()

        def do_connect_tv():
            browse_tv("")
            if str(nb.select()) == str(tab_apps):
                load_tv_apps()

        def do_scan_tv():
            tv_status_var.set("Scanning Wi-Fi for Android TV...")
            status_lbl.configure(fg=BLUE)

            def worker():
                tvs = discover_tv_companions()

                def apply():
                    if not tv_win.winfo_exists():
                        return
                    discovered_by_label.clear()
                    labels = []
                    for info in tvs:
                        lbl = f"{info.get('name', 'Android TV')} ({info.get('host', '')})"
                        discovered_by_label[lbl] = info
                        labels.append(lbl)
                    disc_menu["values"] = labels
                    if labels:
                        first_info = discovered_by_label[labels[0]]
                        disc_var.set(labels[0])
                        if not tv_ip_var.get().strip():
                            tv_ip_var.set(str(first_info.get("host", "")).strip())
                        if first_info.get("token") and not tv_code_var.get().strip():
                            tv_code_var.set(str(first_info.get("token", "")).strip())
                        tv_status_var.set(f"Found {len(labels)} TV(s) on Wi-Fi")
                        status_lbl.configure(fg=GREEN)
                        if tv_ip_var.get().strip() and tv_code_var.get().strip():
                            browse_tv("")
                    else:
                        tv_status_var.set("No TV auto-detected yet — enter IP & Pair Code from TV screen.")
                        status_lbl.configure(fg="#FBBF24")

                tv_win.after(0, apply)

            threading.Thread(target=worker, daemon=True).start()

        def on_pick_disc(_e=None):
            info = discovered_by_label.get(disc_var.get())
            if info:
                tv_ip_var.set(str(info.get("host", "")).strip())
                if info.get("token"):
                    tv_code_var.set(str(info.get("token", "")).strip())
                browse_tv("")

        disc_menu.bind("<<ComboboxSelected>>", on_pick_disc)

        def on_storage_double_click(_e=None):
            sel = storage_tree.selection()
            if not sel:
                return
            entry = tv_entries_map.get(sel[0])
            if entry and entry.get("is_dir"):
                browse_tv(str(entry.get("path", "")))

        storage_tree.bind("<Double-1>", on_storage_double_click)
        up_btn.configure(command=lambda: browse_tv(os.path.dirname(tv_path_var.get().rstrip("/")) or "/storage/emulated/0"))
        home_btn.configure(command=lambda: browse_tv(""))
        connect_btn.configure(command=do_connect_tv)
        scan_btn.configure(command=do_scan_tv)
        load_apps_btn.configure(command=load_tv_apps)

        def send_files_to_tv_worker():
            host = tv_ip_var.get().strip()
            token = tv_code_var.get().strip()
            if not host or not token:
                messagebox.showwarning("Connect TV", "Enter TV Wi-Fi IP and Pair Code first.", parent=tv_win)
                return
            picked = filedialog.askopenfilenames(title="Select file(s) to send to Android TV", parent=tv_win)
            if not picked:
                return
            files = list(picked)

            def worker():
                for src in files:
                    name = os.path.basename(src)
                    safe = sanitize_filename(name)
                    total_sz = max(1, os.path.getsize(src))
                    sid = uuid.uuid4().hex[:12]
                    t0 = time.monotonic()
                    last_ui = t0
                    sent = 0
                    conn = None
                    try:
                        tv_win.after(0, lambda n=safe: (tv_prog_var.set(f"Sending to TV: {n}"), tv_pct_var.set("0%"), draw_tv_pb(0.0, True)))
                        conn = http.client.HTTPConnection(host, FILE_HTTP_PORT, timeout=30.0)
                        q_name = urllib.parse.quote(safe)
                        conn.putrequest("POST", f"/upload?name={q_name}&session={sid}&total={total_sz}")
                        conn.putheader("X-Auth-Token", token)
                        conn.putheader("X-Filename", q_name)
                        conn.putheader("Content-Length", str(total_sz))
                        conn.putheader("Connection", "close")
                        conn.endheaders()
                        with open(src, "rb") as fh:
                            while True:
                                chunk = fh.read(1024 * 1024)
                                if not chunk:
                                    break
                                conn.send(chunk)
                                sent += len(chunk)
                                now = time.monotonic()
                                if now - last_ui >= 0.2 or sent >= total_sz:
                                    last_ui = now
                                    spd = sent / max(0.001, now - t0)
                                    frac = sent / float(total_sz)
                                    tv_win.after(
                                        0,
                                        lambda f=frac, sp=spd, n=safe: (
                                            tv_prog_var.set(f"Sending {n} • {format_speed(sp)}"),
                                            tv_pct_var.set(f"{int(f * 100)}%"),
                                            draw_tv_pb(f, True),
                                        ),
                                    )
                        resp = conn.getresponse()
                        resp.read()
                        if resp.status == 401:
                            raise RuntimeError("HTTP 401 Unauthorized: Wrong Pair Code.")
                        if resp.status >= 400:
                            raise RuntimeError(f"TV returned HTTP {resp.status}")
                        spd = total_sz / max(0.001, time.monotonic() - t0)
                        state.record_tv_history("sent", safe, total_sz, src, spd, "Sent to TV")
                        tv_win.after(
                            0,
                            lambda sp=spd, n=safe: (
                                tv_prog_var.set(f"Sent to TV: {n} ({format_speed(sp)})"),
                                tv_pct_var.set("100%"),
                                draw_tv_pb(1.0, False),
                                refresh_tv_hist_view(),
                            ),
                        )
                    except Exception as exc:
                        msg = friendly_net_error(exc)
                        state.record_tv_history("sent", safe, sent, src, 0.0, "Failed")
                        tv_win.after(0, lambda m=msg: (tv_prog_var.set(m), tv_pct_var.set("ERR"), draw_tv_pb(0.0, False), refresh_tv_hist_view()))
                    finally:
                        if conn is not None:
                            try:
                                conn.close()
                            except Exception:
                                pass
                tv_win.after(0, lambda: browse_tv(tv_path_var.get()))

            threading.Thread(target=worker, daemon=True).start()

        def download_selected_from_tv():
            host = tv_ip_var.get().strip()
            token = tv_code_var.get().strip()
            if not host or not token:
                messagebox.showwarning("Connect TV", "Connect to TV first.", parent=tv_win)
                return

            active_tab = str(nb.select())
            jobs: list[tuple[str, str]] = []  # (url_path, out_filename)
            if active_tab == str(tab_apps):
                for iid in apps_tree.selection():
                    app = tv_apps_map.get(iid)
                    if app:
                        pkg = str(app.get("package", ""))
                        apk_name = sanitize_filename(f"{app.get('name', pkg)}.apk")
                        jobs.append((f"/download?pkg={urllib.parse.quote(pkg)}", apk_name))
            else:
                for iid in storage_tree.selection():
                    entry = tv_entries_map.get(iid)
                    if entry and not entry.get("is_dir"):
                        rpath = str(entry.get("path", ""))
                        fname = sanitize_filename(str(entry.get("name", "tv_file.bin")))
                        jobs.append((f"/download?path={urllib.parse.quote(rpath)}", fname))

            if not jobs:
                messagebox.showinfo("Select Files", "Select one or more files or TV apps first.", parent=tv_win)
                return

            def worker():
                os.makedirs(state.shared_dir, exist_ok=True)
                for url_path, out_name in jobs:
                    conn = None
                    done = 0
                    total_sz = 0
                    dest_path = unique_target_path(state.shared_dir, out_name)
                    t0 = time.monotonic()
                    last_ui = t0
                    try:
                        tv_win.after(0, lambda n=out_name: (tv_prog_var.set(f"Downloading from TV: {n}"), tv_pct_var.set("0%"), draw_tv_pb(0.0, True)))
                        conn = http.client.HTTPConnection(host, FILE_HTTP_PORT, timeout=30.0)
                        conn.request("GET", url_path, headers={"X-Auth-Token": token})
                        resp = conn.getresponse()
                        if resp.status == 401:
                            raise RuntimeError("HTTP 401 Unauthorized: Wrong Pair Code.")
                        if resp.status >= 400:
                            raise RuntimeError(f"TV returned HTTP {resp.status}")
                        total_sz = int(resp.getheader("Content-Length") or "0")
                        with open(dest_path, "wb") as out_fh:
                            while True:
                                chunk = resp.read(1024 * 1024)
                                if not chunk:
                                    break
                                out_fh.write(chunk)
                                done += len(chunk)
                                now = time.monotonic()
                                if now - last_ui >= 0.18 or (total_sz > 0 and done >= total_sz):
                                    last_ui = now
                                    spd = done / max(0.001, now - t0)
                                    frac = (done / float(total_sz)) if total_sz > 0 else 0.5
                                    tv_win.after(
                                        0,
                                        lambda f=frac, sp=spd, n=out_name: (
                                            tv_prog_var.set(f"Downloading {n} • {format_speed(sp)}"),
                                            tv_pct_var.set(f"{int(f * 100)}%"),
                                            draw_tv_pb(f, True),
                                        ),
                                    )
                        spd = done / max(0.001, time.monotonic() - t0)
                        saved_name = os.path.basename(dest_path)
                        state.record_tv_history("received", saved_name, done, dest_path, spd, "Saved to PC")
                        state.record_history("received", saved_name, done, dest_path, spd)
                        tv_win.after(
                            0,
                            lambda sp=spd, n=saved_name: (
                                tv_prog_var.set(f"Saved: {n} ({format_speed(sp)})"),
                                tv_pct_var.set("100%"),
                                draw_tv_pb(1.0, False),
                                refresh_tv_hist_view(),
                            ),
                        )
                    except Exception as exc:
                        if os.path.isfile(dest_path) and done == 0:
                            try:
                                os.remove(dest_path)
                            except OSError:
                                pass
                        msg = friendly_net_error(exc)
                        state.record_tv_history("received", out_name, done, dest_path, 0.0, "Failed")
                        tv_win.after(0, lambda m=msg: (tv_prog_var.set(m), tv_pct_var.set("ERR"), draw_tv_pb(0.0, False), refresh_tv_hist_view()))
                    finally:
                        if conn is not None:
                            try:
                                conn.close()
                            except Exception:
                                pass
                root.after(0, refresh_files)

            threading.Thread(target=worker, daemon=True).start()

        send_tv_btn.configure(command=send_files_to_tv_worker)
        dl_sel_btn.configure(command=download_selected_from_tv)

        def on_tab_changed(_e=None):
            if str(nb.select()) == str(tab_apps) and not tv_apps_map and tv_ip_var.get().strip() and tv_code_var.get().strip():
                load_tv_apps()

        nb.bind("<<NotebookTabChanged>>", on_tab_changed)
        do_scan_tv()

    tk.Button(
        btn_row,
        text="Send to Phone",
        command=send_files_to_phone,
        bg=ORANGE,
        fg="#FFFFFF",
        activebackground="#E05D00",
        activeforeground="#FFFFFF",
        relief="flat",
        font=("Segoe UI", 9, "bold"),
        padx=12,
        pady=5,
        cursor="hand2",
    ).pack(side="left", padx=(0, 8))

    tk.Button(
        btn_row,
        text="Connect TV",
        command=open_connect_tv_dialog,
        bg="#0284C7",
        fg="#FFFFFF",
        activebackground="#0369A1",
        activeforeground="#FFFFFF",
        relief="flat",
        font=("Segoe UI", 9, "bold"),
        padx=12,
        pady=5,
        cursor="hand2",
    ).pack(side="left")

    folder_row = tk.Frame(file_card, bg=CARD)
    folder_row.pack(fill="x", padx=16, pady=(0, 8))
    tk.Label(
        folder_row,
        textvariable=folder_bar_var,
        bg=CARD,
        fg=SUB,
        font=("Segoe UI", 8),
    ).pack(side="left")
    tk.Button(
        folder_row,
        text="Change Folder",
        command=choose_download_folder,
        bg=ELEV,
        fg=BLUE,
        relief="flat",
        font=("Segoe UI", 8, "bold"),
        padx=8,
        pady=2,
        cursor="hand2",
    ).pack(side="right", padx=(6, 0))
    tk.Button(
        folder_row,
        text="Open Folder",
        command=open_shared_folder,
        bg=ELEV,
        fg=TXT,
        relief="flat",
        font=("Segoe UI", 8, "bold"),
        padx=8,
        pady=2,
        cursor="hand2",
    ).pack(side="right")

    files_list_wrap.pack(fill="both", expand=True, padx=16, pady=(0, 14))

    # Wire live background state updates safely onto Tk thread
    state.on_change = lambda: root.after(0, refresh_status)
    state.on_files_change = lambda: root.after(0, refresh_files)
    state.on_transfer = lambda: root.after(0, refresh_transfer)
    state.on_phone_frame = lambda data: root.after(0, lambda d=data: (
        open_phone_mirror_window() if not (phone_win_ref["win"] and phone_win_ref["win"].winfo_exists()) else None,
        render_phone_frame(d),
    ))

    refresh_status()
    refresh_files()
    refresh_transfer()

    # Background Win32 Tray Icon so closing window keeps service alive in System Tray
    def tray_thread():
        run_windows_tray_bridge(
            state=state,
            stop_event=stop_event,
            on_show_window=lambda: root.after(0, lambda: (root.deiconify(), root.lift())),
            on_exit=lambda: root.after(0, quit_completely),
        )

    threading.Thread(target=tray_thread, daemon=True).start()

    if start_minimized:
        root.withdraw()

    root.mainloop()


def run_windows_tray_bridge(
    state: RemoteServerState,
    stop_event: threading.Event,
    on_show_window,
    on_exit,
) -> None:
    from ctypes import wintypes

    user32 = ctypes.windll.user32
    kernel32 = ctypes.windll.kernel32
    shell32 = ctypes.windll.shell32

    LRESULT = ctypes.c_ssize_t
    WNDPROC = ctypes.WINFUNCTYPE(LRESULT, wintypes.HWND, wintypes.UINT, wintypes.WPARAM, wintypes.LPARAM)

    WM_DESTROY = 0x0002
    WM_LBUTTONUP = 0x0202
    WM_RBUTTONUP = 0x0205
    WM_TRAY = 0x8001

    NIM_ADD = 0x00000000
    NIM_DELETE = 0x00000002
    NIF_MESSAGE = 0x00000001
    NIF_ICON = 0x00000002
    NIF_TIP = 0x00000004

    MF_STRING = 0x00000000
    MF_SEPARATOR = 0x00000800
    TPM_LEFTALIGN = 0x0000
    TPM_BOTTOMALIGN = 0x0020
    TPM_RETURNCMD = 0x0100

    ID_OPEN = 1001
    ID_EXIT = 1002

    class WNDCLASSEXW(ctypes.Structure):
        _fields_ = [
            ("cbSize", wintypes.UINT),
            ("style", wintypes.UINT),
            ("lpfnWndProc", WNDPROC),
            ("cbClsExtra", ctypes.c_int),
            ("cbWndExtra", ctypes.c_int),
            ("hInstance", wintypes.HINSTANCE),
            ("hIcon", wintypes.HICON),
            ("hCursor", wintypes.HANDLE),
            ("hbrBackground", wintypes.HBRUSH),
            ("lpszMenuName", wintypes.LPCWSTR),
            ("lpszClassName", wintypes.LPCWSTR),
            ("hIconSm", wintypes.HICON),
        ]

    class GUID(ctypes.Structure):
        _fields_ = [
            ("Data1", wintypes.DWORD),
            ("Data2", wintypes.WORD),
            ("Data3", wintypes.WORD),
            ("Data4", ctypes.c_ubyte * 8),
        ]

    class NOTIFYICONDATAW(ctypes.Structure):
        _fields_ = [
            ("cbSize", wintypes.DWORD),
            ("hWnd", wintypes.HWND),
            ("uID", wintypes.UINT),
            ("uFlags", wintypes.UINT),
            ("uCallbackMessage", wintypes.UINT),
            ("hIcon", wintypes.HICON),
            ("szTip", wintypes.WCHAR * 128),
            ("dwState", wintypes.DWORD),
            ("dwStateMask", wintypes.DWORD),
            ("szInfo", wintypes.WCHAR * 256),
            ("uTimeoutOrVersion", wintypes.UINT),
            ("szInfoTitle", wintypes.WCHAR * 64),
            ("dwInfoFlags", wintypes.DWORD),
            ("guidItem", GUID),
            ("hBalloonIcon", wintypes.HICON),
        ]

    user32.DefWindowProcW.argtypes = [wintypes.HWND, wintypes.UINT, wintypes.WPARAM, wintypes.LPARAM]
    user32.DefWindowProcW.restype = LRESULT

    hinstance = kernel32.GetModuleHandleW(None)
    base_dir = getattr(sys, "_MEIPASS", os.path.dirname(os.path.abspath(__file__)))
    ico_candidates = [
        os.path.join(base_dir, "gpt_remote.ico"),
        os.path.join(os.path.dirname(os.path.abspath(__file__)), "gpt_remote.ico"),
    ]
    hicon = None
    for ico_path in ico_candidates:
        if os.path.isfile(ico_path):
            loaded = user32.LoadImageW(None, ico_path, 1, 0, 0, 0x0010 | 0x0040)
            if loaded:
                hicon = loaded
                break
    if not hicon:
        hicon = shell32.ExtractIconW(hinstance, "shell32.dll", 15)
    if not hicon or hicon == 1:
        hicon = user32.LoadIconW(None, ctypes.cast(32512, wintypes.LPCWSTR))

    def show_menu(hwnd):
        hmenu = user32.CreatePopupMenu()
        user32.AppendMenuW(hmenu, MF_STRING, ID_OPEN, "Open GPT Remote PC")
        user32.AppendMenuW(hmenu, MF_SEPARATOR, 0, None)
        user32.AppendMenuW(hmenu, MF_STRING, ID_EXIT, "Exit")
        pt = wintypes.POINT()
        user32.GetCursorPos(ctypes.byref(pt))
        user32.SetForegroundWindow(hwnd)
        cmd = user32.TrackPopupMenu(
            hmenu, TPM_LEFTALIGN | TPM_BOTTOMALIGN | TPM_RETURNCMD, pt.x, pt.y, 0, hwnd, None
        )
        user32.DestroyMenu(hmenu)
        if cmd == ID_OPEN:
            on_show_window()
        elif cmd == ID_EXIT:
            on_exit()

    def wnd_proc(hwnd, msg, wparam, lparam):
        if msg == WM_TRAY:
            ev = lparam & 0xFFFF
            if ev == WM_LBUTTONUP:
                on_show_window()
            elif ev == WM_RBUTTONUP:
                show_menu(hwnd)
            return 0
        if msg == WM_DESTROY:
            user32.PostQuitMessage(0)
            return 0
        return user32.DefWindowProcW(hwnd, msg, wparam, lparam)

    cb = WNDPROC(wnd_proc)
    cls_name = "GptRemotePcTrayBridge"
    wc = WNDCLASSEXW()
    wc.cbSize = ctypes.sizeof(WNDCLASSEXW)
    wc.lpfnWndProc = cb
    wc.hInstance = hinstance
    wc.hIcon = hicon
    wc.lpszClassName = cls_name
    user32.RegisterClassExW(ctypes.byref(wc))

    hwnd = user32.CreateWindowExW(0, cls_name, "GPT Remote Tray", 0, 0, 0, 0, 0, None, None, hinstance, None)
    nid = NOTIFYICONDATAW()
    nid.cbSize = ctypes.sizeof(NOTIFYICONDATAW)
    nid.hWnd = hwnd
    nid.uID = 1
    nid.uFlags = NIF_MESSAGE | NIF_ICON | NIF_TIP
    nid.uCallbackMessage = WM_TRAY
    nid.hIcon = hicon
    nid.szTip = "GPT Remote PC"
    shell32.Shell_NotifyIconW(NIM_ADD, ctypes.byref(nid))

    def watch_stop():
        stop_event.wait()
        user32.PostMessageW(hwnd, WM_DESTROY, 0, 0)

    threading.Thread(target=watch_stop, daemon=True).start()

    msg_struct = wintypes.MSG()
    while user32.GetMessageW(ctypes.byref(msg_struct), None, 0, 0) > 0:
        user32.TranslateMessage(ctypes.byref(msg_struct))
        user32.DispatchMessageW(ctypes.byref(msg_struct))

    shell32.Shell_NotifyIconW(NIM_DELETE, ctypes.byref(nid))


def main() -> None:
    stop_stale_windows_instances()
    backend = create_backend()
    state = RemoteServerState()
    stop_event = threading.Event()

    threading.Thread(target=udp_discovery_loop, args=(state, stop_event), daemon=True).start()
    threading.Thread(target=tcp_server_loop, args=(backend, state, stop_event), daemon=True).start()
    threading.Thread(target=screen_server_loop, args=(state, stop_event), daemon=True).start()
    threading.Thread(target=file_http_server_loop, args=(state, stop_event), daemon=True).start()

    if platform.system() == "Windows":
        start_minimized = "--tray" in sys.argv
        run_windows_desktop_app(state, stop_event, start_minimized=start_minimized)
    else:
        ips = get_local_ips()
        print(f"GPT Remote PC running on '{socket.gethostname()}' ({platform.system()})")
        print(f"Wi-Fi IP(s): {', '.join(ips) if ips else 'unknown'} | Ports: {TCP_PORT}/{SCREEN_PORT}/{FILE_HTTP_PORT}")
        try:
            stop_event.wait()
        except KeyboardInterrupt:
            stop_event.set()


if __name__ == "__main__":
    main()
