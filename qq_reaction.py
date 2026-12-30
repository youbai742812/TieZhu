"""本机单次会话。只请求选定群的近期消息和表情回应。"""
import datetime
import ctypes
import http.client
import json
import re
import os
from pathlib import Path
import secrets
import shutil
import socket
import subprocess
import time


BASE = Path(__file__).resolve().parent
PRIVATE = Path(os.environ["LOCALAPPDATA"]).resolve() / "TieZhu"
CURRENT_ACCOUNT = None
ENGINE = BASE / "NeroNet-2.3.3-win-x64-with-node"
HOME = PRIVATE / "session-zhu"
QQ = None
MARK = "qq-zhu-session-v1"


def documents():
    buf = ctypes.create_unicode_buffer(32768)
    if ctypes.windll.shell32.SHGetFolderPathW(None, 5, None, 0, buf) != 0:
        raise OSError("找不到 Windows 文档目录。")
    return Path(buf.value) / "Tencent Files"


def prepare_local():
    PRIVATE.mkdir(mode=0o700, exist_ok=True)
    if PRIVATE.is_symlink() or PRIVATE.is_junction() or PRIVATE.resolve() != PRIVATE:
        raise RuntimeError("本机贴祝目录指向了其他位置。请更换 Windows 用户目录后重试。")


def local_accounts():
    users = [p.name for p in documents().iterdir()
             if re.fullmatch(r"[1-9][0-9]{4,10}", p.name) and (p / "nt_qq/nt_data/Emoji").is_dir()]
    return users


def my_qq():
    if not CURRENT_ACCOUNT or not QQ:
        raise RuntimeError("请先登录电脑 QQ，在贴祝窗口选定账号。")
    return CURRENT_ACCOUNT


def local_port():
    with socket.socket() as sock:
        sock.bind(("127.0.0.1", 0))
        return sock.getsockname()[1]


def write_conf(path, data):
    with path.open("x", encoding="utf-8") as f:
        json.dump(data, f, ensure_ascii=False)


def remove_session():
    # 只能清本工具明确创建的独立会话，拒绝通过链接跳到别处。
    if (HOME.resolve() != (PRIVATE / "session-zhu")
            or HOME.is_symlink() or HOME.is_junction() or not (HOME / MARK).is_file()):
        raise RuntimeError("会话路径异常，已停止清理。")
    for attempt in range(5):
        try:
            shutil.rmtree(HOME)
            return
        except PermissionError:
            if attempt == 4:
                raise RuntimeError("缓存还被占用。稍后运行一次“停止贴祝”。")
            time.sleep(.5)


def engine(action):
    args = [str(ENGINE / "node.exe"), str(ENGINE / "app/index.mjs"), action, "--home", str(HOME)]
    env = {k: v for k, v in os.environ.items()
           if not k.upper().startswith(("NERONET_", "NODE_OPTIONS", "NODE_PATH"))}
    env["NERONET_UPDATE_CHECK"] = "0"
    env["NERONET_LOG_LEVEL"] = "error"
    if action == "start":
        args += ["--profile", str(HOME / "deployment.json"), "--wait", "12"]
        env["NERONET_WEBUI_BOOTSTRAP_PASSWORD"] = secrets.token_urlsafe(38)
    res = subprocess.run(args, cwd=ENGINE, env=env, stdin=subprocess.DEVNULL,
                         stdout=subprocess.PIPE, stderr=subprocess.STDOUT, timeout=65,
                         creationflags=subprocess.CREATE_NO_WINDOW)
    if res.returncode:
        reason = res.stdout.decode("utf-8", "replace")
        code = re.search(r"\bNERONET_[A-Z0-9_]+\b|EADDRINUSE|EACCES|EPERM", reason)
        status = code.group() if code else f"返回码 {res.returncode}"
        if action == "stop":
            raise RuntimeError(f"服务没有确认停止，请运行“停止贴祝”。{status}")
        raise RuntimeError(f"本地服务启动失败，请确认 QQ 已在本机登录。{status}")


