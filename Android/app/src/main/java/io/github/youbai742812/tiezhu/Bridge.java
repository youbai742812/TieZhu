package io.github.youbai742812.tiezhu;

import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.*;
import java.util.concurrent.*;

final class Bridge {
    static final String TERM="com.termux", X11="com.termux.x11", PERM=TERM+".permission.RUN_COMMAND";
    static final String X11_PAGE="https://github.com/termux/termux-x11/releases/tag/nightly";
    static final String X11_APK="https://github.com/termux/termux-x11/releases/download/nightly/termux-x11-default-release.apk";
    static final String NERO_NAME="NeroNet-2.3.3-linux-arm64-with-node";
    static final String NERO_URL="https://github.com/RinkaSK/NeroNet/releases/download/v2.3.3/"+NERO_NAME+".tar.gz";
    static final String SETUP="mkdir -p ~/.termux && printf '\\nallow-external-apps=true\\n' >> ~/.termux/termux.properties && termux-reload-settings && echo '贴祝可以启动了，返回贴祝即可'";
    static final String DOWNLOAD="https://f-droid.org/repo/com.termux_1002.apk";
    static final String STORE="https://f-droid.org/packages/com.termux/";
    static final ExecutorService worker=Executors.newSingleThreadExecutor();
    static final ExecutorService probe=Executors.newSingleThreadExecutor();
    static final Set<String> marked=Collections.synchronizedSet(new HashSet<>());
    static final SecureRandom random=new SecureRandom();

