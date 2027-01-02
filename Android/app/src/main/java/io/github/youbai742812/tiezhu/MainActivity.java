package io.github.youbai742812.tiezhu;

import android.app.*;
import android.os.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.graphics.*;
import android.net.Uri;
import android.provider.Settings;
import android.view.*;
import android.widget.*;
import android.util.Base64;
import java.lang.ref.WeakReference;

public final class MainActivity extends Page {
    boolean installed,checking,grantFloat,wasAllowed,choosing,hasX11;
    String needs="";
    TextView windowButton;
    String showing="", draft="",probeError="";
    EditText account;
    TextView stageLabel,explain;
    TextView waitHint;
    final PowerHints heartbeat=new PowerHints();
    final BackgroundGuide background=new BackgroundGuide(this);
    TextView downloadNote,installButton;
    ProgressBar downloadSpinner;
    AlertDialog qrDialog;
    ImageView code;
    ProgressBar progress;
    long lastStatus;
    final Runnable tick=new Runnable(){
        public void run(){
            if(!visible || !live())return;
            String s=Bridge.phase(MainActivity.this);
            if(!Bridge.active(s) || chats!=null)return;
            long now=System.currentTimeMillis();
            if(now-lastStatus>2700) {
                lastStatus=now;
                Bridge.status(MainActivity.this,false);
            }
            if((s.equals("login")||s.equals("window")||s.equals("online")||s.equals("start")) && !checking)probe();
            updateWaitHint(s);
            main.postDelayed(this,s.equals("login") || s.equals("window") || s.equals("online")?3000:5500);
        }
    };

    @Override protected void onCreate(Bundle b){
        super.onCreate(b);
        if(Build.VERSION.SDK_INT>=33)setRecentsScreenshotEnabled(false);
        draft=b==null?p.getString("account",""):b.getString("draft","");
        if(b!=null && b.getBoolean("demo") && !Bridge.active(Bridge.phase(this)))demo();
    }
    @Override protected void onSaveInstanceState(Bundle b) {
        b.putString("draft",input());b.putBoolean("demo",chats!=null && chats.demo);super.onSaveInstanceState(b);
    }
    String input(){return account==null?draft:account.getText().toString().trim();}
    @Override protected void onResume(){
        super.onResume();
        background.refresh();
        TermResult.screen=new WeakReference<>(this);
        if(grantFloat) {
            grantFloat=false;
            if(Settings.canDrawOverlays(this))startPig();
            else toast("没开悬浮权限，仍可在贴祝里使用");
        }
        String state=Bridge.phase(this);
        if(chats!=null && chats.demo)return;
        if(!Bridge.active(state)){
            boolean backFromTermux=p.getBoolean("fromTermux",false);
            if(backFromTermux)p.edit().remove("fromTermux").putBoolean("prepared",true).apply();
            if(chats!=null || !showing.equals(state) || installed!=Bridge.installed(this)
                || hasX11!=Bridge.installed(this,Bridge.X11) || backFromTermux || wasAllowed!=Bridge.allowed(this))setup(state);
            if(backFromTermux && installed && !Bridge.allowed(this))main.post(()->{
                if(visible && live() && !Bridge.allowed(this))permission();
            });
            if(!needs.isEmpty() && Bridge.arm()) {
                if(p.getBoolean("wantInstall",false)){
                    p.edit().remove("wantInstall").apply();
                    if(getPackageManager().canRequestPackageInstalls())Install.begin(this,needs);
                    else {Install.current=needs;Install.note="手机还没允许贴祝安装应用，点下面的按钮重试";}
                }
                installerUpdate();
            }
        }else if(chats==null){
            // No polling is done while a system settings screen is in front.
            heartbeat.resume(state,SystemClock.elapsedRealtime());
            lastStatus=0;
            onStage(state,null);
            main.removeCallbacks(tick);main.post(tick);
        }else{
            if(chats.group!=p.getLong("group",0))showChats(false,false);
            else chats.resume();
        }
    }
    @Override protected void onPause(){
        main.removeCallbacks(tick);
        if(TermResult.screen.get()==this)TermResult.screen.clear();
        super.onPause();
    }
    @Override protected void onDestroy(){
        background.dismiss();
        super.onDestroy();
    }
    void probe(){
        checking=true;
        final String run=p.getString("run","");
        Bridge.probe.execute(()->{
            String issue="";
            boolean ok=false;
            try{Bridge.api(this).check();ok=true;}
            catch(OneBot.Issue ex){issue=ex.getMessage();}
            catch(Exception ignored){}
            final boolean good=ok; final String err=issue;
            main.post(()->{
                checking=false;
                if(!visible || !live() || chats!=null || !run.equals(p.getString("run","")))return;
                String s=Bridge.phase(this);
                if(!Bridge.active(s) || s.equals("stopping"))return;
                if(good){
                    Bridge.acknowledgeWindow(this);
                    main.removeCallbacks(tick);
                    closeQr();
                    if(code!=null)code.setImageDrawable(null);
                    code=null; account=null;
                    p.edit().putBoolean("worked",true).apply();
                    showing="chats";showChats(false,false);
                }else if(!err.isEmpty() && (s.equals("online") || (s.equals("window") && err.contains("账号")))){
                    probeError=err;explain.setText(err);
                }else if(s.equals("online")){
                    explain.setText("还没接通本机 QQ。等一会儿，或停止后重新启动。");
                }
            });
        });
    }

