package io.github.youbai742812.tiezhu;

import android.app.*;
import android.content.*;
import android.content.res.Configuration;
import android.graphics.*;
import android.os.*;
import android.provider.Settings;
import android.view.*;
import android.widget.*;

public final class PigService extends Service {
    static final String CHANNEL="quick_pig";
    private static PigService service;
    private static int pages;
    private WindowManager manager;
    private WindowManager.LayoutParams layout;
    private ImageView icon;
    private int size;
    private int width,height;
    private final Handler ui=new Handler(Looper.getMainLooper());
    private final Runnable longPress=()->{
        if(icon!=null){
            icon.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
            pressed=false;stopSelf();
        }
    };
    private float startX,startY;
    private int prevX,prevY;
    private boolean pressed,moving;
    static boolean started(){return service!=null;}
    static void page(int delta){
        pages=Math.max(0,pages+delta);
        if(service!=null && service.icon!=null)
            service.icon.setVisibility(pages==0?View.VISIBLE:View.GONE);
    }
    @Override public IBinder onBind(Intent i){return null;}
    @Override public int onStartCommand(Intent intent,int flags,int id){
        if(intent!=null && "close".equals(intent.getAction())){stopSelf();return START_NOT_STICKY;}
        if(service!=null)return START_NOT_STICKY;
        try{
            NotificationManager n=getSystemService(NotificationManager.class);
            n.createNotificationChannel(new NotificationChannel(CHANNEL,"悬浮祝宝",NotificationManager.IMPORTANCE_LOW));
            PendingIntent close=PendingIntent.getService(this,1,new Intent(this,PigService.class)
                .setAction("close"),PendingIntent.FLAG_IMMUTABLE);
            PendingIntent open=PendingIntent.getActivity(this,2,new Intent(this,MainActivity.class),
                PendingIntent.FLAG_IMMUTABLE);
            Notification note=new Notification.Builder(this,CHANNEL).setContentTitle("悬浮祝宝")
                .setSmallIcon(R.drawable.notification).setContentText("点小猪选消息，长按关闭悬浮窗")
                .setOngoing(true).setContentIntent(open)
                .addAction(new Notification.Action.Builder((android.graphics.drawable.Icon)null,"关闭祝宝",close).build()).build();
            startForeground(18,note);
            if(!Settings.canDrawOverlays(this)||!Bridge.active(Bridge.phase(this))){stopSelf();return START_NOT_STICKY;}
            manager=getSystemService(WindowManager.class);
            size=dp(60);
            limits();
            icon=new ImageView(this);icon.setImageResource(R.drawable.pod);icon.setContentDescription("贴祝，长按关闭");
            icon.setScaleType(ImageView.ScaleType.FIT_CENTER);
            layout=new WindowManager.LayoutParams(size,size,WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE|WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
                PixelFormat.TRANSLUCENT);
            layout.gravity=Gravity.TOP|Gravity.LEFT;
            layout.x=Bridge.prefs(this).getBoolean("left",false)?0:width;
            layout.y=Math.max(0,Math.min(height,Bridge.prefs(this).getInt("y",height/2)));
            icon.setVisibility(pages==0?View.VISIBLE:View.GONE);
            icon.setOnTouchListener(this::drag);
            icon.setOnClickListener(v->{
                try{startActivity(new Intent(this,QuickActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));}
                catch(Exception e){Toast.makeText(this,"请允许贴祝在后台打开弹窗",Toast.LENGTH_SHORT).show();}
            });
            manager.addView(icon,layout);
            service=this;
        } catch(Exception e){
            Toast.makeText(this,"无法显示祝宝，请检查悬浮窗权限",Toast.LENGTH_SHORT).show();
            stopSelf();
        }
        return START_NOT_STICKY;
    }
    int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
    void limits(){
        width=Math.max(0,getResources().getDisplayMetrics().widthPixels-size);
        height=Math.max(0,getResources().getDisplayMetrics().heightPixels-size-dp(54));
    }
    void move(int x,int y){
        layout.x=Math.min(width,Math.max(0,x));layout.y=Math.min(height,Math.max(0,y));
        try{manager.updateViewLayout(icon,layout);}catch(Exception e){stopSelf();}
    }
    @Override public void onConfigurationChanged(Configuration config){
        super.onConfigurationChanged(config);
        if(icon!=null && layout!=null){
            limits();move(Bridge.prefs(this).getBoolean("left",false)?0:width,layout.y);
        }
    }
    boolean drag(View v,MotionEvent e){
        int dx=(int)(e.getRawX()-startX),dy=(int)(e.getRawY()-startY);
        switch(e.getActionMasked()){
            case MotionEvent.ACTION_DOWN:
                pressed=true;moving=false;startX=e.getRawX();startY=e.getRawY();
                prevX=layout.x;prevY=layout.y;ui.postDelayed(longPress,650);break;
            case MotionEvent.ACTION_MOVE:
                if(!pressed)return true;
                if(Math.abs(dx)+Math.abs(dy)>dp(7)){moving=true;ui.removeCallbacks(longPress);}
                if(moving)move(prevX+dx,prevY+dy);break;
            case MotionEvent.ACTION_UP:
                ui.removeCallbacks(longPress);
                if(!pressed)return true;
                pressed=false;
                if(moving){
                    boolean left=layout.x<width/2;
                    move(left?0:width,layout.y);
                    Bridge.prefs(this).edit().putBoolean("left",left).putInt("y",layout.y).apply();
                }else v.performClick();
                break;
            case MotionEvent.ACTION_CANCEL:
                pressed=false;ui.removeCallbacks(longPress);break;
        }
        return true;
    }
    @Override public void onDestroy(){
        ui.removeCallbacksAndMessages(null);
        if(icon!=null && icon.isAttachedToWindow())try{manager.removeView(icon);}catch(Exception ignored){}
        service=null;icon=null;stopForeground(STOP_FOREGROUND_REMOVE);super.onDestroy();
    }
}