    static SharedPreferences prefs(Context c){return c.getSharedPreferences("tiezhu",Context.MODE_PRIVATE);}
    static boolean arm(){return Arrays.asList(Build.SUPPORTED_64_BIT_ABIS).contains("arm64-v8a");}
    static boolean installed(Context c){return installed(c,TERM);}
    static boolean installed(Context c,String pkg){
        try {c.getPackageManager().getPackageInfo(pkg,0);return true;}
        catch(PackageManager.NameNotFoundException e){return false;}
    }
    static boolean supportsCommands(Context c){
        try{return TERM.equals(c.getPackageManager().getPermissionInfo(PERM,0).packageName);}
        catch(PackageManager.NameNotFoundException e){return false;}
    }
    static boolean allowed(Context c){return c.checkSelfPermission(PERM)==PackageManager.PERMISSION_GRANTED;}
    static String hex(int n){
        StringBuilder b=new StringBuilder();
        for(int i=0;i<n;i++)b.append("0123456789abcdef".charAt(random.nextInt(16)));
        return b.toString();
    }
    static String phase(Context c){return prefs(c).getString("phase","stopped");}
    static boolean active(String phase){
        return !phase.equals("stopped") && !phase.startsWith("failed-");
    }
    static OneBot api(Context c){
        SharedPreferences p=prefs(c);
        return new OneBot(p.getString("account",""),p.getInt("port",0),p.getString("key",""));
    }
    static String asset(Context c,String name) throws Exception {
        StringBuilder s=new StringBuilder();
        try(BufferedReader r=new BufferedReader(new InputStreamReader(c.getAssets().open(name),StandardCharsets.UTF_8))){
            String line;while((line=r.readLine())!=null)s.append(line).append('\n');
        }
        return s.toString();
    }
    static void start(Activity a,String user,boolean window) throws Exception {
        if(!user.matches("[1-9][0-9]{4,10}")) throw new IllegalArgumentException("填一下你的 QQ 号");
        SharedPreferences p=prefs(a);
        if(active(phase(a)))return;
        String tag=p.getString("instance","tz"+hex(12));
        String key=p.getString("key",hex(64));
        int port=p.getInt("port",20000+random.nextInt(29000));
        if(!tag.matches("tz[a-f0-9]{12}"))throw new IllegalStateException();
        new OneBot(user,port,key);
        String guest=asset(a,"guest.sh").replace("@@CONFIG@@",asset(a,"configure.js"))
            .replace("@@NERO@@",asset(a,"nero.sh"));
        String script="instance="+tag+"\naccount="+user+"\nport="+port+"\nsecret="+key+"\nwindow="+(window?"1":"0")+"\n"+
            asset(a,"host.sh").replace("@@MIRROR@@",asset(a,"mirror.sh")).replace("@@GUEST@@",guest)
                .replace("@@NERO_NAME@@",NERO_NAME);
        SharedPreferences.Editor edit=p.edit();
        if(!user.equals(p.getString("account",""))){
            edit.remove("group").remove("groupName");
            marked.clear();
        }
        edit.putString("instance",tag).putInt("port",port).putString("key",key)
            .putString("account",user).putString("run",hex(16)).putBoolean("runningWindow",window)
            .putBoolean("mirrorRun",true)
            .putString("phase","launch").putLong("start",System.currentTimeMillis()).apply();
        try{send(a,"launch",script);}
        catch(Exception e){p.edit().putString("phase","failed-termux").apply();throw e;}
    }
    static void status(Context c,boolean stop) {
        SharedPreferences p=prefs(c);
        String tag=p.getString("instance","");
        if(!tag.matches("tz[a-f0-9]{12}"))return;
        String cmd="cd \"$HOME/.local/share/"+tag+"\" 2>/dev/null || { echo absent; exit; }\n"+
            "if read -r pid 2>/dev/null < pid && [[ $pid =~ ^[0-9]+$ ]] && kill -0 \"$pid\" 2>/dev/null; then\n"+
            (stop ? "touch stop; echo stopping\n" :
            "stage=$(cat phase); echo \"$stage\"; if [[ $stage = login ]]; then cat qr 2>/dev/null || :; fi\n")+
            "else\ncase $(cat phase 2>/dev/null) in failed-*) cat phase;; stopped) echo stopped;; *) echo absent;; esac\nfi\n";
        try {send(c,stop?"stop":"poll",cmd);}
        catch(Exception e){TermResult.change(c,allowed(c)?"failed-termux":"failed-permission",null);}
    }
    static void acknowledgeWindow(Context c) {
        if(!prefs(c).getBoolean("runningWindow",false))return;
        String tag=prefs(c).getString("instance","");
        if(!tag.matches("tz[a-f0-9]{12}"))return;
        try{send(c,"connected","cd \"$HOME/.local/share/"+tag+"\" && touch connected\n");}
        catch(RuntimeException ignored){}
    }
    private static void send(Context c,String action,String input) {
        String run=prefs(c).getString("run","");
        Intent callback=new Intent(c,TermResult.class)
            .setData(Uri.parse("tiezhu://private/"+run+"/"+action+"/"+hex(12)));
        int flags=PendingIntent.FLAG_ONE_SHOT;
        if(Build.VERSION.SDK_INT>=31) flags|=PendingIntent.FLAG_MUTABLE;
        PendingIntent result=PendingIntent.getBroadcast(c,0,callback,flags);
        String id=TERM+".RUN_COMMAND";
        Intent i=new Intent(id).setClassName(TERM,"com.termux.app.RunCommandService")
            .putExtra(id+"_PATH","/data/data/com.termux/files/usr/bin/bash")
            .putExtra(id+"_ARGUMENTS",new String[]{"--noprofile","--norc","-s"})
            .putExtra(id+"_WORKDIR","/data/data/com.termux/files/home")
            .putExtra(id+"_BACKGROUND",true).putExtra(id+"_STDIN",input)
            .putExtra(id+"_PENDING_INTENT",result);
        try {
            if(c.startForegroundService(i)==null)throw new IllegalStateException();
        }catch(RuntimeException e){result.cancel();throw e;}
    }
    static String label(String phase) {
        if(phase.matches("(proot|x11)-(tuna|bfsu|ustc|original)(-download)?")){
            String part=phase.startsWith("proot-")?"PRoot":"窗口组件";
            String mirror=phase.contains("-tuna")?"清华源":phase.contains("-bfsu")?"北外源":
                phase.contains("-ustc")?"中科大源":"原软件源";
            return mirror+" · "+(phase.endsWith("-download")?"下载 "+part:"获取 "+part+" 列表");
        }
        switch(phase){
            case "launch":return "正在连接 Termux";
            case "termux":return "正在启动 Termux";
            case "proot-download":return "清华源 · 下载 PRoot";
            case "proot-install":return "正在安装 PRoot";
            case "x11-download":return "清华源 · 下载窗口组件";
            case "x11-install":return "正在安装窗口组件";
            case "base-tuna":return "清华源 · 下载 Ubuntu";
            case "base-bfsu":return "北外源 · 下载 Ubuntu";
            case "base-original":return "已切回 Ubuntu 官网下载";
            case "base-install":return "正在解压 Ubuntu";
            case "ubuntu":return "正在下载并安装 Ubuntu";
            case "ubuntu-repair":return "正在继续配置上次中断的 Ubuntu 组件";
            case "boot":return "正在启动手机里的 Ubuntu";
            case "libs":return "正在安装 QQ 需要的组件";
            case "libs-tuna":return "清华源 · 下载 Ubuntu 组件";
            case "libs-ustc":return "中科大源 · 下载 Ubuntu 组件";
            case "libs-original":return "已切回 Ubuntu 原软件源";
            case "libs-install":return "正在安装 Ubuntu 组件";
            case "qq":return "正在下载并安装腾讯 Linux QQ";
            case "qq-download":return "正在从腾讯下载 Linux QQ";
            case "qq-tuna":return "清华源 · 准备 QQ 依赖";
            case "qq-ustc":return "中科大源 · 准备 QQ 依赖";
            case "qq-original":return "Ubuntu 原软件源 · 准备 QQ 依赖";
            case "qq-install":return "正在安装 Linux QQ";
            case "nero":case "nero-download":return "正在下载 NeroNet";
            case "nero-resume":return "正在恢复上次的 NeroNet 下载";
            case "nero-api":return "换用 GitHub 的备用入口";
            case "nero-import":return "正在读取分享给 Termux 的包";
            case "nero-extract":return "正在解压 NeroNet";
            case "x11":return "正在准备手机登录窗口";
            case "window":return "在这部手机上登录 QQ";
            case "config":return "正在配置本机连接";
            case "start":return "正在启动 QQ";
            case "login":return "等你确认 QQ 登录";
            case "online":return "正在连接登录的账号";
            case "stopping":return "正在停止，当前安装步骤结束后退出";
            case "stopped":return "已停止";
            case "failed-permission":return "Termux 没有放行，请完成上面的设置和授权";
            case "failed-lost":return "Termux 里的任务已结束。先打开一次 Termux，再回贴祝重试";
            case "failed-termux":return "Termux 启动失败。先打开 Termux，完成一次初始化";
            case "failed-pkg-space":return "Termux 报告存储空间不足。腾出手机内部空间，再点「重试连接」";
            case "failed-pkg-lock":return "另一个安装任务正在使用 Termux。等它结束，再点「重试连接」";
            case "failed-pkg-config":return "Termux 正在等待配置确认。请在 Termux 里运行 dpkg --configure -a，保留现有配置后再重试";
            case "failed-pkg-interrupted":return "上次安装中断。请在 Termux 里运行 dpkg --configure -a，按提示完成后再重试";
            case "failed-pkg-deps":return "Termux 中的软件包版本不兼容。请在 Termux 里运行 pkg up，按提示处理后再重试";
            case "failed-pkg-key":return "Termux 无法验证软件源签名。请检查手机日期和 Termux 版本，不要关闭签名验证";
            case "failed-pkg-tls":return "Termux 无法验证下载站证书。请检查手机日期和网络后重试";
            case "failed-pkg-dns":return "手机无法解析下载站域名。请换个网络后重试";
            case "failed-pkg-timeout":return "软件包下载超时。请保持 Termux 运行，换个网络后点「重试连接」";
            case "failed-proot-original":case "failed-proot-original-download":case "failed-proot-download":case "failed-proot-tuna":
                return "PRoot 下载失败。请换个网络后点「重试连接」，不用卸载 Termux";
            case "failed-x11-original":case "failed-x11-original-download":case "failed-x11-download":case "failed-x11-tuna":
                return "窗口组件下载失败。检查手机网络后重试，或改用扫码登录";
            case "failed-proot-install":return "上次 PRoot 没装完。点「重试连接」继续，不用重装 Termux。如果仍然失败，可在 Termux 运行 pkg install proot-distro curl 查看提示";
            case "failed-x11-install":return "窗口组件安装失败。请重试或切换到扫码登录";
            case "failed-base-original":case "failed-base-tuna":case "failed-base-bfsu":
                return "Ubuntu 下载失败。请检查手机网络和可用空间后重试";
            case "failed-base-install":return "Ubuntu 解压失败，请查看手机剩余空间并重试";
            case "failed-ubuntu":return "Ubuntu 安装失败，请检查网络和存储空间";
            case "failed-boot":return "Ubuntu 没有启动，请更新 Termux 里的 proot-distro";
            case "failed-libs":case "failed-libs-tuna":case "failed-libs-ustc":case "failed-libs-original":return "Ubuntu 组件安装失败，请确认能访问 Ubuntu 软件源";
            case "failed-libs-install":return "Ubuntu 组件安装中断。保留 Termux，点「重试连接」继续安装";
            case "failed-qq":return "上次 Linux QQ 没装完。已更新安装方式，点「重试连接」继续";
            case "failed-qq-download":return "腾讯 Linux QQ 下载中断。换个网络再点「重试连接」，无需重装 Termux";
            case "failed-qq-tuna":case "failed-qq-ustc":case "failed-qq-original":return "QQ 已下载，需要的 Ubuntu 软件包还没准备好。请换个网络后重试";
            case "failed-qq-install":return "Linux QQ 已下载，安装中断。点「重试连接」继续。仍失败请反馈「QQ 安装」和贴祝版本";
            case "failed-ubuntu-space":return "安装时手机内部空间不足。腾出空间后点「重试连接」";
            case "failed-ubuntu-lock":return "Ubuntu 正在运行另一个安装任务。等它结束后再点「重试连接」";
            case "failed-ubuntu-interrupted":return "Ubuntu 上次安装中断。点「重试连接」继续配置";
            case "failed-nero":return "上次 NeroNet 没装完。QQ 已安装，点「重试连接」继续。";
            case "failed-nero-download":case "failed-nero-api":case "failed-nero-resume":
                return "NeroNet 下载中断。点「重试连接」续传，或用下面的浏览器下载。";
            case "failed-nero-space":return "手机内部空间不足。腾出空间后重试，保留 Termux 和已下载的包。";
            case "failed-nero-tls":return "下载站的安全连接没能建立。检查手机时间或切换网络，也可用浏览器下载。";
            case "failed-nero-damaged":return "NeroNet 压缩包损坏，已丢弃这份缓存。点「重试连接」重新下载。";
            case "failed-nero-import":case "failed-nero-import-bad":
                return "没能使用分享的文件。请从下方重新下载原包，保留原名再分享给 Termux。";
            case "failed-nero-extract":return "NeroNet 已下载，解压没完成。保留 Termux，点「重试连接」再解压。";
            case "failed-config":return "本机服务配置失败，请重试";
            case "failed-x11":return "登录窗口启动失败。先打开一次 Termux:X11，回到贴祝重试。首次需要访问 Termux 软件源";
            case "failed-xbusy":return "Termux:X11 正在被使用，请先结束原来的桌面会话再重试";
            case "failed-window":return "QQ 登录窗口已关闭或超时，请重试连接";
            case "failed-login":return "登录超时或 QQ 被系统关闭，请重新启动";
            case "failed-start":return "QQ 无法启动，请检查内存或其他正在运行的 QQ 服务";
            default:return "手机服务中断，请重新启动";
        }
    }
}
