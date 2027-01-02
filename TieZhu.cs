using System;
using System.Collections.Generic;
using System.Diagnostics;
using System.IO;
using System.Linq;
using System.Reflection;
using System.Text;
using System.Text.RegularExpressions;
using System.Threading;
using System.Threading.Tasks;
using System.Web.Script.Serialization;
using System.Windows;
using System.Windows.Controls;
using System.Windows.Input;
using System.Windows.Markup;
using System.Windows.Media;
using System.Windows.Media.Imaging;
using System.Windows.Threading;
using Microsoft.Win32;

internal sealed class TieZhu {
    internal readonly Window win;
    readonly TextBox group,search;
    readonly StackPanel rows,pins;
    readonly ScrollViewer feed;
    readonly Dictionary<string,string> fav;
    readonly Dictionary<string,BitmapSource> art=new Dictionary<string,BitmapSource>();
    readonly List<ChatLine> list=new List<ChatLine>();
    readonly Dictionary<long,HashSet<Reaction>> given=new Dictionary<long,HashSet<Reaction>>();
    Reaction face=Reaction.All[0];
    readonly string faceFile=Path.Combine(LocalQQ.Private,"selected-face.txt");
    readonly DispatcherTimer clock=new DispatcherTimer{Interval=TimeSpan.FromSeconds(1)};
    readonly CancellationTokenSource cancel=new CancellationTokenSource();
    readonly Canvas fun;
    readonly System.Windows.Shapes.Rectangle[] pigs=new System.Windows.Shapes.Rectangle[3];
    readonly TranslateTransform[] positions=new TranslateTransform[3];
    readonly Task<ImageBrush[]> jumpFrames;
    ImageBrush[] frames;
    bool playing;
    int playId;
    TimeSpan? firstDraw,lastDraw;
    readonly string pinFile=Path.Combine(LocalQQ.Private,"starred-groups.json");
    readonly string qqFile=Path.Combine(LocalQQ.Private,"qq-path.txt");
    internal Func<long,LocalQQ> factory = null;
    internal LocalQQ current;
    internal bool pending;
    bool closing,done,end,allowClose;
    string account="",qq="";
    bool pickedQQ;
    DateTime last=DateTime.UtcNow,lastRefresh=DateTime.MinValue,press=DateTime.MinValue;
    long lastKey;
    Reaction lastFace;
    static Brush ColorOf(string hex) {return (Brush)new BrushConverter().ConvertFromString(hex);}
    internal T Get<T>(string id) where T:class {return (T)win.FindName(id);}
    Button B(string id){return Get<Button>(id);}
    TextBlock L(string id){return Get<TextBlock>(id);}
    void Show(string id,bool visible){Get<UIElement>(id).Visibility=visible?Visibility.Visible:Visibility.Collapsed;}
    static Stream Resource(string name){return Assembly.GetExecutingAssembly().GetManifestResourceStream(name);}
    BitmapSource Pic(string name) {
        if(!art.ContainsKey(name))
            using(var s=Resource(name)){
                var img=BitmapFrame.Create(s,BitmapCreateOptions.PreservePixelFormat,BitmapCacheOption.OnLoad);
                img.Freeze();art[name]=img;
            }
        return art[name];
    }
    static TextBlock Label(string text,double size,string color,bool strong=false){
        return new TextBlock{Text=text,FontSize=size,Foreground=ColorOf(color),FontWeight=strong?FontWeights.SemiBold:FontWeights.Normal,TextTrimming=TextTrimming.CharacterEllipsis,VerticalAlignment=VerticalAlignment.Center};
    }
    void Notice(string msg,bool error=false) { L("Hint").Foreground=ColorOf(error?"#BB254C":"#145AFF"); L("Hint").Text=msg;}
    static void MenuItemFor(ContextMenu m,string title,Action act) {
        var item=new MenuItem{Header=title};item.Click+=(s,e)=>act();m.Items.Add(item);
    }
    static string ReadText(string file){try{return File.ReadAllText(file).Trim();}catch(IOException){return "";}catch(UnauthorizedAccessException){return "";}}
    internal TieZhu() {
        using(var input=Resource("Window.xaml"))win=(Window)XamlReader.Load(input);
        win.Width=Math.Min(win.Width,SystemParameters.WorkArea.Width-16);
        win.Height=Math.Min(win.Height,SystemParameters.WorkArea.Height-16);
        using(var ico=System.Drawing.Icon.ExtractAssociatedIcon(Assembly.GetExecutingAssembly().Location))
            win.Icon=System.Windows.Interop.Imaging.CreateBitmapSourceFromHIcon(ico.Handle,Int32Rect.Empty,BitmapSizeOptions.FromEmptyOptions());
        Get<Image>("Pig").Source=Pic("jump2.png");Get<Image>("Pod").Source=Pic("pod.png");
        fun=Get<Canvas>("Fun");
        jumpFrames=Task.Run((Func<ImageBrush[]>)LoadJumps);
        for(int j=0;j<pigs.Length;j++){
            positions[j]=new TranslateTransform();
            pigs[j]=new System.Windows.Shapes.Rectangle{Width=76+j*10,Height=76+j*10,
                RenderTransform=positions[j],Visibility=Visibility.Hidden};
            fun.Children.Add(pigs[j]);
        }
        var waves=Get<Canvas>("Waves");
        for(int i=0;i<10;i++){
            var wave=new System.Windows.Shapes.Polyline{Stroke=ColorOf(i<5?"#556899FF":"#443FAAFF"),StrokeThickness=.65};
            for(int x=0;x<=650;x+=2)wave.Points.Add(new Point(x,152+Math.Sin(x/84.0+i*.164)*(21+i*.65)+Math.Sin(x/43.0)*7));
            waves.Children.Add(wave);
        }
        group=Get<TextBox>("Group");search=Get<TextBox>("Search");
        feed=Get<ScrollViewer>("Feed");rows=Get<StackPanel>("Rows");pins=Get<StackPanel>("Pins");
        try{fav=new JavaScriptSerializer().Deserialize<Dictionary<string,string>>(ReadText(pinFile));}catch(Exception){}
        if(fav==null)fav=new Dictionary<string,string>();
        qq=QQPath.Detect(ReadText(qqFile));
        DescribeQQ();
        B("Brand").Click+=(s,e)=>Play();Get<Image>("Pod").MouseLeftButtonDown+=(s,e)=>Play();
        group.TextChanged+=(s,e)=>Show("Example",group.Text=="");
        group.KeyDown+=(s,e)=>{if(e.Key==Key.Enter){e.Handled=true;Go();}};
        search.TextChanged+=(s,e)=>{Show("SearchHint",search.Text=="");Render();feed.ScrollToTop();};
        B("Clear").Click+=(s,e)=>{search.Clear();search.Focus();};
        face=SavedFace();
        B("Trial").Click+=async(s,e)=>{if(current==null)await Load(10001,false,false,true);};
        B("ChooseFace").Click+=(s,e)=>ToggleFaces();
        B("HideFace").Click+=(s,e)=>HideFaces();
        var fq=Get<TextBox>("FaceQuery");
        fq.TextChanged+=(s,e)=>{if(Get<Border>("Palette").Visibility==Visibility.Visible)DrawFaces();};
        B("ClearFace").Click+=(s,e)=>{fq.Clear();fq.Focus();};
        foreach(string tab in new[]{"C","A","E","Q"}){
            B("Tab"+tab).Click+=(s,e)=>{
                category=tab;
                if(fq.Text.Length==0)DrawFaces();else fq.Clear();
            };
        }
        Get<ScrollViewer>("Feed").PreviewMouseDown+=(s,e)=>{
            if(Get<Border>("Palette").IsVisible){HideFaces();e.Handled=true;}
        };
        search.GotKeyboardFocus+=(s,e)=>HideFaces();
        SyncPicker();
        B("Open").Click+=(s,e)=>Home();
        B("Go").Click+=(s,e)=>Go();
        B("Return").Click+=(s,e)=>Chat();
        B("Refresh").Click+=(s,e)=>Reload();
        B("Older").Click+=async(s,e)=>{if(current!=null)await Load(current.Group,true,false);};
        B("Star").Click+=(s,e)=>{if(current!=null)Pin(current.Group,false);};
        var settings=new ContextMenu();
        MenuItemFor(settings,"重新自动查找 QQ",()=>{
            if(pending||current!=null)return;
            pickedQQ=false;
            qq=QQPath.Detect("");
            DescribeQQ();
            if(qq=="")Notice("没找到 QQ，请先打开电脑版 QQ，或手动指定 QQ.exe。",true);
            else {SaveQQ();Notice("已找到 "+qq);}
        });
        MenuItemFor(settings,"切换 QQ 账号",()=>Choose(true));
        MenuItemFor(settings,"手动指定 QQ.exe",()=>Choose(false,true));
        B("Settings").ContextMenu=settings;
        B("Settings").Click+=(s,e)=>{
            if(!pending&&current==null){settings.PlacementTarget=B("Settings");settings.IsOpen=true;}
        };
        B("Disconnect").Click+=async(s,e)=>await Disconnect();
        win.PreviewMouseDown+=(s,e)=>last=DateTime.UtcNow;win.PreviewMouseWheel+=(s,e)=>last=DateTime.UtcNow;
        win.PreviewKeyDown+=(s,e)=>{
            last=DateTime.UtcNow;if(pending)return;
            if(e.Key==Key.Escape&&Get<Border>("Palette").IsVisible){HideFaces();e.Handled=true;return;}
            if(Keyboard.Modifiers==ModifierKeys.Control&&e.Key==Key.E&&Get<Grid>("Chat").IsVisible){ToggleFaces();e.Handled=true;return;}
            if(e.Key==Key.F5){e.Handled=true;Reload();}
            if(Keyboard.Modifiers==ModifierKeys.Control&&e.Key==Key.L){Home();e.Handled=true;}
            if(Keyboard.Modifiers==ModifierKeys.Control&&e.Key==Key.F&&current!=null){Chat();search.Focus();search.SelectAll();e.Handled=true;}
        };
        clock.Tick+=async (s,e)=>{
            if(pending||closing||current==null)return;
            var now=DateTime.UtcNow;
            if((now-last).TotalSeconds>=180) {await Disconnect();return;}
            if(!Get<Border>("Palette").IsVisible&&Get<CheckBox>("Auto").IsChecked==true&&(now-lastRefresh).TotalSeconds>=15
              &&Get<Grid>("Chat").IsVisible&&!feed.IsMouseOver&&feed.VerticalOffset<1&&win.IsEnabled)
                await Load(current.Group,false,true);
        };
        win.Closing+=(s,e)=>{
            StopPigs();
            if(allowClose)return;
            if(!pending&&current==null){clock.Stop();return;}
            e.Cancel=true;
            if(closing)return;
            closing=true;cancel.Cancel();Notice("正在断开并关闭…");
            if(!pending)win.Dispatcher.BeginInvoke(new Action(async()=>await Disconnect()));
        };
        win.Loaded+=(s,e)=>{group.Focus();clock.Start();};
        FillPins();Enabled();
    }
    // Decode once off the UI thread. Only frozen brushes cross dispatchers.
    static ImageBrush[] LoadJumps(){
        var result=new ImageBrush[12];
        for(int i=0;i<result.Length;i++){
            using(var stream=Resource("jump"+i+".png")){
                var bitmap=BitmapFrame.Create(stream,BitmapCreateOptions.PreservePixelFormat,BitmapCacheOption.OnLoad);
                bitmap.Freeze();
                var brush=new ImageBrush(bitmap){Stretch=Stretch.Uniform};
                brush.Freeze();result[i]=brush;
            }
        }
        return result;
    }
    async void Play(){
        if(closing)return;
        int request=++playId;
        try{frames=await jumpFrames;}
        catch(Exception){return;}
        if(closing||request!=playId)return;
        firstDraw=lastDraw=null;
        if(!playing){CompositionTarget.Rendering+=Animate;playing=true;}
    }
    void StopPigs(){
        ++playId;
        if(playing){CompositionTarget.Rendering-=Animate;playing=false;}
        foreach(var pig in pigs)pig.Visibility=Visibility.Hidden;
    }
    void Animate(object sender,EventArgs args){
        var now=((RenderingEventArgs)args).RenderingTime;
        if(!playing||now==lastDraw)return;
        if(!firstDraw.HasValue)firstDraw=now;
        lastDraw=now;
        DrawPigs((now-firstDraw.Value).TotalSeconds);
    }
    void DrawPigs(double t){
        if(t>=3.15){StopPigs();return;}
        for(int j=0;j<pigs.Length;j++){
            var pig=pigs[j];double u=(t-.19*j)/2.55;
            if(u<0||u>=1){pig.Visibility=Visibility.Hidden;continue;}
            var frame=frames[((int)(t*18)+j*3)%frames.Length];
            if(pig.Fill!=frame)pig.Fill=frame;
            // Translation does not invalidate the layout of the chat window.
            positions[j].X=-106+u*(fun.ActualWidth+220);
            positions[j].Y=fun.ActualHeight-147-j*69-72*Math.Abs(Math.Sin(4*Math.PI*u));
            pig.Visibility=Visibility.Visible;
        }
    }
    void Enabled() {
        foreach(string k in new[]{"Trial","ChooseFace","Palette","Open","Go","Group","Return","Pins","Star","Refresh","Older","Rows","Auto","Settings"})
            Get<UIElement>(k).IsEnabled=!pending;
        B("Settings").IsEnabled=!pending&&current==null;
        B("Disconnect").IsEnabled=!pending&&(current!=null||done);
        Get<ProgressBar>("Busy").Visibility=pending?Visibility.Visible:Visibility.Hidden;
        B("Return").Visibility=current!=null?Visibility.Visible:Visibility.Hidden;
        Show("Trial",current==null);
        B("Disconnect").Content=current is DemoChat?"退出模拟体验":"断开并清缓存";
        L("Status").Text=current is DemoChat?"模拟体验  ·  不连接 QQ":current==null?"○  当前未连接":"●  QQ  尾号 "+current.Account.Substring(current.Account.Length-4);
    }
    void Home() {
        if(pending)return;
        HideFaces();Show("Home",true);Show("Chat",false);Notice("");group.Focus();group.SelectAll();Enabled();
    }
    void Chat() {
        if(current==null)return;
        string id=current.Group.ToString();
        Show("Home",false);Show("Chat",true);
        Show("Star",!(current is DemoChat));
        Show("Auto",!(current is DemoChat));
        L("Caption").Text=current is DemoChat?"周四吃什么":fav.ContainsKey(id)?fav[id]:"群聊 "+id;
        L("Subtitle").Text=current is DemoChat?"模拟群聊   ·   不会发送到 QQ":"群号 "+id+"   ·   最新消息在上方";
        B("Star").Content=fav.ContainsKey(id)?"★ 已收藏":"☆ 收藏";
    }
    string Prompt(string title,string label,string value,string[] options=null) {
        var d=new Window{Title=title,Owner=win,Width=388,Height=214,ResizeMode=ResizeMode.NoResize,ShowInTaskbar=false,
            FontFamily=win.FontFamily,FontSize=14,WindowStartupLocation=WindowStartupLocation.CenterOwner,Background=Brushes.White};
        var panel=new StackPanel{Margin=new Thickness(22,18,22,12)};
        d.Content=panel;panel.Children.Add(Label(label,14,"#203052",true));
        var box=new ComboBox{IsEditable=true,Text=value,ItemsSource=options,IsTextSearchEnabled=false,
           Height=34,VerticalContentAlignment=VerticalAlignment.Center,Margin=new Thickness(0,12,0,16)};
        panel.Children.Add(box);
        var actions=new StackPanel{Orientation=Orientation.Horizontal,HorizontalAlignment=HorizontalAlignment.Right};
        var ok=new Button{Content="确定",IsDefault=true,Width=86,Style=(Style)win.FindResource("Primary")};
        ok.Click+=(s,e)=>d.DialogResult=true;
        actions.Children.Add(new Button{Content="取消",IsCancel=true,Width=78,Margin=new Thickness(0,0,9,0),Style=(Style)win.FindResource(typeof(Button))});
        actions.Children.Add(ok);panel.Children.Add(actions);
        d.Loaded+=(s,e)=>box.Focus();return d.ShowDialog()==true?box.Text.Trim():null;
    }
    void DescribeQQ(){
        var control=B("Settings");
        control.Content=qq==""?"自动查找 QQ / 设置 ▾":pickedQQ?"已指定 QQ · 连接设置 ▾":"已找到 QQ · 连接设置 ▾";
        control.ToolTip=qq==""?"登录 QQ 后，载入消息时会再次查找":qq;
    }
    void SaveQQ(){
        try{Directory.CreateDirectory(LocalQQ.Private);File.WriteAllText(qqFile,qq,new UTF8Encoding(false));}
        catch(IOException){}catch(UnauthorizedAccessException){}
    }
    bool Choose(bool change,bool manual=false) {
        if(factory!=null)return true;
        if(!pickedQQ||QQPath.Candidate(qq)==""){
            pickedQQ=false;qq=QQPath.Detect(qq);DescribeQQ();
        }
        string path=qq;
        if(manual||String.IsNullOrEmpty(path)){
            var picker=new OpenFileDialog{Title="请选择你安装的电脑版 QQ.exe",Filter="QQ (QQ.exe)|QQ.exe",FileName="QQ.exe"};
            if(!String.IsNullOrEmpty(path))picker.InitialDirectory=Path.GetDirectoryName(path);
            if(picker.ShowDialog(win)!=true)return false;
            path=picker.FileName;
            qq=path;pickedQQ=true;SaveQQ();DescribeQQ();
            if(manual)return true;
        }
        if(!String.Equals(Path.GetFileName(path),"QQ.exe",StringComparison.OrdinalIgnoreCase)){
            Notice("请选择安装目录里的 QQ.exe。",true);return false;
        }
        string id=account;
        if(change||String.IsNullOrEmpty(id)){
            var choices=new List<string>();
            try {
                var docs=Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.MyDocuments),"Tencent Files");
                foreach(var folder in Directory.EnumerateDirectories(docs)){
                    string n=Path.GetFileName(folder);if(Regex.IsMatch(n,@"^[1-9]\d{4,10}$"))choices.Add(n);
                }
            } catch(IOException){}catch(UnauthorizedAccessException){}
            if(!change&&choices.Count==1)id=choices[0];
            else id=Prompt("选择 QQ 账号","填写或选择当前已登录的 QQ 号",id,choices.ToArray());
            if(id==null)return false;
            if(!Regex.IsMatch(id,@"^[1-9][0-9]{4,10}$")){Notice("请填写登录中的数字 QQ 号。",true);return false;}
        }
        qq=path;account=id;SaveQQ();DescribeQQ();
        return true;
    }
    void FillPins() {
        pins.Children.Clear();
        foreach(var kv in fav){
            long no;if(!long.TryParse(kv.Key,out no)||no<1000||no>999999999999L)continue;
            var wrap=new DockPanel();
            string name=String.IsNullOrEmpty(kv.Value)?kv.Key:kv.Value;
            var initial=Label(System.Globalization.StringInfo.GetNextTextElement(name),16,"White",true);
            initial.HorizontalAlignment=HorizontalAlignment.Center;
            wrap.Children.Add(new Border{CornerRadius=new CornerRadius(10),Background=ColorOf("#145AFF"),Height=36,Width=36,Child=initial,Margin=new Thickness(0,0,9,0)});
            var info=new StackPanel{VerticalAlignment=VerticalAlignment.Center};
            info.Children.Add(Label(name,14,"#122241",true));info.Children.Add(Label(kv.Key,11,"#61718B"));wrap.Children.Add(info);
            var b=new Button{Content=wrap,HorizontalContentAlignment=HorizontalAlignment.Stretch,MinHeight=53,Margin=new Thickness(0,1,2,4),
                Background=current!=null&&current.Group==no?Brushes.White:Brushes.Transparent,ToolTip="右键修改备注或取消收藏"};
            b.Click+=async(s,e)=>await Load(no,false,false);
            var menu=new ContextMenu();MenuItemFor(menu,"修改备注",()=>Pin(no,false));MenuItemFor(menu,"取消收藏",()=>Pin(no,true));b.ContextMenu=menu;
            pins.Children.Add(b);
        }
        if(pins.Children.Count==0){
            var hint=Label("群聊打开后，点右上角的\n☆ 加入常用群。",13,"#61718B");
            hint.Margin=new Thickness(10,6,0,0);pins.Children.Add(hint);
        }
    }
    void Pin(long id,bool remove){
        if(pending)return;
        string key=id.ToString();
        if(remove)fav.Remove(key);
        else {
            string val=Prompt("常用群","给群起个只有自己能看到的备注",fav.ContainsKey(key)?fav[key]:"");
            if(val==null)return;
            if(val.Length>24){Notice("备注请控制在 24 个字以内。",true);return;}
            fav[key]=val==""?key:val;
        }
        try{Directory.CreateDirectory(LocalQQ.Private);File.WriteAllText(pinFile,LocalQQ.Json(fav),new UTF8Encoding(false));}
        catch(Exception){Notice("本机无法保存收藏。",true);}
        FillPins();if(Get<Grid>("Chat").IsVisible)Chat();
    }
    void Go() {
        var m=Regex.Match(group.Text.Trim(),@"^(?:QQ群号|群号|QQ群)?[\s:：]*([1-9][0-9]{3,11})$",RegexOptions.IgnoreCase);
        if(!m.Success){Notice("请粘贴数字群号，可以在 QQ 群聊设置里复制。",true);return;}
        OpenGroup(long.Parse(m.Groups[1].Value));
    }
    async void OpenGroup(long no){await Load(no,false,false);}
    void Reload(){if(current!=null)OpenGroup(current.Group);}
    bool Begin(string text){
        if(pending||closing)return false;pending=true;Notice(text);Enabled();return true;
    }
    void End(bool automatic=false) {
        pending=false;Enabled();if(!automatic)last=DateTime.UtcNow;
        if(closing)win.Dispatcher.BeginInvoke(new Action(async()=>await Disconnect()));
    }
    void Wipe(){list.Clear();given.Clear();rows.Children.Clear();search.Clear();Get<CheckBox>("Auto").IsChecked=false;end=false;lastKey=0;}
    internal async Task Load(long no,bool more,bool automatic,bool demo=false) {
        if(pending||closing||no<1000||no>999999999999L)return;
        bool change=current==null||current.Group!=no||(!demo && current is DemoChat && !Get<Grid>("Chat").IsVisible);
        if(!automatic)HideFaces();
        if(change&&!demo&&!Choose(false))return;
        if(!Begin(change?"正在连接本机 QQ…":more?"正在加载更早的消息…":"正在刷新…"))return;
        Exception failure=null;
        try {
          try {
            if(change) {
                if(current!=null){await Task.Run(()=>current.Close());current=null;}
                Wipe(); Show("Home",true);Show("Chat",false);group.Text=no.ToString();
                face=demo?Reaction.All[0]:SavedFace();
                SyncPicker();
                LocalQQ opening=demo?new DemoChat():factory!=null?factory(no):new LocalQQ(no,account,qq,
                    new Launcher(Launcher.DefaultRoot(),msg=>win.Dispatcher.Invoke(()=>Notice(msg)),cancel.Token));
                current=opening;
                await Task.Run(()=>opening.Start(cancel.Token));
            }
            var old=feed.VerticalOffset;
            long seq=more?list.Where(x=>x.Seq>0).Select(x=>x.Seq).DefaultIfEmpty(0).Min():0;
            var fresh=await Task.Run(()=>current.Read(seq));
            if(closing)return;
            if(more)end=fresh.All(x=>list.Any(y=>x.Key==y.Key));else if(!automatic)end=false;
            var all=fresh.Concat(list).GroupBy(m=>m.Key).Select(g=>g.First()).OrderByDescending(m=>m.Time).ThenByDescending(m=>m.Seq).Take(300).ToList();
            list.Clear();list.AddRange(all);foreach(var id in given.Keys.Where(k=>!all.Any(x=>x.Key==k)).ToList())given.Remove(id);
            if(!automatic){Chat();FillPins();group.Clear();}
            Render();feed.ScrollToVerticalOffset(more?old:0);Notice("");
          } catch(Exception err) {failure=err;}
          if(failure!=null) {
            Get<CheckBox>("Auto").IsChecked=false;
            if(change&&current!=null) {
                try{await Task.Run(()=>current.Close());current=null;}catch(Exception){done=true;}
                account="";FillPins();
            }
            if(!closing)Notice(failure.Message,true);
          }
        } finally {lastRefresh=DateTime.UtcNow;End(automatic);}
    }
    Reaction SavedFace(){
        string id=ReadText(faceFile);
        return Reaction.Find(id)??Reaction.All[0];
    }
    static FrameworkElement Icon(Reaction item,int size){
        var source=item.Preview();
        if(source==null){
            var t=Label(item.QQ?item.Name:item.Glyph,item.QQ?11:size*.86,"#17305F",true);
            if(!item.QQ)t.FontFamily=new FontFamily("Segoe UI Emoji");
            t.TextAlignment=TextAlignment.Center;t.VerticalAlignment=VerticalAlignment.Center;
            t.MaxWidth=item.QQ?59:size+7;
            return t;
        }
        var img=new Image{Source=source,Width=size,Height=size};
        RenderOptions.SetBitmapScalingMode(img,BitmapScalingMode.HighQuality);return img;
    }
    StackPanel IconLabel(Reaction item,string label,int size,bool active=false){
        var panel=new StackPanel{Orientation=Orientation.Horizontal,VerticalAlignment=VerticalAlignment.Center};
        panel.Children.Add(Icon(item,size));
        panel.Children.Add(Label("  "+label,14,active?"#C43359":"#145AFF",true));
        return panel;
    }
    void HideFaces(){Show("Palette",false);}
    void SyncPicker(){
        B("ChooseFace").Content=IconLabel(face,"换表情 ▾",23);
        B("ChooseFace").ToolTip="当前选中「"+face.Name+"」   ·   Ctrl + E 换表情";
    }
    internal void SelectFace(Reaction item){
        if(pending)return;
        face=item;SyncPicker();HideFaces();
        double y=feed.VerticalOffset;Render();feed.ScrollToVerticalOffset(y);
        Notice("已选「"+face.Name+"」。"+(face.Trial?"这是试贴项，QQ 可能不接受。":"点消息右侧贴上，再点撤下。"));
        if(!(current is DemoChat)){
            try{Directory.CreateDirectory(LocalQQ.Private);File.WriteAllText(faceFile,face.Id);}
            catch(IOException){}catch(UnauthorizedAccessException){}
        }
    }
    string category="C";
    internal void ToggleFaces(){
        if(pending)return;
        if(Get<Border>("Palette").IsVisible){HideFaces();return;}
        category="C";
        var input=Get<TextBox>("FaceQuery");
        input.Clear();
        Show("Palette",true);
        DrawFaces();
        input.Focus();
    }
    internal void DrawFaces(){
        var grid=Get<System.Windows.Controls.Primitives.UniformGrid>("Faces");
        grid.Children.Clear();
        string q=Get<TextBox>("FaceQuery").Text.Trim();
        Show("FaceHint",q=="");
        foreach(string tab in new[]{"C","A","E","Q"}){
            bool active=q=="" && tab==category;
            B("Tab"+tab).Background=ColorOf(active?"#185BF2":"#EFF5FF");
            B("Tab"+tab).Foreground=ColorOf(active?"#FFFFFF":"#315FA0");
        }
        var found=Reaction.Results(category,q);
        L("FaceTip").Text=found.Count==0?"没找到。试试搜「猪」或粘贴单个 Emoji。":
          (q!=""?"全库搜索 · "+found.Count+" 项   ":"")+"选好后再点消息。能否贴上由 QQ 决定。";
        foreach(var item in found){
            bool on=item.Id==face.Id;
            var content=new StackPanel{HorizontalAlignment=HorizontalAlignment.Center};
            var preview=item.QQ&&item.Preview()==null?
               (FrameworkElement)Label("QQ · "+item.Id,11,on?"#E7EEFF":"#675BBD",true):Icon(item,29);
            preview.HorizontalAlignment=HorizontalAlignment.Center;
            content.Children.Add(new Border{Height=31,Child=preview});
            var name=Label(item.Name+(item.Trial?"·试贴":""),item.Name.Length>4||item.Trial?10.5:12,on?"#FFFFFF":"#1C3D6E",true);
            name.MaxWidth=71;name.HorizontalAlignment=HorizontalAlignment.Center;name.Margin=new Thickness(0,3,0,0);
            content.Children.Add(name);
            var button=new Button{Tag=item,Padding=new Thickness(1,5,1,5),Margin=new Thickness(3),Height=65,
                Background=ColorOf(on?"#185BF2":item.QQ?"#F2EFFF":"#EFF5FF"),Content=content,
                ToolTip=item.Name+"  ·  "+(item.QQ?"QQ ":"Emoji ")+item.Id+(item.Trial?"  ·  试贴":"")};
            System.Windows.Automation.AutomationProperties.SetName(button,item.Name);
            button.Click+=(s,e)=>SelectFace(item); grid.Children.Add(button);
        }
        Get<ScrollViewer>("FaceScroll").ScrollToTop();
    }
    internal bool Has(ChatLine m,Reaction item){return given.ContainsKey(m.Key)&&given[m.Key].Contains(item);}
    internal async Task React(ChatLine row,Reaction item,bool add) {
        if(current==null||!list.Contains(row)||(row.Key==lastKey&&item==lastFace&&(DateTime.UtcNow-press).TotalMilliseconds<420)
            ||!Begin(add?"正在贴「"+item.Name+"」…":"正在撤下…"))return;
        press=DateTime.UtcNow;lastKey=row.Key;lastFace=item;
        try{
            await Task.Run(()=>current.React(row.Key,item,add));
            if(!given.ContainsKey(row.Key))given[row.Key]=new HashSet<Reaction>();
            if(add)given[row.Key].Add(item);else given[row.Key].Remove(item);
            double y=feed.VerticalOffset;Render();feed.ScrollToVerticalOffset(y);
            Notice((current is DemoChat?"模拟体验  ·  ":"")+(add?"已给 "+row.Name+" 贴上「"+item.Name+"」。再点撤下。":"已撤下「"+item.Name+"」。"));
        }catch(Exception err){Notice("没有自动重发。"+err.Message,true);}finally{End();}
    }
    async void Stamp(ChatLine m,Reaction item,bool add){await React(m,item,add);}
    internal void Render(){
        rows.Children.Clear();string q=search.Text.Trim();
        foreach(var m in list){
            if((m.Name+" "+m.Uid+" "+m.Body).IndexOf(q,StringComparison.OrdinalIgnoreCase)<0)continue;
            var item=face;bool down=Has(m,item);
            var dock=new DockPanel();
            var more=new Button{Content="⋯",Foreground=ColorOf("#61718B"),Background=Brushes.Transparent,Padding=new Thickness(9,3,5,3)};
            var menu=new ContextMenu();
            Action detail=()=>MessageBox.Show(win,m.Body,m.Name+"  ·  "+m.Clock,MessageBoxButton.OK,MessageBoxImage.None);
            MenuItemFor(menu,"查看完整消息",detail);MenuItemFor(menu,"撤下以前贴的「"+item.Name+"」",()=>Stamp(m,item,false));
            more.ContextMenu=menu;more.Click+=(s,e)=>{menu.PlacementTarget=more;menu.IsOpen=true;};
            DockPanel.SetDock(more,Dock.Right);dock.Children.Add(more);
            var act=new Button{Content=IconLabel(item,down?"撤下":"贴上",23,down),VerticalAlignment=VerticalAlignment.Center,
                MinWidth=85,ToolTip=(down?"撤下":"贴上")+item.Name,Background=down?ColorOf("#FFF0F4"):ColorOf("#EDF4FF")};
            act.Click+=(s,e)=>Stamp(m,item,!down);DockPanel.SetDock(act,Dock.Right);dock.Children.Add(act);
            var initial=Label(System.Globalization.StringInfo.GetNextTextElement(m.Name+"群"),16,"#CA4265",true);initial.HorizontalAlignment=HorizontalAlignment.Center;
            dock.Children.Add(new Border{Height=43,Width=43,Background=ColorOf("#FFE5ED"),CornerRadius=new CornerRadius(22),Child=initial,Margin=new Thickness(0,0,10,0)});
            var text=new StackPanel{VerticalAlignment=VerticalAlignment.Center,Background=Brushes.Transparent,Cursor=Cursors.Hand,Margin=new Thickness(0,0,8,0)};
            text.Children.Add(Label(m.Name+"     "+m.Clock,12,"#526987",true));
            var body=Label(m.Body,16,"#101C36");body.Margin=new Thickness(0,5,0,0);text.Children.Add(body);text.MouseLeftButtonUp+=(s,e)=>detail();
            if(given.ContainsKey(m.Key)&&given[m.Key].Count>0){
                var chips=new WrapPanel{Margin=new Thickness(0,5,0,0)};
                foreach(var sticker in given[m.Key].OrderBy(r=>r.Id)){
                    var chip=new Button{Content=Icon(sticker,19),Padding=new Thickness(7,3,7,3),MinHeight=25,
                        Margin=new Thickness(0,1,4,1),ToolTip="撤下「"+sticker.Name+"」"};
                    chip.Click+=(s,e)=>Stamp(m,sticker,false);chips.Children.Add(chip);
                }
                text.Children.Add(chips);
            }
            dock.Children.Add(text);
            rows.Children.Add(new Border{Child=dock,Background=down?ColorOf("#ECF3FF"):Brushes.White,CornerRadius=new CornerRadius(13),
                Padding=new Thickness(10,9,8,9),MinHeight=72,Margin=new Thickness(0,1,2,1),BorderBrush=ColorOf("#EDF2FC"),BorderThickness=new Thickness(0,0,0,1)});
        }
        L("Count").Text=(q==""?"":"找到 "+rows.Children.Count+" 条    ·    ")+"已载入 "+list.Count+" 条消息";
        Show("Older",!end&&list.Count<300&&list.Any(m=>m.Seq>0));
    }
    internal async Task Disconnect(){
        if(pending)return;
        pending=true;Enabled();Notice("正在断开并清理缓存…");
        try {
            if(current!=null)await Task.Run(()=>current.Close());
            current=null;done=false;account="";Wipe();group.Clear();HideFaces();FillPins();
            Show("Chat",false);Show("Home",true);
            Notice("已断开，本次缓存已清理。");
        } catch(Exception err) {done=true;Notice(err.Message,true);}
        finally {
            pending=false;Enabled();
            if(closing){allowClose=true;clock.Stop();StopPigs();win.Close();}
        }
    }
    [STAThread]
    static void Main(string[] args){
        using(var single=new Mutex(false,@"Local\TieZhu-Desktop")) {
            try{if(!single.WaitOne(0)){MessageBox.Show("贴祝已经打开。请切回原窗口操作。","贴祝");return;}}
            catch(AbandonedMutexException){}
            try{
                var app=new Application();
                if(args.Contains("--stop")){
                    var bridge=new Launcher(Launcher.DefaultRoot(),s=>{},CancellationToken.None);
                    bridge.Prepare();LocalQQ.ClearOld(bridge);MessageBox.Show("已清理贴祝会话。","贴祝");return;
                }
                var z=new TieZhu();
                if(args.Contains("--choose"))z.win.ContentRendered+=(s,e)=>z.Choose(true);
                app.Run(z.win);
            }catch(Exception ex){MessageBox.Show(ex.GetBaseException().Message,"贴祝");}
        }
    }
}