def stop_session():
    if not HOME.is_dir():
        return
    if (HOME.resolve() != (PRIVATE / "session-zhu")
            or HOME.is_symlink() or HOME.is_junction() or not (HOME / MARK).is_file()):
        raise RuntimeError("这不是贴祝的会话目录，已停止操作。")
    engine("stop")
    remove_session()


class Session:
    def __init__(self, group=None):
        self.group = group
        self.user = my_qq()
        self.api = LocalQQ(local_port())
        self.api.token = secrets.token_urlsafe(36)
        self.owns = False
        self.started = False

    def start(self, cancelled=lambda: False):
        if self.group is not None and not re.fullmatch(r"[1-9]\d{3,11}", str(self.group)):
            raise ValueError("请输入正确的群号。")
        prepare_local()
        if BASE.resolve() != BASE:
            raise RuntimeError("运行目录有变化，未启动。")
        try:
            HOME.mkdir(mode=0o700)
        except FileExistsError:
            raise RuntimeError("贴祝正在运行或上次未正常退出。先关掉另一个窗口，或运行“停止贴祝”。") from None
        (HOME / MARK).touch(exist_ok=False)
        self.owns = True
        cfg = HOME / "config"
        cfg.mkdir()
        write_conf(HOME / "deployment.json", dict(schema=1, mode="portable",
                   allowedComputerName=None, qqExecutable=str(QQ), installRoot=str(BASE),
                   homeRoot=str(PRIVATE), portableData=False, managementHosts=["127.0.0.1", "localhost", "::1"]))
        write_conf(HOME / "account-binding.json", dict(uin=self.user, enrolledPid=None))
        allow = {"get_login_info": {"params": "none"}}
        if self.group is not None:
            for name in ("get_group_msg_history", "get_msg", "set_msg_emoji_like"):
                allow[name] = {"groupIds": [int(self.group)]}
        else:
            allow["get_supported_actions"] = {"params": "none"}
        node = dict(name="local-zhu", host="127.0.0.1", port=self.api.port, path="/",
                    accessToken=self.api.token, messageFormat="array", reportSelfMessage=False,
                    enableWebSocket=False, actionPolicy={"allow": allow})
        write_conf(cfg / f"onebot_{self.user}.json", dict(
            mode="snapshot", networks=dict(httpServers=[node], httpClients=[], wsServers=[], wsClients=[]),
            statusCommand=dict(enabled=False, swallow=False, cooldownSeconds=5, trigger="#状态"),
            notifications={"channelIds": []}))
        web = local_port()
        while web == self.api.port:
            web = local_port()
        write_conf(cfg / "runtime.json", dict(webuiHost="127.0.0.1", webuiPort=web,
                   logMaxTotalMb=2, logRetainDays=0, logPerUin=False, updateCheck=False))
        if cancelled():
            raise RuntimeError("操作已取消。")
        self.started = True
        engine("start")
        until = time.monotonic() + 72
        while not cancelled():
            try:
                who = self.api.account()
            except (ConnectionError, RuntimeError, TimeoutError, http.client.HTTPException):
                if time.monotonic() >= until:
                    raise RuntimeError("没有连上当前账号。请确认账号已登录并在本机打开 QQ。")
                time.sleep(.5)
                continue
            if who != self.user:
                raise RuntimeError("QQ 账号已切换，停止操作。")
            return self
        raise RuntimeError("操作已取消。")

    def close(self):
        if self.owns:
            if self.started:
                stop_session()
            else:
                remove_session()
            self.owns = False


def test_connection():
    session = Session()
    try:
        session.start()
        print("QQ 账号已就绪，仅查询支持的动作，不读取群消息。", flush=True)
        actions = session.api.call("get_supported_actions")
        for name in ("get_group_msg_history", "get_msg", "set_msg_emoji_like"):
            print(name, "可用" if name in actions else "未列出")
    finally:
        session.close()
        print("本次连接已结束。")


class NeedToken(Exception):
    def __str__(self):
        return "本地接口未通过认证，连接已停止。"


