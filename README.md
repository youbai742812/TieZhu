# 贴㊗️ · 安卓 2.1.4 和 Windows 2.1.4

> 疯狂星期四，V 我 50。  
> 五十没有，先 V 你一只 🐔，再送个 ㊗️。

QQ 群消息回应里找不到 ㊗️ 了？现在用电脑或安卓手机就能给原消息贴表情，群里不会多出一条新消息。

**[下载安卓 2.1.4 APK](https://github.com/youbai742812/TieZhu/releases/download/v2.1.4/TieZhu-2.1.4-Android.apk)　·　[下载 Windows 2.1.4 EXE](https://github.com/youbai742812/TieZhu/releases/download/v2.1.4/TieZhu.exe)**　·　[安卓安装说明](https://github.com/youbai742812/TieZhu/blob/main/Android/README.md)　·　[发布说明](https://github.com/youbai742812/TieZhu/releases/tag/v2.1.4)

**B 站作者** [一只鸽_Official](https://space.bilibili.com/45031349)（UID 45031349）　·　[观看贴㊗️ 1.0 视频](https://www.bilibili.com/video/BV1mS2yz6ELF/)　·　[观看贴㊗️ 2.0 视频](https://www.bilibili.com/video/BV1pw2iz6ExH/)

![贴祝的小猪](祝宝/jump2.png)

## 挑一个，贴到原消息下面

原来的 18 款仍在「常用」。新增「动物」「Emoji」「QQ 表情」和跨分类搜索。选好后再点消息，选表情本身不会发送任何内容。

- **想贴整只 🐖？** 点「换表情」，常用第一排里，🐷 猪脸旁边就是「全身猪 · 试贴」。搜 🐷 会一起列出这两只，搜「猪」还能找到 QQ 猪头。想直接选全身猪可以搜 🐖、全身猪或 `128022`。猪脸是 `128055`，QQ 猪头是 `46`。
- 全身猪会单独请求 `128022`。QQ 不接受时不会自动换成猪脸，也不会发图片。模拟群可试贴和撤下，真实群能否贴上、看到什么画风取决于 QQ。
- 搜名称或编号，比如「猪」「128055」「46」。目录外可以直接粘贴一个单码点 Emoji 试贴，暂不拆分肤色、旗帜或多人组合。全身猪和自选项会标明「试贴」。
- 名称与编号取自 QQ 桌面版 9.9.39 的表情目录。目录里也有 QQ 可能不接受的项目，能否回应以真实群消息为准。

- 两端都能先用模拟群聊试贴，不会连接 QQ。真实连接需要首次联网下载组件，以后会复用。
- 进群后点「换表情」。默认是 ㊗️，选好后点消息右侧才会贴。换一个可以在同一条消息下接着贴。
- 再点一次可撤下同款。电脑上还能点消息下方的小图标逐个撤下。两端各自记住上次选择，模拟体验不改变真实设置。
- 目录里的表情已用本地模拟接口测试贴上和撤下。不同 QQ 版本和群的支持情况可能有差异，实际结果以原消息为准。超时后请先查看原群，避免重复操作。

## 安卓手机

**安卓 2.1.4 · GitHub 能打开，NeroNet 还是下不完？** 保留 Termux，覆盖安装新版贴祝，点「重试连接」续传。若反复中断，点「浏览器下载 NeroNet」，把未解压的原包分享给 Termux，保留原文件名，点 **OPEN DIRECTORY**。回到贴祝重试即可。[详细步骤](https://github.com/youbai742812/TieZhu/blob/main/Android/README.md#neronet-下载或解压失败)

**一锁屏就中断？** 在贴祝首页或连接页点「后台省电」，先检查 Termux 的电池设置。iQOO 和 vivo 可以搜「后台耗电管理」，小米和 Redmi 可以找「省电策略」。应用只提供入口，不会替你改设置。若进度显示「已切回 Ubuntu 原软件源」，说明正在换源重试。

**旧版提示「腾讯 Linux QQ 安装失败」、卡在 PRoot 或下载 Ubuntu 组件？** 如果旧任务还在跑，先点「停止并返回」。等它结束后，用上方 APK 覆盖安装贴祝，再打开一次 Termux。回到贴祝往下滑，点「重试连接」。已授权的不用重贴命令，保留原来的 Termux 和数据。

2.1.2 修复了 Ubuntu 安装器找不到本地 Linux QQ 安装包路径的问题。现在能分别看到下载 QQ、准备依赖和安装 QQ 的进度。无需卸载 Termux、开 SSH 或手动安装 QQ。

升级 OpenSSL 时自动保留原配置，避免后台安装等人按回车。PRoot 和 X11 命令优先用清华源，失败后依次尝试北外、中科大和原软件源。仅对本次安装生效。下载超时、其他任务占用、空间不足会分别提示。

1. Android 8 以上的 ARM64 手机直接装 APK，免 Root，不需要电脑。先打开贴祝，点「直接安装 Termux」，已有 Termux 会跳过。
2. 点「复制设置并打开 Termux」，等出现 `$` 后粘贴、回车，回贴祝授权。此设置会允许已获授权的应用在 Termux 执行命令，权限只给信任的应用。
3. 填自己的 QQ 号，点「准备并登录」。首次联网下载 Ubuntu、Linux QQ 和 NeroNet，建议连 Wi-Fi。可选扫码登录或账密登录。只有一部手机就选账密登录，安装 Termux:X11 后在 QQ 自己的窗口中输入密码。若要验证新设备，看页面底部是否有「短信码验证」。
4. 「菜单 → 开启悬浮祝宝」可从 QQ 上方打开小窗。重开后选中原表情，长按消息右侧按钮可以撤下以前的同款。

安卓连接功能仍在试用阶段。尚未用实体手机走完扫码和群回应流程。保持 Termux 在后台运行，登录 Linux QQ 可能让同账号的电脑 QQ 下线。两个版本可以各自独立运行。

[安卓安装和排错说明](https://github.com/youbai742812/TieZhu/releases/download/v2.1.4/Android-Guide.md)　·　[上游手机说明](https://github.com/RinkaSK/NeroNet/blob/main/docs/PROOT.md)

## Windows 10 / 11 x64

2.1.2 优化了点左上角图标后跑出来的三只小猪。现在会提前准备好图片，跑动时只移动图形，减少卡顿。退出旧版后换成新的 TieZhu.exe 即可，收藏和设置会保留。

1. 登录电脑版 QQ，双击 `TieZhu.exe`。不用安装 Python。
2. 粘贴群号，按回车。程序会自动找 QQ，缩到托盘也能识别。只有找不到才会弹窗选路径。多账号时按提示选登录中的账号。首次连接要联网，失败时点「载入消息」重试。
3. 按 Ctrl + E 或点「换表情」，再点消息右边的「贴上」。按 Esc 可收起选择器。

## 常用操作

| 想做什么 | 怎么操作 |
| --- | --- |
| 撤下以前贴的表情 | 选好同款，点消息右边的「⋯」，再选「撤下以前贴的…」 |
| 收藏一个群 | 点右上角的星星，右键常用群可以改备注或取消收藏 |
| 搜人或搜消息 | 按 Ctrl + F，搜索已载入的昵称、QQ 号和消息内容 |
| 往前翻 | 点「加载更早的消息」，每次加载 30 条 |
| 刷新、切群 | 按 F5 刷新，按 Ctrl + L 输入新群号 |
| 换账号或 QQ 安装位置 | 先断开，点左下角「连接设置」重新查找、切换账号或手动指定 QQ.exe |
| 上次没正常退出 | 重新连接时会尝试清理旧会话，也可在程序关闭后运行 `TieZhu.exe --stop` |

优先识别当前 Windows 会话里运行的 QQ，再查 32 位和 64 位安装记录、上次路径及常用安装目录。不会扫描整个硬盘。鼠标停在左下角可以看到识别出的路径。选过路径后如果更换了安装目录，重新打开贴祝或点击「重新自动查找 QQ」即可。

## 第一次连接会下载什么

小窗用 Windows 自带的 .NET Framework 和 WPF。EXE 只包含贴祝自己的代码、界面和图片。

- 首次连接会从 [NeroNet 上游发布页](https://github.com/RinkaSK/NeroNet/releases/tag/v2.3.3) 下载 Windows x64 版连接组件。检测到已注册的 64 位 Node.js 24 时直接复用，其他情况下使用上游提供的带 Node.js 的版本。
- 下载的组件独立缓存，之后直接复用。优先放在 `D:\Softwares\Runtimes\TieZhu\<用户 SID>`，D 盘不可用时改放在 `%LOCALAPPDATA%\TieZhu\runtime`。
- 不需要解压旧离线包，也不用自己配置环境。

## Windows 数据和使用范围

- 连接组件在本机运行，接口只监听回环地址。贴祝只请求所选群的近期消息，回应前会核对账号、群号和消息。
- 点「断开并清缓存」、关闭窗口或闲置 3 分钟后，程序会断开并清理本次会话。收藏的群号、备注、表情偏好和 QQ 路径保存在 `%LOCALAPPDATA%\TieZhu`，已下载的组件会保留。请勿分享这些本机目录。
- 这是非官方、免费、非商业的第三方工具，与腾讯和 [NeroNet](https://github.com/RinkaSK/NeroNet) 项目组无隶属关系。QQ 更新可能影响兼容性。请遵守 QQ 使用规则。

## 自己编译

请先下载 [Windows 2.1.4 源码包](https://github.com/youbai742812/TieZhu/releases/download/v2.1.4/TieZhu-2.1.4-Windows-source.zip)。也可以直接使用仓库根目录的 Windows 代码。在 Windows 10 / 11 x64 上解压源码包，运行 `build.cmd`，会在源码目录生成 `TieZhu.exe`。构建使用系统自带的 C# 编译器，不需要额外安装 SDK。

入口在 `TieZhu.cs`，界面在 `Window.xaml`，下载管理和 QQ 连接分别在 `Components.cs` 和 `QQ.cs`。表情目录在 `catalog.tsv`，不需要 Python。

安卓 2.1.4 的源码和[编译方法](https://github.com/youbai742812/TieZhu/blob/main/Android/README.md)在 `Android/`。也可以直接下载[安卓 2.1.4 源码包](https://github.com/youbai742812/TieZhu/releases/download/v2.1.4/TieZhu-2.1.4-Android-source.zip)。2.1 双端源码包里的安卓代码属于旧版。APK 和 EXE 都不捆绑运行环境。

Windows 优先用 QQ 本地资源展示更多表情，找不到图片时用系统字体或名称。内置常用表情图来自 [Google Noto Emoji](https://github.com/googlefonts/noto-emoji)，依据 [Apache 2.0](Noto-Emoji-LICENSE.txt) 使用。原图按「十进制码点、中文名、Base64 PNG」保存于 Reactions.tsv。表情选择参考 [QQNT-Toolbox](https://github.com/MeiYongAI/QQNT-Toolbox/blob/main/src/reaction-catalog.js)。
