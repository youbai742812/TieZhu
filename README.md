# 贴祝 ㊗️

QQ 群消息的回应面板里找不到 ㊗️ 了？用这个小窗，给原消息贴回去。

> 群友说「疯狂星期四，V 我 50」。钱可以没有，㊗️ 得给他贴上。

[**下载 TieZhu.exe**](https://github.com/youbai742812/TieZhu/releases/latest/download/TieZhu.exe)　·　[发布页](https://github.com/youbai742812/TieZhu/releases/latest)　·　Windows 10 / 11 x64

![贴祝的小猪](祝宝/jump2.png)

## 怎么用

1. 登录电脑版 QQ，双击 `TieZhu.exe`。不用装 Python。
2. 粘贴群号，按回车。如果弹出选择框，选择本机的 `QQ.exe` 和当前登录的账号。
3. 第一次载入消息需要联网。窗口会提示正在下载什么，准备好后自动继续。连接失败时，重新点「载入消息」即可重试。
4. 在想回应的消息右边点「贴祝」。会给那条消息贴上 ㊗️，不会往群里发一条新消息。点「撤下」可以取消。

想贴猪？点一下左上角的小猪，只有你自己看得见。

## 常用操作

| 想做什么 | 怎么操作 |
| --- | --- |
| 取消以前贴的祝 | 点消息右边的「⋯」，选「取消我之前贴的祝」 |
| 收藏一个群 | 点右上角的星星，右键常用群可以改备注或取消收藏 |
| 搜人或搜消息 | 按 Ctrl + F，搜索已载入的昵称、QQ 号和消息内容 |
| 往前翻 | 点「加载更早的消息」，每次加载 30 条 |
| 刷新、切群 | 按 F5 刷新，按 Ctrl + L 输入新群号 |
| 换账号或 QQ 安装位置 | 先断开，再点左下角「选择账号或 QQ 路径」 |
| 上次没正常退出 | 重新连接时会尝试清理旧会话，也可在程序关闭后运行 `TieZhu.exe --stop` |

## 第一次连接会下载什么

小窗用 Windows 自带的 .NET Framework 和 WPF。EXE 只包含贴祝自己的代码、界面和图片。

- 首次连接会从 [NeroNet 上游发布页](https://github.com/RinkaSK/NeroNet/releases/tag/v2.3.3) 下载 Windows x64 版连接组件。检测到已注册的 64 位 Node.js 24 时直接复用，其他情况下使用上游提供的带 Node.js 的版本。
- 下载的组件独立缓存，之后直接复用。优先放在 `D:\Softwares\Runtimes\TieZhu\<用户 SID>`，D 盘不可用时改放在 `%LOCALAPPDATA%\TieZhu\runtime`。
- 不需要解压旧离线包，也不用自己配置环境。

## 数据和使用范围

- 连接组件在本机运行，接口只监听回环地址。贴祝只请求所选群的近期消息，回应前会核对账号、群号和消息。
- 点「断开并清缓存」、关闭窗口或闲置 3 分钟后，程序会断开并清理本次会话。收藏的群号、备注和 QQ 路径保存在 `%LOCALAPPDATA%\TieZhu`，已下载的组件会保留。请勿分享这些本机目录。
- 这是非官方、免费、非商业的第三方工具，与腾讯和 [NeroNet](https://github.com/RinkaSK/NeroNet) 项目组无隶属关系。QQ 更新可能影响兼容性。请遵守 QQ 使用规则。

## 自己编译

在 Windows 10 / 11 x64 上下载并解压源码，运行 `build.cmd`，会在源码目录生成 `TieZhu.exe`。构建使用系统自带的 C# 编译器，不需要额外安装 SDK。

入口在 `TieZhu.cs`，界面在 `Window.xaml`，下载管理和 QQ 连接分别在 `Components.cs` 和 `QQ.cs`。仓库里保留的早期 Python 代码不参与 EXE 的构建和运行。
