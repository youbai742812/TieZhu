/* 贴祝 · Windows 10 / 11 x64
 * 编译只用 Windows 系统的 .NET Framework。下载的环境独立保存，不写入发布包。
 */
using System;
using System.Collections.Generic;
using System.Diagnostics;

using System.IO;
using System.IO.Compression;
using System.Net;
using System.Text;
using System.Text.RegularExpressions;
using System.Threading;
using System.Threading.Tasks;

using Microsoft.Win32;

internal sealed class Launcher {
    internal static readonly string AppDir = AppDomain.CurrentDomain.BaseDirectory;
    const string NeroBase = "https://github.com/RinkaSK/NeroNet/releases/download/v2.3.3/";
    const string Nero = "NeroNet-2.3.3-win-x64";
    internal readonly string Cache;
    readonly Action<string> notify;
    readonly CancellationToken token;
    internal string engine, node;
    internal string step = "启动贴祝";
    internal Launcher(string root, Action<string> show, CancellationToken cancel) {
        Cache = Path.GetFullPath(root);
        notify = show;
        token = cancel;
    }
    internal static string DefaultRoot() {
        string user = System.Security.Principal.WindowsIdentity.GetCurrent().User.Value;
        try {
            var drive = new DriveInfo("D");
            if (drive.DriveType == DriveType.Fixed) {
                string path = Path.Combine(@"D:\Softwares\Runtimes\TieZhu", user);
                Directory.CreateDirectory(path);
                return path;
            }
        } catch (IOException) {} catch (UnauthorizedAccessException) {}
        return Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.LocalApplicationData), "TieZhu", "runtime");
    }
    static string FromRegistry(string key, string name) {
        try { return Registry.GetValue(key, name, null) as string; }
        catch (Exception) { return null; }
    }
    static ProcessStartInfo Command(string path, string args) {
        var p = new ProcessStartInfo(path, args) {
            WorkingDirectory=AppDir, UseShellExecute=false, CreateNoWindow=true,
            WindowStyle=ProcessWindowStyle.Hidden
        };
        p.EnvironmentVariables.Remove("NODE_OPTIONS");
        p.EnvironmentVariables.Remove("NODE_PATH");


        return p;
    }
    static string Probe(string path, string args) {
        try {
            if (String.IsNullOrWhiteSpace(path) || !Path.IsPathRooted(path)) return "";
            var opts=Command(path,args);
            opts.RedirectStandardOutput=true;
            opts.RedirectStandardError=true;
            using (var p=Process.Start(opts)) {
                p.BeginErrorReadLine();
                if (!p.WaitForExit(8000)) {
                    try { p.Kill(); } catch (InvalidOperationException) {}
                    return "";
                }
                return p.ExitCode==0 ? p.StandardOutput.ReadToEnd().Trim() : "";
            }
        } catch (Exception) { return ""; }
    }
    static string CompatibleNode() {
        foreach(string h in new[]{"HKEY_CURRENT_USER","HKEY_LOCAL_MACHINE"}) {
            string p=FromRegistry(h+@"\SOFTWARE\Node.js","InstallPath");
            if (String.IsNullOrEmpty(p)) continue;
            p=Path.Combine(p,"node.exe");
            if (Probe(p,"-p \"process.arch+'-'+process.versions.node.split('.')[0]\"")=="x64-24") return p;
        }
        return null;
    }
    void Report(string text) {
        token.ThrowIfCancellationRequested();
        step=text;
        notify(text);
    }
    // 读取上一次安装记录，不扫描解压目录。临时目录只在安装成功之后才会被使用。
    string Installed(string id) {
        try {
            string dir=File.ReadAllText(Path.Combine(Cache,id+".path")).Trim();
            if (Regex.IsMatch(dir,"^"+Regex.Escape(id)+"-[a-f0-9]{32}$"))
                return Path.Combine(Cache,dir);
        } catch (FileNotFoundException) {} catch (DirectoryNotFoundException) {}
        return null;
    }
    internal static void Download(string url,string dest,CancellationToken ct) {
        var req=(HttpWebRequest)WebRequest.Create(url);
        req.UserAgent="TieZhu/Windows";
        req.Timeout=50000;
        req.ReadWriteTimeout=60000;
        using (ct.Register(req.Abort))
        using (var r=(HttpWebResponse)req.GetResponse()) {
            if(r.ResponseUri.Scheme!=Uri.UriSchemeHttps) throw new IOException("下载地址必须使用 HTTPS。");
            using (var input=r.GetResponseStream())
            using (var output=new FileStream(dest,FileMode.Create,FileAccess.Write,FileShare.None))
                input.CopyTo(output);
        }
    }
    void Tidy(string path) {
        try {
            if(Path.GetDirectoryName(Path.GetFullPath(path))!=Cache ||
                !Path.GetFileName(path).StartsWith("setup-",StringComparison.Ordinal)) return;
            if ((File.GetAttributes(path)&FileAttributes.ReparsePoint)==0) Directory.Delete(path,true);
        } catch(IOException) {} catch(UnauthorizedAccessException) {}
    }
    internal void Prepare() {
        Directory.CreateDirectory(Cache);
        ServicePointManager.SecurityProtocol=SecurityProtocolType.Tls12;
        string withNode=Nero+"-with-node";
        string home=Installed(withNode);
        string name=withNode;
        if (home==null) {
            node=CompatibleNode();
            if (node!=null) { name=Nero; home=Installed(name); }
        }
        if(home==null) {
            string tag=Guid.NewGuid().ToString("N");
            string stage=Path.Combine(Cache,"setup-"+tag);
            string folder=name+"-"+tag;
            home=Path.Combine(Cache,folder);
            Directory.CreateDirectory(stage);
            try {
                string data=Path.Combine(stage,"data"), zip=Path.Combine(stage,"package.zip");
                Report(node==null?"首次连接，正在从 GitHub 下载 NeroNet 和 Node.js…":"已找到 Node.js 24，正在从 GitHub 下载 NeroNet…");
                try { Download(NeroBase+name+".zip",zip,token); }
                catch(WebException) { token.ThrowIfCancellationRequested();throw new IOException("连不上 GitHub。请检查网络，再点「载入消息」重试。"); }
                Report("正在解压连接组件…");
                ZipFile.ExtractToDirectory(zip,data);
                token.ThrowIfCancellationRequested();
                Directory.Move(data,home);
                File.WriteAllText(Path.Combine(Cache,name+".path"),folder);
            } finally { Tidy(stage); }
        }
        engine=Path.Combine(home,name);
        node=node??Path.Combine(engine,"node.exe");
        Report("正在连接本机 QQ…");
    }
    internal static string Secret() {
        var b=new byte[32];
        using(var rng=System.Security.Cryptography.RandomNumberGenerator.Create())rng.GetBytes(b);
        return Convert.ToBase64String(b).TrimEnd('=').Replace('/','_').Replace('+','-');
    }
    internal void Service(string action,string session) {
        string options="\""+Path.Combine(engine,"app","index.mjs")+"\" "+action+" --home \""+session+"\"";
        if(action=="start") options+=" --profile \""+Path.Combine(session,"deployment.json")+"\" --wait 12";
        var psi=Command(node,options);
        psi.WorkingDirectory=engine;
        var remove=new List<string>();
        foreach (string k in psi.EnvironmentVariables.Keys)
            if(k.StartsWith("NERONET_",StringComparison.OrdinalIgnoreCase)) remove.Add(k);
        foreach(string k in remove) psi.EnvironmentVariables.Remove(k);
        psi.EnvironmentVariables["NERONET_UPDATE_CHECK"]="0";
        psi.EnvironmentVariables["NERONET_LOG_LEVEL"]="error";
        if(action=="start") psi.EnvironmentVariables["NERONET_WEBUI_BOOTSTRAP_PASSWORD"]=Secret();
        psi.RedirectStandardOutput=true;
        psi.RedirectStandardError=true;
        using(var p=Process.Start(psi)) {
            var a=p.StandardOutput.ReadToEndAsync();
            var b=p.StandardError.ReadToEndAsync();
            if(!p.WaitForExit(65000)) {
                try{p.Kill();}catch(InvalidOperationException){}
                throw new TimeoutException("连接组件没有及时响应。");
            }
            if(p.ExitCode!=0) {
                var code=Regex.Match(a.Result+b.Result,@"\bNERONET_[A-Z0-9_]+\b|EADDRINUSE|EPERM|EACCES").Value;
                string detail=a.Result+" "+b.Result;
                if(action=="stop")throw new IOException("本地连接未确认关闭，请点「断开并清缓存」重试。"+code);
                if(code=="NERONET_DEPLOYMENT_PATH_OUTSIDE_ROOT"||detail.Contains("installRoot"))
                    throw new IOException("NeroNet 的安装位置和连接配置不一致。请恢复原组件目录，不要用目录链接。");
                if(code=="EADDRINUSE")throw new IOException("本机连接端口正被占用，请重新载入。");
                if(code=="EPERM"||code=="EACCES")throw new IOException("系统拒绝访问连接组件，请检查本机目录的读写权限。");
                throw new IOException("连接组件启动失败。请先打开电脑 QQ，再点「连接设置」重新查找。"+code);
            }
        }
    }
}
