using System;
using System.Collections.Generic;
using System.IO;
using System.Reflection;
using System.Threading;
using System.Windows.Media.Imaging;
using Dict=System.Collections.Generic.Dictionary<string,object>;

[assembly:AssemblyTitle("贴祝")]
[assembly:AssemblyVersion("2.1.0.0")]
[assembly:AssemblyFileVersion("2.1.0.0")]

internal sealed class Reaction {
    internal readonly string Id, Name, Glyph, Tags, Aliases;
    readonly string asset;
    internal bool QQ {get{return Tags.Contains("Q");}}
    internal bool Trial {get{return Tags.Contains("P");}}
    internal BitmapSource Art;
    bool attempted;
    static readonly Dictionary<string,Reaction> byId=new Dictionary<string,Reaction>();
    internal static readonly List<Reaction> All=Read();
    Reaction(string[] cells) {
        Id=cells[0];Name=cells[1];Tags=cells[2];asset=cells[3];Aliases=cells[4];
        int code=int.Parse(Id);
        Glyph=QQ?"["+Name+"]":Char.ConvertFromUtf32(code);
    }
    static BitmapSource Decode(Stream s) {
        using(s){
            var img=BitmapFrame.Create(s,BitmapCreateOptions.PreservePixelFormat,BitmapCacheOption.OnLoad);
            img.Freeze();return img;
        }
    }
    internal BitmapSource Preview(){
        if(Art!=null||attempted)return Art;
        attempted=true;
        if(!QQ&&asset=="")return null;
        // Use the running user's installed QQ artwork when present. Nothing is exported.
        string root=Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.MyDocuments),
            @"Tencent Files\nt_qq\global\nt_data\Emoji\emoji-resource");
        string rel=QQ?@"sysface_res\static\s"+Id+".png":@"emoji_res\emoji_"+asset.PadLeft(3,'0')+".png";
        try{Art=Decode(File.OpenRead(Path.Combine(root,rel)));}catch(Exception){}
        return Art;
    }
    static List<Reaction> Read(){
        var items=new List<Reaction>();
        var asm=Assembly.GetExecutingAssembly();
        using(var reader=new StreamReader(asm.GetManifestResourceStream("catalog.tsv"))){
            string row;
            while((row=reader.ReadLine())!=null){
                if(row.Length==0)continue;
                var item=new Reaction(row.Split('\t'));
                byId[item.Id]=item;items.Add(item);
            }
        }
        using(var input=new StreamReader(asm.GetManifestResourceStream("Reactions.tsv"))) {
            string line;
            while((line=input.ReadLine())!=null){
                if(line.Length==0)continue;
                var cells=line.Split('\t');
                Reaction item;
                if(byId.TryGetValue(cells[0],out item))item.Art=Decode(new MemoryStream(Convert.FromBase64String(cells[2])));
            }
        }
        byId["128022"].Art=Decode(asm.GetManifestResourceStream("pig.png"));
        return items;
    }
    static bool Allowed(int c){
        return (c>=0 && c<=999) || (c>=0x1f000 && c<=0x1faff) ||
            (c>=0x2300 && c<=0x27ff) || (c>=0x2900 && c<=0x2bff) ||
            (c>=0x2190 && c<=0x21ff) || c==0x3297 || c==0x3299 ||
            c==0x203c || c==0x2049 || c==0x2122 || c==0x2139 || c==0x3030 || c==0x303d;
    }
    internal static Reaction Find(string q){
        if(String.IsNullOrEmpty(q))return null;
        int code;
        if(!Int32.TryParse(q,System.Globalization.NumberStyles.None,System.Globalization.CultureInfo.InvariantCulture,out code)) {
            if(!(q.Length==1&&!Char.IsSurrogate(q[0]))&&!(q.Length==2&&Char.IsSurrogatePair(q,0)))return null;
            code=Char.ConvertToUtf32(q,0);
            if(code<=999)return null;
        }
        string id=code.ToString(System.Globalization.CultureInfo.InvariantCulture);
        Reaction item;
        if(byId.TryGetValue(id,out item))return item;
        if(!Allowed(code))return null;
        item=new Reaction(new[]{id,code<1000?"QQ "+id:"自选",code<1000?"QP":"EP","",""});
        byId[id]=item;
        return item;
    }
    internal static List<Reaction> Results(string tab,string raw){
        string q=raw.Replace("\ufe0f","").Replace("\ufe0e","").Trim();
        if(q=="")return All.FindAll(f=>f.Tags.Contains(tab));
        var filtered=new List<Reaction>();
        var exact=Find(q);
        if(exact!=null)filtered.Add(exact);
        foreach(var f in All)
            if(f!=exact&&(f.Name.IndexOf(q,StringComparison.OrdinalIgnoreCase)>=0||
                f.Aliases.IndexOf(q,StringComparison.OrdinalIgnoreCase)>=0||f.Glyph.Contains(q)||f.Id.StartsWith(q)))filtered.Add(f);
        return filtered;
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
