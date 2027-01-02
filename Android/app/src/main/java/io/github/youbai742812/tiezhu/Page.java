package io.github.youbai742812.tiezhu;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.os.*;
import android.view.*;
import android.view.inputmethod.*;
import android.text.*;
import android.widget.*;
import java.util.function.*;

abstract class Page extends Activity {
    static final int BLUE=0xff2261e8, INK=0xff172d53, MUTED=0xff637796, WHITE=0xffffffff,
        SKY=0xffe7f0ff, BG=0xfff4f7ff, PINK=0xffffe8ef, ROSE=0xffb1325b, SLATE=0xffe7ebf5;
    static final int FULL=-1,FIT=-2;
    final Handler main=new Handler(Looper.getMainLooper());
    SharedPreferences p;
    FrameLayout frame;
    Chats chats;
    boolean visible;

    @Override protected void onCreate(Bundle b){
        super.onCreate(b);
        p=Bridge.prefs(this);
        getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN|
            WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        frame=new FrameLayout(this);
        frame.setFitsSystemWindows(true);
        frame.setOnApplyWindowInsetsListener((v,i)->{
            v.setPadding(i.getSystemWindowInsetLeft(),i.getSystemWindowInsetTop(),
                i.getSystemWindowInsetRight(),i.getSystemWindowInsetBottom());
            return i.consumeSystemWindowInsets();
        });
        setContentView(frame);
    }
    @Override protected void onResume(){
        super.onResume(); visible=true; PigService.page(1);
    }
    @Override protected void onPause(){
        visible=false; PigService.page(-1);super.onPause();
    }
    @Override protected void onDestroy(){
        main.removeCallbacksAndMessages(null);
        chats=null;
        super.onDestroy();
    }
    boolean live(){return !isFinishing() && !isDestroyed();}
    int dp(int value){return Math.round(getResources().getDisplayMetrics().density*value);}
    int width(){return getResources().getDisplayMetrics().widthPixels;}
    void hideKeys(){
        View v=getCurrentFocus();
        if(v!=null){getSystemService(InputMethodManager.class).hideSoftInputFromWindow(v.getWindowToken(),0);v.clearFocus();}
    }
    void toast(String msg){if(live())Toast.makeText(this,msg,Toast.LENGTH_SHORT).show();}
    GradientDrawable round(int color,int radius){
        GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(radius));return d;
    }
    void gradient(View v,int from,int to,int radius){
        GradientDrawable d=new GradientDrawable(GradientDrawable.Orientation.TL_BR,new int[]{from,to});
        d.setCornerRadius(dp(radius));v.setBackground(d);
    }
    LinearLayout box(boolean row){
        LinearLayout l=new LinearLayout(this);
        l.setOrientation(row?LinearLayout.HORIZONTAL:LinearLayout.VERTICAL);
        l.setGravity(row?Gravity.CENTER_VERTICAL:Gravity.START);
        return l;
    }
    LinearLayout card(){
        LinearLayout l=box(false); l.setBackground(round(WHITE,22));pad(l,17,16);
        l.setElevation(dp(1));return l;
    }
    void pad(View v,int x,int y){v.setPadding(dp(x),dp(y),dp(x),dp(y));}
    <T extends View> T put(LinearLayout l,T v,int w,int h,int top,float weight){
        LinearLayout.LayoutParams params=new LinearLayout.LayoutParams(w,h,weight);
        params.topMargin=dp(top);l.addView(v,params);return v;
    }
    <T extends View> T add(LinearLayout l,T v,int top){return put(l,v,FULL,FIT,top,0);}
    <T extends View> T side(LinearLayout l,T v){return put(l,v,FIT,FIT,0,0);}
    <T extends View> T flex(LinearLayout l,T v){return put(l,v,0,FIT,0,1);}
    void gap(LinearLayout l,int units){put(l,new Space(this),dp(units),dp(1),0,0);}
    TextView txt(String value,int size,int color,boolean bold){
        TextView t=new TextView(this);
        t.setTextColor(color);t.setTextSize(size);t.setText(value);t.setIncludeFontPadding(false);
        t.setLineSpacing(dp(1),1.05f);if(bold)t.setTypeface(Typeface.DEFAULT,Typeface.BOLD);
        return t;
    }
    TextView title(String value){return txt(value,19,INK,true);}
    TextView hint(String value){return txt(value,14,MUTED,false);}
    TextView cut(TextView view,int lines){
        view.setMaxLines(lines);view.setEllipsize(TextUtils.TruncateAt.END);return view;
    }
    void paint(TextView t,int bg,int color,int radius){
        t.setTextColor(color);
        t.setBackground(new RippleDrawable(android.content.res.ColorStateList.valueOf(0x221e4488),
            round(bg,radius),null));
    }
    TextView btn(String label,int bg,int color,Runnable click) {
        TextView t=txt(label,14,color,true);
        t.setGravity(Gravity.CENTER);t.setMinHeight(dp(44));pad(t,13,9);
        t.setFocusable(true);paint(t,bg,color,15);t.setOnClickListener(v->click.run());return t;
    }
    TextView action(String label,Runnable click) {
        TextView t=btn(label,BLUE,WHITE,click);t.setTextSize(16);t.setMinHeight(dp(52));return t;
    }
    TextView minor(String label,Runnable click){return btn(label,SKY,BLUE,click);}
    ImageView picture(int id){
        ImageView v=new ImageView(this);v.setImageResource(id);v.setScaleType(ImageView.ScaleType.FIT_CENTER);return v;
    }
    void bounce(View v){
        v.animate().cancel(); v.animate().translationY(-dp(8)).rotation(-7).setDuration(140)
            .withEndAction(()->v.animate().translationY(0).rotation(0).setDuration(350)
            .setInterpolator(new android.view.animation.OvershootInterpolator(2.1f)).start()).start();
    }
    EditText field(String placeholder,boolean digits) {
        EditText e=new EditText(this);
        e.setInputType(digits?InputType.TYPE_CLASS_NUMBER:
            InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        e.setSingleLine(true);e.setHint(placeholder);e.setTextSize(15);
        e.setFilters(new InputFilter[]{new InputFilter.LengthFilter(digits?12:80)});
        e.setTextColor(INK);e.setHintTextColor(MUTED);
        e.setBackground(round(0xffeff4fd,15));pad(e,14,12);
        e.setMinimumHeight(dp(48));e.setImeOptions(EditorInfo.IME_ACTION_DONE|EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING);
        e.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
        return e;
    }
    void watch(EditText input,Consumer<String> fn){
        input.addTextChangedListener(new TextWatcher(){
            public void beforeTextChanged(CharSequence t,int s,int c,int a){}
            public void onTextChanged(CharSequence t,int s,int b,int c){fn.accept(t.toString().trim());}
            public void afterTextChanged(Editable e){}
        });
    }
    void root(View content,boolean compact) {
        frame.removeAllViews();
        FrameLayout.LayoutParams params=new FrameLayout.LayoutParams(
            Math.min(width(),dp(600)),FULL,Gravity.CENTER_HORIZONTAL);
        if(compact){
            params.gravity=Gravity.BOTTOM|Gravity.CENTER_HORIZONTAL;
            params.height=Math.min((int)(getResources().getDisplayMetrics().heightPixels*0.72f),dp(720));
            frame.setOnClickListener(v->finish());
            content.setClickable(true);
            content.setBackground(round(BG,26));
        }
        frame.addView(content,params);
    }
    void dialog(String heading,String message) {
        if(live())new AlertDialog.Builder(this).setTitle(heading).setMessage(message)
            .setPositiveButton("知道了",null).show();
    }
    void showChats(boolean demo,boolean compact){
        hideKeys();
        chats=new Chats(this,demo,compact);
        chats.show();
    }
    abstract void options();
}
