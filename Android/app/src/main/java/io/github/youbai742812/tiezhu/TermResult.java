package io.github.youbai742812.tiezhu;

import android.content.*;
import android.os.Bundle;
import java.lang.ref.WeakReference;
import java.util.List;

public final class TermResult extends BroadcastReceiver {
    static WeakReference<MainActivity> screen=new WeakReference<>(null);
    static void change(Context c,String state,String qr) {
        if(!state.equals(Bridge.phase(c))) Bridge.prefs(c).edit().putString("phase",state).apply();
        if(!Bridge.active(state))c.stopService(new Intent(c,PigService.class));
        MainActivity a=screen.get();
        if(a!=null)a.onStage(state,qr);
    }
    public void onReceive(Context c,Intent i){
        if(i.getData()==null)return;
        List<String> path=i.getData().getPathSegments();
        SharedPreferences p=Bridge.prefs(c);
        String old=Bridge.phase(c);
        if(path.size()!=3 || !path.get(0).equals(p.getString("run","")) || !Bridge.active(old))return;
        if(path.get(1).equals("connected"))return;
        Bundle result=i.getBundleExtra("result");
        if(result==null || result.getInt("err",-1)>0){change(c,"failed-permission",null);return;}
        String output=result.getString("stdout","").trim();
        String[] info=output.split("\n",2);
        String stage=info[0].trim();
        MainActivity active=screen.get();
        if(active!=null && path.get(1).equals("poll") && !stage.isEmpty())
            active.heartbeat.contact(android.os.SystemClock.elapsedRealtime());
        if(stage.equals("busy"))return;
        if(stage.equals("absent") || stage.equals("stopped")){
            if(old.equals("launch") && path.get(1).equals("poll") &&
                 System.currentTimeMillis()-p.getLong("start",0)<12000)return;
            change(c,stage.equals("absent")?"failed-lost":"stopped",null);return;
        }
        if(stage.startsWith("failed-")){change(c,stage,null);return;}
        if(result.getInt("exitCode",0)!=0){change(c,"failed-termux",null);return;}
        if(old.equals("stopping") && !path.get(1).equals("launch"))return;
        if(stage.matches("termux|ubuntu|ubuntu-repair|boot|libs|qq|nero(-download|-resume|-api|-import|-extract)?|x11|config|start|window|login|online|stopping|(proot|x11)-(tuna|bfsu|ustc|original)(-download)?|(proot|x11)-(download|install)|base-(tuna|bfsu|original|install)|(libs|qq)-(tuna|ustc|original|install)|qq-download"))
            change(c,stage,stage.equals("login")&&info.length>1?info[1].trim():null);
        else if(path.get(1).equals("launch"))change(c,"failed-termux",null);
    }
}
