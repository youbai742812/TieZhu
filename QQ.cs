using System;
using System.Collections.Generic;
using System.IO;
using System.Linq;
using System.Net;
using System.Net.Sockets;
using System.Text;
using System.Text.RegularExpressions;
using System.Threading;
using System.Web.Script.Serialization;
using Dict=System.Collections.Generic.Dictionary<string,object>;

internal class ChatLine {
    internal long Key,Seq,Time;
    internal string Name,Uid,Body;
    internal string Clock {
        get {return new DateTime(1970,1,1,0,0,0,DateTimeKind.Utc).AddSeconds(Time).ToLocalTime().ToString("HH:mm:ss");}
    }
}

internal class LocalQQ {
    internal static string Private=Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.LocalApplicationData),"TieZhu");
    static string Home {get{return Path.Combine(Private,"session-desktop");}}
    static string Marker {get{return Path.Combine(Home,"tiezhu-desktop.session");}}
    internal readonly long Group;
    internal readonly string Account;
    readonly string client,secret;
    readonly Launcher bridge;
    int port;
    bool own,started;
    internal LocalQQ(long group,string account,string qq,Launcher setup) {
        Group=group;Account=account;client=qq;bridge=setup;
        secret=Launcher.Secret();
    }
    static int FreePort() {
        var s=new TcpListener(IPAddress.Loopback,0);
        try{s.Start();return ((IPEndPoint)s.LocalEndpoint).Port;}finally{s.Stop();}
    }
    internal static string Json(object value) {return new JavaScriptSerializer().Serialize(value);}
    static void Make(string name,object data) {
        using(var file=new FileStream(Path.Combine(Home,name),FileMode.CreateNew,FileAccess.Write))
        using(var writer=new StreamWriter(file,new UTF8Encoding(false)))writer.Write(Json(data));
    }
    static void SafeFolder(string path) {
        if((File.GetAttributes(path)&FileAttributes.ReparsePoint)!=0)
            throw new IOException("贴祝的本机目录链接到了别处，已停止操作。");
    }
    static void EnsureHome() {
        SafeFolder(Private); SafeFolder(Home);
        if(!String.Equals(Path.GetFullPath(Home),Path.Combine(Path.GetFullPath(Private),"session-desktop"),StringComparison.OrdinalIgnoreCase)
            || !File.Exists(Marker))throw new IOException("此目录不是贴祝创建的会话，已停止清理。");
    }
    internal static void ClearOld(Launcher engine) {
        try{SafeFolder(Home);} catch(DirectoryNotFoundException){return;}catch(FileNotFoundException){return;}
        EnsureHome();
        engine.Service("stop",Home);
        DeleteHome();
    }
    static void DeleteHome() {
        EnsureHome();
        for(int i=0;;i++) {
            try{Directory.Delete(Home,true);return;}
            catch(IOException){if(i>=4)throw;Thread.Sleep(350);}
            catch(UnauthorizedAccessException){if(i>=4)throw;Thread.Sleep(350);}
        }
    }
    internal virtual void Close() {
        if(!own)return;
        EnsureHome();
        if(started)bridge.Service("stop",Home);
        started=false;DeleteHome();own=false;
    }
    internal virtual void Start(CancellationToken cancel) {
        if(!Regex.IsMatch(Account,@"^[1-9][0-9]{4,10}$")||Group<1000||Group>999999999999L)
            throw new ArgumentException("账号或群号格式有误。");
        bridge.Prepare();
        cancel.ThrowIfCancellationRequested();
        Directory.CreateDirectory(Private); SafeFolder(Private);
        ClearOld(bridge);
        Directory.CreateDirectory(Home); SafeFolder(Home);
        using(File.Open(Marker,FileMode.CreateNew,FileAccess.Write)){}
        own=true;
        Directory.CreateDirectory(Path.Combine(Home,"config"));
        port=FreePort();int web=FreePort();while(port==web)web=FreePort();
        Make("deployment.json",new{schema=1,mode="portable",allowedComputerName=(string)null,
            qqExecutable=client,installRoot=Path.GetDirectoryName(bridge.engine),homeRoot=Private,
            portableData=false,managementHosts=new[]{"127.0.0.1","localhost","::1"}});
        Make("account-binding.json",new{uin=Account,enrolledPid=(int?)null});
        var scope=new{groupIds=new[]{Group}};
        var allow=new{get_login_info=new{@params="none"},get_group_msg_history=scope,get_msg=scope,set_msg_emoji_like=scope};
        var local=new{name="local-zhu",host="127.0.0.1",port=port,path="/",accessToken=secret,
            messageFormat="array",reportSelfMessage=false,enableWebSocket=false,actionPolicy=new{allow=allow}};
        var empty=new string[0];
        Make("config/onebot_"+Account+".json",new{mode="snapshot",networks=new{httpServers=new[]{local},
            httpClients=empty,wsServers=empty,wsClients=empty},
            statusCommand=new{enabled=false,swallow=false,cooldownSeconds=5,trigger="#状态"},notifications=new{channelIds=empty}});
        Make("config/runtime.json",new{webuiHost="127.0.0.1",webuiPort=web,logMaxTotalMb=2,
            logRetainDays=0,logPerUin=false,updateCheck=false});
        cancel.ThrowIfCancellationRequested();
        started=true;bridge.Service("start",Home);
        var end=DateTime.UtcNow.AddSeconds(72);
        do {
            cancel.ThrowIfCancellationRequested();
            string who=null;
            try {who=Me();} catch(WebException) {} catch(IOException) {}
            if(!String.IsNullOrEmpty(who)) {
                if(who!=Account)throw new IOException("QQ 账号对不上，请重新选择。");
                return;
            }
            cancel.WaitHandle.WaitOne(550);
        }while(DateTime.UtcNow<end);
        throw new IOException("没有连上 QQ，请确认已在电脑上登录所选账号。");
    }
    static object Val(Dict d,string key) {
        object v;return d!=null&&d.TryGetValue(key,out v)?v:null;
    }
    static string Text(Dict d,string key,string fallback="") {
        var value=Convert.ToString(Val(d,key));return String.IsNullOrWhiteSpace(value)?fallback:value;
    }
    static long Number(Dict d,string key) {long n;long.TryParse(Text(d,key),out n);return n;}
    internal virtual object Call(string method,object args) {
        var req=(HttpWebRequest)WebRequest.Create("http://127.0.0.1:"+port+"/"+method);
        req.Method="POST";req.ContentType="application/json";req.Proxy=null;
        req.AllowAutoRedirect=false;req.Timeout=method=="get_group_msg_history"?25000:10000;
        req.ReadWriteTimeout=req.Timeout;req.ServicePoint.Expect100Continue=false;
        req.Headers["Authorization"]="Bearer "+secret;
        using(var stream=req.GetRequestStream())
        using(var text=new StreamWriter(stream,new UTF8Encoding(false)))text.Write(Json(args));
        using(var response=req.GetResponse())
        using(var reader=new StreamReader(response.GetResponseStream(),Encoding.UTF8)){
            var ser=new JavaScriptSerializer{MaxJsonLength=16000000};
            var obj=ser.DeserializeObject(reader.ReadToEnd()) as Dict;
            if(Text(obj,"status")!="ok"||Text(obj,"retcode")!="0")
                throw new IOException(method=="get_group_msg_history"?"无法读取该群的消息，请核对账号和群号。":
                    method=="get_msg"?"消息已变化，请刷新。":"QQ 未确认操作，请到群里看一下。");
            return Val(obj,"data");
        }
    }
    string Me(){return Text(Call("get_login_info",new{}) as Dict,"user_id");}
    bool InGroup(Dict d,bool history) {
        return d!=null&&Number(d,"group_id")==Group&&Text(d,"self_id",Account)==Account
          &&Text(d,"message_type",history?"group":"")=="group";
    }
    internal void React(long id,Reaction face,bool add) {
        if(Account!=Me())throw new IOException("登录账号变了，已取消。");
        var target=Call("get_msg",new{message_id=id}) as Dict;
        if(!InGroup(target,false)||id==0||Number(target,"message_id")!=id)
            throw new IOException("这条消息不属于当前群，已取消。");
        Call("set_msg_emoji_like",new{message_id=id,emoji_id=face.Id,set=add});
    }
    static string Clean(string s) {return Regex.Replace(s,@"[\s\p{Cc}]+"," ").Trim();}
    static string Body(Dict d) {
        var parts=Val(d,"message") as object[];
        if(parts==null)return Clean(Regex.Replace(Text(d,"message",Text(d,"raw_message","[消息]")),@"\[CQ:(\w+)[^\]]*\]","[$1]"));
        var s=new StringBuilder();
        foreach(Dict p in parts.OfType<Dict>()) {
            var kind=Text(p,"type");var data=Val(p,"data") as Dict;
            switch(kind) {
                case "text":s.Append(Text(data,"text"));break;
                case "image":s.Append("[图片]");break;
                case "at":s.Append("@"+Text(data,"qq"));break;
                case "record":s.Append("[语音]");break;
                case "face":s.Append("[表情]");break;
                case "reply":s.Append("[回复]");break;
                case "video":s.Append("[视频]");break;
                case "file":s.Append("[文件]");break;
                default:s.Append("[消息]");break;
            }
        }
        return Clean(s.ToString());
    }
    internal virtual List<ChatLine> Read(long before) {
        var q=new Dict{{"group_id",Group},{"count",30}};
        if(before>0){q["message_seq"]=before;q["reverse_order"]=true;}
        var data=Call("get_group_msg_history",q);
        var list=(data as object[])??(Val(data as Dict,"messages") as object[]);
        if(list==null)throw new IOException("QQ 没有返回消息列表。");
        var result=new List<ChatLine>();
        foreach(var d in list.OfType<Dict>()){
            if(!InGroup(d,true)||Number(d,"message_id")==0)continue;
            var sender=Val(d,"sender") as Dict;
            string uid=Text(d,"user_id");
            result.Add(new ChatLine{Key=Number(d,"message_id"),Seq=Number(d,"message_seq"),
                Time=Number(d,"time"),Uid=uid,Name=Clean(Text(sender,"card",Text(sender,"nickname",uid))),Body=Body(d)});
        }
        return result.OrderByDescending(m=>m.Time).ThenByDescending(m=>m.Seq).Take(30).ToList();
    }
}
