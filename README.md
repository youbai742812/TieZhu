# 贴祝 ㊗️

给 QQ 群消息贴回 ㊗️ 的 Windows 小工具。

> 群友说「疯狂星期四，V 我 50」。钱可以没有，㊗️ 得给他贴上。

![贴祝的小猪](祝宝/jump2.png)

## 直接用

从本仓库的 **Releases** 下载 `贴祝脚本-非官方-Windows-x64.zip`，把整个压缩包解压到自己的文件夹。适用于 Windows 10 / 11 x64，离线包自带运行环境。

1. 登录电脑版 QQ，双击 **启动贴祝.cmd**。
2. 输入群号并回车。第一次打开群聊时，选中本机的 `QQ.exe`。有多个账号时选当前登录的那个。
3. 在想回应的消息旁点 **贴祝**，就会给原消息贴上 ㊗️。刚贴的可以直接点 **撤下**。以前贴过的，点 **… → 取消我之前贴的祝**。

点左上角的小猪试试。只有你自己看得见。

## 常用操作

| 想做什么 | 怎么操作 |
| --- | --- |
| 收藏一个群 | 点右上角星星。右键左边的群名可改备注、取消收藏 |
| 搜人或搜消息 | 按 Ctrl + F。搜索范围是小窗已加载的消息 |
| 往前翻 | 点「加载更早的消息」，每次加载 30 条 |
| 刷新、切群 | F5 刷新，Ctrl + L 切换群聊 |
| 换了 QQ 安装位置 | 退出贴祝，双击「重新选择QQ.cmd」 |
| 上次没正常关闭 | 退出贴祝后运行「停止贴祝.cmd」 |

## 从源码运行

需要 64 位 Python 3.12 或更新的稳定版。开发时用的是 Python 3.14。

从 [NeroNet 官方发布页](https://github.com/RinkaSK/NeroNet/releases/tag/v2.3.3) 下载 `NeroNet-2.3.3-win-x64-with-node.zip`。将完整的同名目录解压到项目根目录，与 `qq_reaction.py` 放在一起。保留原版目录结构和许可文件。

在项目目录用 PowerShell 运行以下命令。

```powershell
python -m venv .venv
.\.venv\Scripts\python.exe -m pip install -r requirements.txt
.\.venv\Scripts\python.exe -B -X utf8 run.pyw
```

需要重新指定 QQ 路径时，在最后一条命令后加 `--choose`。清理异常退出的会话用 `--stop`。仓库中的 `.cmd` 启动器供自带 `runtime` 的离线包使用。

## 数据和依赖

- 打开群聊后，贴祝通过本机的 [NeroNet](https://github.com/RinkaSK/NeroNet) 读取所选群的近期消息。回应前会核对当前账号、目标群和消息。
- 连接只监听本机回环地址。点击「断开并清缓存」或闲置 3 分钟后会断开会话。
- QQ 路径、收藏的群号和备注保存在 `%LOCALAPPDATA%\TieZhu`。不要把这个目录发给别人。
- 这是非官方、免费、非商业的第三方工具，与腾讯及 NeroNet 项目组无隶属关系。QQ 更新后兼容性可能变化。请遵守 QQ 的使用规则。
- 源码仓库不含 QQ 客户端或第三方运行库。离线包附带原版 NeroNet 2.3.3（含 Node.js）、Python 3.14.11、PySide6 Essentials 和 Shiboken6 6.12.1。各组件的许可及版权声明随包保留。