// Prefer the current session's client, even while the QQ window is hidden in the tray.
// No disk search: only QQ's processes, registration, previous choice and known locations.
internal static class QQPath {
    static bool IsQQ(string path) {
        return String.Equals(Path.GetFileName(path),"QQ.exe",StringComparison.OrdinalIgnoreCase);
    }
    internal static string Candidate(string raw) {
        if(String.IsNullOrWhiteSpace(raw))return "";
        try {
            string path=Environment.ExpandEnvironmentVariables(raw).Trim();
            if(path.StartsWith("\"")){
                int end=path.IndexOf('"',1);
                if(end<1)return "";
                path=path.Substring(1,end-1);
            }else path=Regex.Replace(path,@",\s*-?\d+$","").Trim();
            if(!Regex.IsMatch(path,@"^[A-Za-z]:[\\/]"))return "";
            path=Path.GetFullPath(path);
            if(!IsQQ(path)){
                if(path.EndsWith(".exe",StringComparison.OrdinalIgnoreCase))return "";
                path=Path.Combine(path,"QQ.exe");
            }
            return File.Exists(path)?path:"";
        }catch(ArgumentException){}catch(NotSupportedException){}catch(IOException){}
        catch(System.Security.SecurityException){}catch(UnauthorizedAccessException){}
        return "";
    }
    internal static string Running(string preferred){
        string first="",visible="",chosen="";
        int session;
        using(var self=Process.GetCurrentProcess())session=self.SessionId;
        foreach(var proc in Process.GetProcessesByName("QQ")){
            using(proc)try {
                if(proc.SessionId!=session)continue;
                string exe=proc.MainModule.FileName;
                if(!IsQQ(exe))continue;
                if(first=="")first=exe;
                if(proc.MainWindowHandle!=IntPtr.Zero)visible=exe;
                if(String.Equals(exe,preferred,StringComparison.OrdinalIgnoreCase))chosen=exe;
            }catch(System.ComponentModel.Win32Exception){}catch(InvalidOperationException){}
             catch(NotSupportedException){}catch(UnauthorizedAccessException){}
        }
        return chosen!=""?chosen:visible!=""?visible:first;
    }
    internal static string Registered(){
        string win=@"SOFTWARE\Microsoft\Windows\CurrentVersion\";
        var keys=new []{@"SOFTWARE\Tencent\QQNT",@"SOFTWARE\Tencent\QQ",win+@"App Paths\QQ.exe",win+@"Uninstall\QQ",win+@"Uninstall\QQNT"};
        foreach(var hive in new[]{RegistryHive.CurrentUser,RegistryHive.LocalMachine})
        foreach(var view in new[]{RegistryView.Registry64,RegistryView.Registry32}){
            try{
                using(var root=RegistryKey.OpenBaseKey(hive,view))
                    foreach(string key in keys)using(var k=root.OpenSubKey(key)){
                        if(k==null)continue;
                        foreach(string field in new[]{"Install","InstallPath","InstallLocation","DisplayIcon","","Path"}){
                            string found=Candidate(k.GetValue(field) as string);
                            if(found!="")return found;
                        }
                    }
            }catch(System.Security.SecurityException){}catch(UnauthorizedAccessException){}catch(IOException){}
        }
        return "";
    }
    internal static string Common(){
        foreach(var id in new[]{Environment.SpecialFolder.ProgramFiles,Environment.SpecialFolder.ProgramFilesX86,Environment.SpecialFolder.LocalApplicationData}){
            string parent=Environment.GetFolderPath(id);
            foreach(string part in new[]{@"Tencent\QQ",@"Tencent\QQNT",@"Tencent\QQ\Bin",@"Programs\Tencent\QQ",@"Programs\QQ"}){
                string found=Candidate(Path.Combine(parent,part));
                if(found!="")return found;
            }
        }
        return Candidate(@"D:\Softwares\QQ");
    }
    internal static string Detect(string last){
        string path=Running(last);
        if(path=="")path=Registered();
        if(path=="")path=Candidate(last);
        return path!=""?path:Common();
    }
}

