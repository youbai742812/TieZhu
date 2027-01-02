package io.github.youbai742812.tiezhu;

import android.app.*;
import android.content.*;
import android.content.pm.*;
import android.net.Uri;
import android.os.*;
import java.io.*;
import java.net.*;
import java.util.concurrent.*;
import javax.net.ssl.HttpsURLConnection;

/** Install only Termux or the official Termux:X11 add-on via Android's installer. */
public final class Install extends BroadcastReceiver {
    static final String MIRROR="https://mirrors.tuna.tsinghua.edu.cn/fdroid/repo/com.termux_1002.apk";
    static final String NJU="https://mirrors.nju.edu.cn/fdroid/repo/com.termux_1002.apk";
    static final String WAIT="等你在系统安装页点「安装」";
    static final Handler ui=new Handler(Looper.getMainLooper());
    private static final ExecutorService download=Executors.newSingleThreadExecutor();
    static boolean working;
    static volatile boolean cancel;
    static String note="";
    static String current=Bridge.TERM;
    static Intent confirm;

    static void redraw(){
        MainActivity a=TermResult.screen.get();
        if(a!=null && a.live() && a.visible)a.installerUpdate();
    }
    static void update(String text){ui.post(()->{note=text;redraw();});}
    static void begin(Context ctx,String pkg) {
        if(!Bridge.TERM.equals(pkg) && !Bridge.X11.equals(pkg))return;
        if(working || Bridge.installed(ctx,pkg))return;
        Context c=ctx.getApplicationContext();
        boolean x11=pkg.equals(Bridge.X11);
        current=pkg;cancel=false;working=true;confirm=null;
        note=x11?"正在从 GitHub 下载 Termux:X11":"正在从清华大学 F-Droid 镜像下载 Termux";
        redraw();
        download.execute(()->{
            String reason=x11?"Termux:X11 下载失败，可重试或从发布页下载 default-release.apk":"Termux 下载失败，请检查网络后重试";
            for(String url:x11?new String[]{Bridge.X11_APK}:new String[]{MIRROR,NJU,Bridge.DOWNLOAD}){
                if(cancel)break;
                if(url.equals(NJU))update("清华源下载失败，正在改从南京大学镜像下载 Termux");
                if(url.equals(Bridge.DOWNLOAD))update("镜像连接失败，正在改从 F-Droid 下载");
                try {
                    stream(c,url,pkg);
                    return;
                }catch(SecurityException e){reason="需要允许贴祝安装应用，点重试打开设置";break;}
                catch(IOException e){
                    if(e.getMessage()!=null && e.getMessage().contains("ENOSPC")){reason="可用空间不足，请腾出空间后重试";break;}
                }catch(Exception e){reason="系统无法启动安装程序，请重试";break;}
            }
            final String problem=reason;
            ui.post(()->{working=false;note=cancel?"已取消下载":problem;redraw();});
        });
    }
    private static HttpsURLConnection open(String url) throws IOException {
        URL here=new URL(url);
        for(int n=0;n<4;n++){
            HttpsURLConnection conn=(HttpsURLConnection)here.openConnection();
            conn.setConnectTimeout(14000);conn.setReadTimeout(32000);conn.setUseCaches(false);
            conn.setInstanceFollowRedirects(false);
            try{
                int code=conn.getResponseCode();
                if(code==200)return conn;
                String dest=conn.getHeaderField("Location");
                if(!url.equals(Bridge.X11_APK) || code<300 || code>=400 || dest==null)
                    throw new IOException("Repository unavailable");
                here=new URL(here,dest);
                if(!"https".equals(here.getProtocol()) || here.getUserInfo()!=null ||
                     !(here.getHost().equals("release-assets.githubusercontent.com") ||
                       here.getHost().equals("objects.githubusercontent.com") ||
                       here.getHost().equals("github.com")))throw new IOException("Unexpected repository");
            }catch(IOException e){conn.disconnect();throw e;}
            conn.disconnect();
        }
        throw new IOException("Redirect loop");
    }
    static void stream(Context c,String url,String pkg) throws Exception {
        HttpsURLConnection conn=open(url);
        PackageInstaller pi=c.getPackageManager().getPackageInstaller();
        int id=-1;
        boolean sent=false;
        try{
            PackageInstaller.SessionParams opt=new PackageInstaller.SessionParams(
                PackageInstaller.SessionParams.MODE_FULL_INSTALL);
            opt.setAppPackageName(pkg);
            opt.setAppLabel(Bridge.X11.equals(pkg)?"Termux:X11":"Termux");
            if(Build.VERSION.SDK_INT>=31)opt.setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_REQUIRED);
            id=pi.createSession(opt);
            try(PackageInstaller.Session session=pi.openSession(id)){
                try(InputStream in=conn.getInputStream();OutputStream out=session.openWrite("base.apk",0,-1)){
                    byte[] buf=new byte[65536];int n;
                    while((n=in.read(buf))!=-1){
                        if(cancel)throw new InterruptedIOException();
                        out.write(buf,0,n);
                    }
                    session.fsync(out);
                }
                if(cancel || Bridge.installed(c,pkg))throw new InterruptedIOException();
                int flags=PendingIntent.FLAG_UPDATE_CURRENT;
                if(Build.VERSION.SDK_INT>=31) flags|=PendingIntent.FLAG_MUTABLE;
                Intent target=new Intent(c,Install.class).setData(Uri.parse("tiezhu://installer/"+id));
                PendingIntent result=PendingIntent.getBroadcast(c,id,target,flags);
                Bridge.prefs(c).edit().putInt("installSession",id).putString("installTarget",pkg).apply();
                update("正在打开系统安装页");
                session.commit(result.getIntentSender());
                sent=true;
            }
        }finally{
            conn.disconnect();
            if(!sent && id>=0)try{pi.abandonSession(id);}catch(Exception ignored){}
        }
    }
    @Override public void onReceive(Context c,Intent i){
        int id=Bridge.prefs(c).getInt("installSession",-1);
        if(id<0 || i.getData()==null || !Integer.toString(id).equals(i.getData().getLastPathSegment()))return;
        int status=i.getIntExtra(PackageInstaller.EXTRA_STATUS,PackageInstaller.STATUS_FAILURE);
        current=Bridge.prefs(c).getString("installTarget",Bridge.TERM);
        String name=Bridge.X11.equals(current)?"Termux:X11":"Termux";
        working=false;
        if(status==PackageInstaller.STATUS_PENDING_USER_ACTION) {
            confirm=i.getParcelableExtra(Intent.EXTRA_INTENT);
            note=WAIT;
        }else{
            Bridge.prefs(c).edit().remove("installSession").remove("installTarget").apply();
            confirm=null;
            switch(status){
                case PackageInstaller.STATUS_SUCCESS:note=name+" 已装好";break;
                case PackageInstaller.STATUS_FAILURE_ABORTED:note="安装已取消，可以重试";break;
                case PackageInstaller.STATUS_FAILURE_STORAGE:note="手机空间不足，请腾出空间后重试";break;
                case PackageInstaller.STATUS_FAILURE_BLOCKED:note="系统拒绝了安装，请检查安装权限";break;
                case PackageInstaller.STATUS_FAILURE_CONFLICT:note="手机里有来源不同的 Termux 组件，请使用同一来源的版本";break;
                case PackageInstaller.STATUS_FAILURE_INCOMPATIBLE:note="系统提示 "+name+" 与此设备不兼容。请记下安卓版本和系统提示，核对组件来源";break;
                case PackageInstaller.STATUS_FAILURE_INVALID:note="系统无法识别 "+name+" 安装包。请重新下载或使用备用下载";break;
                default:note=name+" 没装成功，请重试或用备用下载";
            }
        }
        redraw();
    }
}