class LocalQQ:
    def __init__(self, port):
        if not 1 <= port <= 65535:
            raise ValueError("端口范围是 1 到 65535。")
        self.port = port
        self.token = ""

    def call(self, name, **params):
        conn = http.client.HTTPConnection("127.0.0.1", self.port, timeout=25 if name=="get_group_msg_history" else 10)
        try:
            headers = {"Content-Type": "application/json"}
            if self.token:
                headers["Authorization"] = "Bearer " + self.token
            conn.request("POST", "/" + name, json.dumps(params), headers)
            res = conn.getresponse()
            if res.status in (401, 403):
                raise NeedToken()
            if res.status != 200:
                raise RuntimeError(f"本机接口返回 HTTP {res.status}，请检查 OneBot 端口。")
            try:
                payload = json.load(res)
            except ValueError:
                raise RuntimeError("此端口没有返回 OneBot 数据。") from None
        except ConnectionRefusedError:
            raise RuntimeError(f"本地接口尚未连接。") from None
        finally:
            conn.close()
        if not isinstance(payload, dict) or payload.get("status") != "ok" or payload.get("retcode") != 0:
            code = re.search(r"NERONET_[A-Z0-9_]+", str(payload))
            reason = code.group() if code else str(payload.get("retcode", "")) if isinstance(payload, dict) else ""
            if name == "get_group_msg_history":
                raise RuntimeError(f"没读到该群的消息。请确认群号和登录账号。{reason}")
            if name == "get_msg":
                raise RuntimeError(f"这条消息已无法定位，请刷新后重新选。{reason}")
            if name == "set_msg_emoji_like":
                raise RuntimeError(f"QQ 未确认这次回应，请到群里看一下。{reason}")
            raise RuntimeError(f"QQ 没有确认操作成功。{reason}")
        return payload.get("data")

    def account(self):
        return str(self.call("get_login_info")["user_id"])

    def recent(self, group, account, before=0):
        query = {"group_id": int(group), "count": 30}
        if before > 0:
            query.update(message_seq=int(before), reverse_order=True)
        data = self.call("get_group_msg_history", **query)
        if isinstance(data, dict):
            data = data.get("messages")
        if not isinstance(data, list):
            raise RuntimeError("接口不支持读取最近的群消息。")
        return sorted((msg for msg in data
                       if isinstance(msg, dict) and str(msg.get("group_id")) == str(group)
                       and str(msg.get("self_id", account)) == account
                       and msg.get("message_type", "group") == "group"
                       and re.fullmatch(r"-?[0-9]+", str(msg.get("message_id")))
                       and int(msg["message_id"]) != 0),
                      key=lambda m: (int(m.get("time", 0)), int(m.get("message_seq") or 0)), reverse=True)[:30]

    def react(self, account, group, msg_id, add):
        if self.account() != account:
            raise RuntimeError("登录账号变了，已停止。")
        current = self.call("get_msg", message_id=msg_id)
        if (current.get("message_type") != "group" or str(current.get("group_id")) != str(group)
                or str(current.get("message_id")) != str(msg_id)
                or str(current.get("self_id", account)) != account):
            raise RuntimeError("目标不在这个群里，已停止。")
        self.call("set_msg_emoji_like", message_id=msg_id, emoji_id=str(ord("㊗")), set=add)


def clean(text, width=None):
    return " ".join("".join(ch if ch.isprintable() else " " for ch in str(text)).split())[:width]


def describe(msg):
    who = msg.get("sender") or {}
    name = who.get("card") or who.get("nickname") or msg.get("user_id", "群成员")
    ts = datetime.datetime.fromtimestamp(int(msg.get("time") or 0)).strftime("%H:%M:%S")
    parts = msg.get("message") or msg.get("raw_message") or "[消息]"
    if isinstance(parts, list):
        labels = {"image": "图片", "video": "视频", "record": "语音", "face": "表情",
                  "file": "文件", "reply": "回复", "at": "提及", "forward": "聊天记录"}
        parts = "".join(str((seg.get("data") or {}).get("text", "")) if seg.get("type") == "text"
                        else "[" + labels.get(seg.get("type"), "消息") + "]"
                        for seg in parts if isinstance(seg, dict))
    text = re.sub(r"\[CQ:([a-zA-Z0-9_-]+)[^]]*\]", r"[\1]", str(parts))
    return ts, clean(name, 32), clean(text.replace("\n"," ").replace("\t"," "))