    LinearLayout base(String heading,String sub) {
        chats=null;
        ScrollView sc=new ScrollView(this);sc.setFillViewport(true);sc.setVerticalScrollBarEnabled(false);
        LinearLayout l=box(false);pad(l,18,18);sc.addView(l,new ScrollView.LayoutParams(FULL,FIT));
        root(sc,false);
        LinearLayout top=add(l,box(true),0);
        flex(top,txt("贴祝",19,BLUE,true));
        side(top,btn("后台省电",SKY,BLUE,background::show));
        side(top,btn("使用说明",BG,MUTED,this::help));
        LinearLayout hero=add(l,box(true),10);pad(hero,17,14);
        gradient(hero,0xffe4f3ff,0xffd9e3ff,26);
        LinearLayout words=flex(hero,box(false));
        add(words,txt(heading,24,INK,true),0);
        add(words,hint(sub),9);
        ImageView pig=picture(R.drawable.pod);
        pig.setContentDescription("祝宝");
        put(hero,pig,Math.min(dp(120),width()/3),dp(110),0,0);
        pig.setOnClickListener(v->bounce(v));
        return l;
    }
    void setup(String state){
        closeQr();
        draft=input();account=null;code=null;
        main.removeCallbacks(tick);
        showing=state;installed=Bridge.installed(this);wasAllowed=Bridge.allowed(this);
        hasX11=Bridge.installed(this,Bridge.X11);needs="";installButton=null;
        boolean arm=Bridge.arm();
        LinearLayout l=base("今天，祝谁？","2.1.4  ·  表情搜索  ·  免 Root");
        if(state.startsWith("failed-")){
            TextView warning=add(l,txt(Bridge.label(state),14,ROSE,true),14);
            warning.setBackground(round(PINK,14));pad(warning,14,13);
            if(state.startsWith("failed-nero") && !state.equals("failed-nero-space") && !state.equals("failed-nero-extract"))
                neroHelp(l);
            if(installed && (state.equals("failed-lost") || state.equals("failed-termux") ||
                    state.equals("failed-login") || state.endsWith("-install") || state.equals("failed-ubuntu-interrupted")))
                add(l,minor("切到后台就中断？查看省电设置",background::show),9);
        }
        LinearLayout c=add(l,card(),16);
        if(!arm){
            add(c,title("这台设备可以试用界面"),0);
            add(c,hint("真实登录需要 64 位 ARM 安卓系统。这台设备可以离线试贴，体验选消息和撤下。"),10);
        }else if(!installed){
            add(c,title("安装手机连接组件"),0);
            add(c,hint("贴祝会下载 F-Droid 发布的 Termux，用它在手机上运行 QQ。请先允许贴祝安装应用，装好后可以关闭这项权限。"),9);
            installer(c,Bridge.TERM);
        }else{
            boolean worked=p.getBoolean("worked",false);
            boolean ready=wasAllowed && (worked || p.getBoolean("prepared",false)) && !state.equals("failed-permission");
            if(!ready){
                add(c,title("第一次，给贴祝开个门"),0);
                add(c,hint("在 Termux 看到 $ 后长按粘贴，按回车。看到「贴祝可以启动了」再切回来。"),9);
                add(c,minor("① 复制设置并打开 Termux",this::copySettings),13);
                if(!wasAllowed){
                    add(c,action("② 允许贴祝运行命令",this::permission),10);
                    add(c,hint("粘贴过就直接点②。系统弹窗里点「允许」，只给信任的应用开这项权限。"),9);
                }else add(c,hint("✓ 贴祝已获运行命令权限"),9);
                c=add(l,card(),14);
            }
            add(c,title(worked?"欢迎回来":"登录你的 QQ"),0);
            if(!worked) add(c,hint("首次安装请保持 Termux 运行。锁屏后就停的话，点右上角「后台省电」。"),8);
            account=add(c,field("自己的 QQ 号",true),12);account.setText(draft);
            account.setOnEditorActionListener((v,k,e)->{if(needs.isEmpty())launch();else hideKeys();return true;});
            boolean window=windowMode();
            LinearLayout modes=add(c,box(true),13);
            flex(modes,btn("账密登录",window?BLUE:SKY,window?WHITE:BLUE,()->mode(true)));
            gap(modes,7);
            flex(modes,btn("扫码登录",window?SKY:BLUE,window?BLUE:WHITE,()->mode(false)));
            if(window){
                add(c,hint("只有一部手机就选这个。输入密码后若出现二维码，看看底部有没有「短信码验证」。密码和验证码只填在 QQ 窗口里。"),10);
            }else add(c,hint("用另一台设备上的手机 QQ 扫码。已能自动登录也可选这个，无需安装 Termux:X11。"),10);
            if(window && !hasX11){
                installer(c,Bridge.X11);
            }else{
                add(c,hint(worked?"复用手机上的组件和登录记录。":"PRoot 和 Ubuntu 优先从清华源下载，连不上自动换源。Linux QQ 和 NeroNet 仍从上游下载。登录可能会让电脑 QQ 下线。"),10);
                add(c,action(state.startsWith("failed-")?"重试连接":worked?"启动贴祝":"准备并登录",this::launch),15);
            }
            if(ready){
                add(c,hint("✓ 贴祝已获运行命令权限"),11);
                add(c,btn("重新设置 Termux",WHITE,MUTED,this::copySettings),5);
            }
        }
        add(l,btn("先用模拟群聊试试",SKY,BLUE,this::demo),14);
        TextView foot=add(l,txt("预览版    ·    不改手机 QQ    ·    不发聊天文字",12,MUTED,false),18);
        foot.setGravity(Gravity.CENTER);
    }
    void neroHelp(LinearLayout page){
        LinearLayout c=add(page,card(),13);
        add(c,title("用浏览器下载也可以"),0);
        add(c,hint("能打开 GitHub 首页，附件也可能下不动。先试下方的「重试连接」。多次中断再用这个办法。"),8);
        add(c,minor("浏览器下载 NeroNet",()->browse(Bridge.NERO_URL)),11);
        add(c,hint("不用解压。把原包分享给 Termux，文件名用下面这一行。点 OPEN DIRECTORY（打开目录）保存，弹窗关闭后回贴祝点「重试连接」。"),11);
        TextView name=add(c,txt(Bridge.NERO_NAME+".tar.gz",13,BLUE,true),8);
        name.setTextIsSelectable(true);
    }
    void demo(){draft=input();account=null;showing="demo";showChats(true,false);}
    boolean windowMode(){return p.getBoolean("windowMode",!p.getBoolean("worked",false));}
    void mode(boolean window){
        if(Install.working){toast("请先取消正在进行的下载");return;}
        if(windowMode()==window)return;
        p.edit().putBoolean("windowMode",window).apply();setup(Bridge.phase(this));
    }
    void installer(LinearLayout c,String pkg){
        needs=pkg;
        boolean x11=pkg.equals(Bridge.X11);
        if(x11)add(c,hint("首次从 GitHub 下载显示组件，在系统安装页点安装，装好回到贴祝。"),8);
        LinearLayout live=add(c,box(true),10);
        downloadSpinner=put(live,new ProgressBar(this,null,android.R.attr.progressBarStyleSmall),dp(22),dp(22),0,0);
        downloadNote=flex(live,txt("",14,BLUE,true));pad(downloadNote,6,0);
        installButton=add(c,action("安装",this::installComponent),9);
        add(c,btn(x11?"备用下载  ·  GitHub":"备用下载  ·  F-Droid",WHITE,BLUE,()->browse(x11?Bridge.X11_PAGE:Bridge.STORE)),5);
        installerUpdate();
    }
    void installComponent(){
        if(Install.working){
            Install.cancel=true;Install.note="正在取消下载";installerUpdate();return;
        }
        if(getPackageManager().canRequestPackageInstalls()){Install.begin(this,needs);return;}
        p.edit().putBoolean("wantInstall",true).apply();
        settings(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES);
    }
    void installerUpdate(){
        if(chats!=null || !live() || needs.isEmpty() || installButton==null)return;
        if(Bridge.installed(this,needs)){
            p.edit().remove("wantInstall").apply();
            setup(Bridge.phase(this));return;
        }
        String note=needs.equals(Install.current)?Install.note:"";
        String name=needs.equals(Bridge.X11)?"Termux:X11":"Termux";
        downloadNote.setText(note);
        downloadNote.setVisibility(note.isEmpty()?View.GONE:View.VISIBLE);
        downloadSpinner.setVisibility(Install.working?View.VISIBLE:View.GONE);
        installButton.setText(Install.working?"取消下载":(note.isEmpty()?"直接安装 ":"重试安装 ")+name);
        if(visible && Install.confirm!=null && needs.equals(Install.current)){
            Intent prompt=Install.confirm;
            Install.confirm=null;
            try{startActivity(prompt);}
            catch(Exception ex){Install.note="安装页无法打开，请使用备用下载";downloadNote.setText(Install.note);}
        }
    }
    void launch() {
        String u=input();
        if(!u.matches("[1-9][0-9]{4,10}")){account.setError("请输入自己的 QQ 号");return;}
        if(!needs.isEmpty()){toast("请先安装上面的组件");return;}
        if(!Bridge.allowed(this)){choosing=true;permission();return;}
        hideKeys();
        try{
            draft=u;probeError="";Bridge.start(this,u,windowMode());
            onStage(Bridge.phase(this),null);
            lastStatus=System.currentTimeMillis();
            main.removeCallbacks(tick);main.postDelayed(tick,1500);
        }catch(Exception ex){setup("failed-termux");}
    }
    void permission(){
        if(!Bridge.supportsCommands(this)){
            choosing=false;
            new AlertDialog.Builder(this).setTitle("这个 Termux 没有运行命令权限")
                .setMessage("请先打开 Termux 完成初始化，再切回来。如果仍然没有这项权限，请检查 Termux 版本。更换安装来源前先备份已有环境。")
                .setPositiveButton("查看 F-Droid 版",(d,w)->browse(Bridge.STORE)).setNegativeButton("返回",null).show();
            return;
        }
        requestPermissions(new String[]{Bridge.PERM},81);
    }
    @Override public void onRequestPermissionsResult(int id,String[] permissions,int[] state){
        super.onRequestPermissionsResult(id,permissions,state);
        if(id!=81)return;
        boolean go=choosing;choosing=false;
        if(state.length>0 && state[0]==PackageManager.PERMISSION_GRANTED){
            p.edit().putBoolean("prepared",true).apply();
            if(go)launch();else setup(Bridge.phase(this));
        }else new AlertDialog.Builder(this).setTitle("打开执行权限")
            .setMessage("在「贴祝」的应用信息里点权限，展开其他权限或附加权限，找「在 Termux 环境中运行命令」或 Run commands in Termux environment。小米不同系统显示的名字可能不同。")
            .setPositiveButton("应用信息",(d,w)->settings(Settings.ACTION_APPLICATION_DETAILS_SETTINGS))
            .setNegativeButton("返回",null).show();
    }
    void copySettings(){
        Intent t=getPackageManager().getLaunchIntentForPackage(Bridge.TERM);
        if(t==null){toast("请先打开一次 Termux");return;}
        getSystemService(ClipboardManager.class).setPrimaryClip(ClipData.newPlainText("贴祝首次设置",Bridge.SETUP));
        p.edit().putBoolean("fromTermux",true).apply();
        try{startActivity(t);}catch(Exception e){toast("设置已复制，请手动打开 Termux");}
    }
    void browse(String url){
        try{startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(url)));}
        catch(Exception e){toast("未能打开浏览器，请检查默认浏览器设置");}
    }
    void help() {
        new AlertDialog.Builder(this).setTitle("给群消息贴表情")
            .setMessage("装好 Termux，在终端粘贴设置并回车，再回到贴祝点允许。已有授权会直接显示。"
            +"\n\n只有一部手机，选「账密登录」，装好 Termux:X11 后打开 QQ 窗口，点底部「账密登录」。用右下角 KEYBOARD 调出键盘，切到英文再输入密码。"
            +"\n\nQQ 要验证新设备时，先看页面底部有没有「短信码验证」。点它，按提示验证，再从最近任务切回贴祝。若 QQ 只给扫码选项，则需要另一台设备。"
            +"\n\n选群后点「换表情」，搜名称、编号或单个 Emoji。比如搜「猪」能找到猪脸、QQ 猪头和试贴小猪。能否贴上由 QQ 决定。点消息右边才会贴，再点撤下。长按可撤下以前贴的同款。"
            +"\n\n需要悬浮入口就点右上角菜单，开启祝宝。它不会读屏。"
            +"\n\n这是非官方实验功能。连接时别划掉 Termux。若锁屏后就断开，在贴祝首页或连接页点「后台省电」，先检查 Termux 的后台权限。")
            .setPositiveButton("知道了",null)
            .setNeutralButton("查看上游说明",(d,w)->browse("https://github.com/RinkaSK/NeroNet/blob/main/docs/PROOT.md")).show();
    }

    void updateWaitHint(String state){
        if(waitHint==null || !showing.equals("running"))return;
        String text=heartbeat.hint(state,SystemClock.elapsedRealtime());
        waitHint.setText(text);
        waitHint.setVisibility(text.isEmpty()?View.GONE:View.VISIBLE);
    }
    void onStage(String state,String qr){
        if(!live() || (chats!=null && chats.demo))return;
        if(!Bridge.active(state)){setup(state);return;}
        if(chats!=null && !state.equals("stopping"))return;
        if(!showing.equals("running")){
            draft=input(); account=null;showing="running";
            LinearLayout l=base("连接 QQ","账号  "+p.getString("account",""));
            LinearLayout c=add(l,card(),16);
            LinearLayout row=add(c,box(true),0);
            progress=put(row,new ProgressBar(this,null,android.R.attr.progressBarStyleSmall),dp(24),dp(24),0,0);
            gap(row,12);stageLabel=flex(row,title(""));
            explain=add(c,hint(""),11);
            waitHint=add(c,txt("",14,BLUE,true),10);
            waitHint.setBackground(round(SKY,14));pad(waitHint,12,11);
            waitHint.setOnClickListener(v->background.show());
            windowButton=add(c,action("打开 QQ 登录窗口",this::openWindow),13);
            windowButton.setVisibility(View.GONE);
            code=new ImageView(this);code.setScaleType(ImageView.ScaleType.FIT_CENTER);
            code.setContentDescription("本机 QQ 登录二维码，请勿分享");
            put(c,code,FULL,dp(232),14,0);code.setVisibility(View.GONE);
            code.setOnClickListener(v->largeQR());
            add(l,btn("停止并返回",SLATE,MUTED,this::stop),14);
        }
        stageLabel.setText(Bridge.label(state));
        updateWaitHint(state);
        windowButton.setVisibility(state.equals("window")?View.VISIBLE:View.GONE);
        if(state.equals("login")){
            explain.setText("用另一部手机的 QQ 扫一扫，核对账号再确认。只有这一部手机，点「停止并返回」选「账密登录」。请勿分享登录码。");
            if(qr!=null && !qr.isEmpty())try{
                byte[] png=Base64.decode(qr,Base64.DEFAULT);
                Bitmap b=BitmapFactory.decodeByteArray(png,0,png.length);
                if(b!=null){code.setImageBitmap(b);code.setVisibility(View.VISIBLE);}
            }catch(IllegalArgumentException ignored){}
        }else{
            closeQr();code.setVisibility(View.GONE);code.setImageDrawable(null);
            explain.setText(state.equals("window")?(probeError.isEmpty()?
                "① 点 QQ 底部的「账密登录」。用右下角 KEYBOARD 调出键盘，切到英文再输入密码。\n② 又出现二维码？看底部，点「短信码验证」并按提示操作。若只提供扫码，仍需另一台设备。\n③ 登录成功后从最近任务切回贴祝。":probeError):
                state.equals("termux")&&!p.getBoolean("mirrorRun",false)?"这次任务由旧版启动。若一直没动，点「停止并返回」，等旧任务结束后重新连接即可使用清华源。":
                state.equals("libs-install")?"下载完成，正在解包和配置组件。第一次可能要几分钟，保持 Termux 运行就行。":
                state.equals("qq-download")?"Ubuntu 组件已装好。正在从腾讯下载 QQ，网络中断后可以点「重试连接」续传。":
                state.equals("qq-install")?"正在安装手机里已下载的 QQ，请保持 Termux 运行。装好后会继续准备 NeroNet。":
                state.equals("nero-extract")?"下载完成，正在手机里解压。请保持 Termux 运行。":
                state.equals("nero-import")?"正在核对你保存到 Termux 的原包。无法使用时会自动尝试在线下载。":
                state.equals("nero-api")?"第一个入口没下完，正在从中断处继续。若仍失败，可用浏览器下载。":
                state.equals("nero")||state.startsWith("nero-")?"QQ 已装好。附件由 GitHub 的下载服务器提供。中断后点「重试连接」可续传，已装好的 QQ 会保留。":
                state.equals("libs-original")?"前面的源没下完，正在用 Ubuntu 原软件源重试。若一直没动，可等任务停止后换网络再连。":
                state.startsWith("qq-")?"QQ 安装包已下载。正在补齐运行它需要的组件，不用重新设置 Termux。":
                state.contains("-bfsu")||state.contains("-ustc")||state.contains("-original")?"上一个源没能完成下载，已自动换源。请保持 Termux 运行，不用重新设置。":
                state.contains("-tuna")||state.endsWith("-download")?"本次安装优先用清华源，连不上自动换源。请保持 Termux 运行。":
                state.equals("proot-install")||state.equals("x11-install")?"下载完成。正在安装组件，会保留你原来的配置，不需要在 Termux 里按键。":
                state.equals("x11")?"首次会下载 Termux:X11 命令和键盘组件。登录时会临时调整窗口大小和触摸方式。":
                state.equals("online")?(probeError.isEmpty()?"登录完成，正在核对账号。":probeError):
                state.equals("stopping")?"安装过程中停止可能要等一会儿，再启动时会继续。":"请让 Termux 保持运行。已经装好的组件下次可以直接用。");
        }
    }
    void openWindow(){
        try{
            startActivity(new Intent(Intent.ACTION_MAIN)
                .setClassName(Bridge.X11,"com.termux.x11.MainActivity")
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        }catch(RuntimeException e){toast("请打开 Termux:X11，或从发布页重新安装");}
    }
    void closeQr(){
        if(qrDialog!=null && qrDialog.isShowing())qrDialog.dismiss();
        qrDialog=null;
    }
    void largeQR(){
        if(code.getDrawable()==null)return;
        ImageView img=new ImageView(this);pad(img,10,10);img.setBackgroundColor(WHITE);
        img.setAdjustViewBounds(true);img.setImageDrawable(code.getDrawable());
        AlertDialog d=new AlertDialog.Builder(this).setView(img).setPositiveButton("关闭",null).show();
        qrDialog=d;
        img.setOnClickListener(v->d.dismiss());
        main.postDelayed(()->{if(live()&&d.isShowing())d.dismiss();},30000);
    }
    void stop(){
        if(Bridge.phase(this).equals("stopping")){Bridge.status(this,false);return;}
        stopService(new Intent(this,PigService.class));
        chats=null;probeError="";
        TermResult.change(this,"stopping",null);
        Bridge.status(this,true);
        main.removeCallbacks(tick);main.postDelayed(tick,2000);
    }
    void settings(String key){
        try{startActivity(new Intent(key,Uri.parse("package:"+getPackageName())));}
        catch(Exception e){grantFloat=false;toast("请从系统设置打开贴祝权限");}
    }
    void startPig(){
        try{
            startForegroundService(new Intent(this,PigService.class));toast("回到 QQ 就能看到祝宝，长按可以关掉");
        }catch(Exception e){toast("系统没有允许悬浮服务");}
    }
    @Override void options(){
        if(chats!=null && chats.demo){setup(Bridge.phase(this));return;}
        boolean floating=PigService.started();
        new AlertDialog.Builder(this).setTitle("QQ  "+p.getString("account",""))
            .setItems(new String[]{floating?"关闭悬浮祝宝":"开启悬浮祝宝","使用说明","停止手机服务","后台省电"},(d,which)->{
                if(which==3){background.show();return;}
                if(which==2){stop();return;}
                if(which==1){help();return;}
                if(floating)stopService(new Intent(this,PigService.class));
                else if(Settings.canDrawOverlays(this))startPig();
                else {
                    grantFloat=true;
                    settings(Settings.ACTION_MANAGE_OVERLAY_PERMISSION);
                }
            }).show();
    }
    @Override public void onBackPressed(){
        if(chats!=null && chats.demo){setup(Bridge.phase(this));return;}
        super.onBackPressed();
    }
}
