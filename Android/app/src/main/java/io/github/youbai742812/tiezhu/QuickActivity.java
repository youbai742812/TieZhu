package io.github.youbai742812.tiezhu;

import android.os.*;
import android.view.*;

public final class QuickActivity extends Page {
    @Override protected void onCreate(Bundle state){
        super.onCreate(state);
        setFinishOnTouchOutside(true);
    }
    @Override protected void onResume(){
        super.onResume();
        if(!Bridge.active(Bridge.phase(this))||"stopping".equals(Bridge.phase(this))){
            toast("请先打开贴祝连接 QQ");finish();return;
        }
        if(chats==null || aNewGroup())showChats(false,true);
        else chats.resume();
    }
    private boolean aNewGroup(){return chats.group!=p.getLong("group",0);}
    @Override void options(){finish();}
}
