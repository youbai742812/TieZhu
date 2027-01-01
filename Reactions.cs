using System;
using System.Collections.Generic;
using System.IO;
using System.Reflection;
using System.Threading;
using System.Windows.Media.Imaging;
using Dict=System.Collections.Generic.Dictionary<string,object>;

[assembly:AssemblyTitle("贴祝")]
[assembly:AssemblyVersion("2.0.0.0")]
[assembly:AssemblyFileVersion("2.0.0.0")]

internal sealed class Reaction {
    internal readonly string Id, Name;
    internal readonly BitmapSource Art;
    // Each entry holds the decimal code point, display name and an original Noto PNG.
    internal static readonly List<Reaction> All=Read();
    Reaction(string[] cells) {
        Id=cells[0];Name=cells[1];
        using(var stream=new MemoryStream(Convert.FromBase64String(cells[2]))) {
            Art=BitmapFrame.Create(stream,BitmapCreateOptions.PreservePixelFormat,BitmapCacheOption.OnLoad);
            Art.Freeze();
        }
    }
    static List<Reaction> Read(){
        var items=new List<Reaction>();
        using(var input=new StreamReader(Assembly.GetExecutingAssembly().GetManifestResourceStream("Reactions.tsv"))) {
            string line;
            while((line=input.ReadLine())!=null)
                if(line.Length>0)items.Add(new Reaction(line.Split('\t')));
        }
        return items;
    }
}

// This account exists only in memory. No connector, saved session or network.
internal sealed class DemoChat:LocalQQ {
    internal DemoChat():base(10001,"10001","",null){}
    internal override void Start(CancellationToken cancel) {}
    internal override void Close() {}
    internal override object Call(string method,object args) {
        if(method=="get_login_info")return new Dict{{"user_id",Account}};
        if(method=="get_msg")return new Dict{{"message_id",args.GetType().GetProperty("message_id").GetValue(args,null)},
            {"message_type","group"},{"group_id",Group}};
        if(method=="set_msg_emoji_like")return new Dict();
        throw new InvalidOperationException("模拟群聊不连接 QQ。");
    }
    internal override List<ChatLine> Read(long before) {
        string[,] demo={{"小林","疯狂星期四，V 我 50"},{"阿圆","我先把 0 转过去了，剩下的 5 你自己想办法"},
          {"老张","四等一，差个辅助"},{"小猪","[图片]"},{"群主","今天才星期三啊"}};
        long now=(long)(DateTime.UtcNow-new DateTime(1970,1,1,0,0,0,DateTimeKind.Utc)).TotalSeconds;
        var list=new List<ChatLine>();
        for(int i=0;i<demo.GetLength(0);i++)
            list.Add(new ChatLine{Key=i+1,Name=demo[i,0],Body=demo[i,1],Time=now-60*i,Uid=(10001+i).ToString()});
        return list;
    }
}
