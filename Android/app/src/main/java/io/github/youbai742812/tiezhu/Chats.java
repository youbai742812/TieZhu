package io.github.youbai742812.tiezhu;

import android.app.*;
import android.content.*;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.text.SimpleDateFormat;
import static io.github.youbai742812.tiezhu.Page.*;

final class Chats {
    private final Page a;
    final boolean demo, compact;
    final OneBot bot;
    final String account;
    long group, before, updated;
    String groupName;
    final List<OneBot.Line> lines=new ArrayList<>();
    final Set<String> marks;
    final List<OneBot.Group> groups=new ArrayList<>();
    static final AtomicBoolean reacting=new AtomicBoolean();
    boolean busy, loadingGroups, older=true;
    int revision;
    TextView groupText,groupID,status,reload,select;
    ScrollView scroll;
    LinearLayout rows;
    EditText search;
    String filter="";
    Reaction face;
    TextView choose;

    Chats(Page activity,boolean demo,boolean compact){
        a=activity;this.demo=demo;this.compact=compact;
        if(!Reaction.loaded)try{Reaction.load(a.getAssets().open("catalog.tsv"));}
        catch(java.io.IOException e){a.toast("表情目录暂时无法打开，先用㊗️");}
        bot=demo?null:Bridge.api(a);
        account=demo?"sample":bot.uin;
        face=demo?Reaction.ALL[0]:Reaction.find(a.p.getString("reaction","12951"));
        marks=demo?new HashSet<>():Bridge.marked;
        group=demo?10001:a.p.getLong("group",0);
        groupName=demo?"周四吃什么":a.p.getString("groupName","");
    }
    boolean current(){return a.live() && a.chats==this;}
    void show(){
        LinearLayout l=a.box(false);a.pad(l,compact?12:16,compact?10:16);
        a.root(l,compact);
        LinearLayout bar=a.add(l,a.box(true),0);
        ImageView pic=a.picture(R.drawable.pig);
        a.put(bar,pic,a.dp(compact?36:48),a.dp(compact?36:48),0,0);
        pic.setOnClickListener(v->a.bounce(v));
        a.gap(bar,9);
        LinearLayout heading=a.flex(bar,a.box(false));
        a.add(heading,a.txt(compact?"贴祝 2.0":"今天，贴什么？",compact?18:23,INK,true),0);
        a.add(heading,a.cut(a.txt(demo?"模拟体验  ·  不连接 QQ":"QQ  "+account,12,demo?ROSE:MUTED,false),1),4);
        a.side(bar,a.btn(demo?"退出体验":compact?"收起":"菜单",WHITE,BLUE,a::options));
        LinearLayout groupBar=a.add(l,a.box(true),compact?8:15);
        a.gradient(groupBar,0xffe3f2ff,0xffdce6ff,19);a.pad(groupBar,12,10);
        LinearLayout info=a.flex(groupBar,a.box(false));
        groupText=a.add(info,a.cut(a.txt("",16,INK,true),1),0);
        groupID=a.add(info,a.cut(a.txt("",12,MUTED,false),1),5);
        info.setOnClickListener(v->picker());
        a.gap(groupBar,5);
        select=a.side(groupBar,a.btn("换群",WHITE,BLUE,this::picker));
        a.gap(groupBar,6);
        reload=a.side(groupBar,a.btn("刷新",BLUE,WHITE,()->load(false)));
        LinearLayout tools=a.add(l,a.box(true),compact?6:10);
        search=a.flex(tools,a.field("搜昵称、QQ 号或消息",false));
        a.gap(tools,7);
        choose=a.side(tools,a.btn("",INK,WHITE,this::chooseFace));
        a.pad(choose,11,8);updateFace();
        search.setBackground(a.round(WHITE,14));
        a.watch(search,q->{filter=q;render();});
        search.setOnEditorActionListener((v,id,e)->{a.hideKeys();return true;});
        status=a.add(l,a.txt("",12,MUTED,false),8);
        a.pad(status,4,1);
        scroll=new ScrollView(a);
        scroll.setVerticalScrollBarEnabled(false);
        rows=a.box(false);
        scroll.addView(rows,new ScrollView.LayoutParams(FULL,FIT));
        a.put(l,scroll,FULL,0,1,1);
        if(group>0)load(false);
        else{
            caption();status.setText("选群后才会读取最近的消息");
            ImageView intro=a.picture(R.drawable.pod);
            a.put(rows,intro,FULL,a.dp(148),20,0);
            a.add(rows,a.action("选择 QQ 群",this::picker),10);
        }
    }
    void caption(){
        groupText.setText(group==0?"还没选群":groupName.isEmpty()?"群 "+group:groupName);
        groupID.setText(group==0?"支持搜索群名或手动填群号":demo?"本地示例群":"群号  "+group);
        select.setText(group==0?"选群":"换群");
        reload.setVisibility(group==0?View.GONE:View.VISIBLE);
        search.setVisibility(group==0?View.GONE:View.VISIBLE);
    }
    void updateFace(){
        choose.setText((face.qq && face.name.length()>3?face.name.substring(0,3)+"…":face.glyph)+"  换表情 ▾");
        choose.setContentDescription("当前是"+face.name+"，选择回应表情");
    }
    void chooseFace(){
        if(!current()||reacting.get()){a.toast("正等 QQ 确认");return;}
        a.hideKeys();
        LinearLayout panel=a.box(false);a.pad(panel,14,12);
        LinearLayout head=a.add(panel,a.box(true),0);
        a.flex(head,a.title("这次贴什么？"));
        TextView close=a.side(head,a.btn("关闭",WHITE,MUTED,()->{}));
        EditText query=a.add(panel,a.field("搜名称、编号，或粘贴单个 Emoji",false),5);
        LinearLayout tabs=a.add(panel,a.box(true),7);
        TextView hint=a.add(panel,a.hint(""),6);
        GridView grid=new GridView(a);
        grid.setNumColumns(a.width()>a.dp(530)?5:3);
        grid.setHorizontalSpacing(a.dp(6));grid.setVerticalSpacing(a.dp(6));
        grid.setStretchMode(GridView.STRETCH_COLUMN_WIDTH);grid.setGravity(Gravity.CENTER);
        grid.setDrawSelectorOnTop(false);grid.setVerticalScrollBarEnabled(true);
        a.put(panel,grid,FULL,0,9,1);
        AlertDialog dialog=new AlertDialog.Builder(a).setView(panel).create();
        close.setOnClickListener(v->dialog.dismiss());
        final String[] keys={"C","A","E","Q"},titles={"常用","动物","Emoji","QQ 表情"};
        TextView[] labels=new TextView[keys.length];
        class Menu extends BaseAdapter {
            int tab=0;
            List<Reaction> choices=Collections.emptyList();
            void refresh(){
                String q=query.getText().toString().trim();
                choices=Reaction.results(keys[tab],q);
                for(int n=0;n<keys.length;n++){
                    boolean on=q.isEmpty() && tab==n;
                    a.paint(labels[n],on?BLUE:SKY,on?WHITE:BLUE,13);
                }
                hint.setText(choices.isEmpty()?"没找到。试试搜「猪」，或贴入一个独立表情。":
                    q.isEmpty()?"选好再点消息。能否贴上由 QQ 决定。":"全库搜索 · "+choices.size()+" 个结果，试贴可能不被 QQ 接受");
                notifyDataSetChanged();grid.setSelection(0);
            }
            public int getCount(){return choices.size();}
            public Reaction getItem(int n){return choices.get(n);}
            public long getItemId(int n){return Long.parseLong(getItem(n).id);}
            public View getView(int pos,View convert,ViewGroup parent){
                LinearLayout tile=(LinearLayout)convert;
                if(tile==null){
                    tile=a.box(false);tile.setGravity(Gravity.CENTER);a.pad(tile,2,4);
                    tile.setMinimumHeight(a.dp(69));
                    TextView glyph=a.add(tile,a.txt("",22,INK,false),0);glyph.setGravity(Gravity.CENTER);
                    ImageView pig=a.picture(R.drawable.pig);a.put(tile,pig,a.dp(32),a.dp(32),0,0);
                    TextView name=a.add(tile,a.cut(a.txt("",13,INK,true),1),2);name.setGravity(Gravity.CENTER);
                }
                Reaction c=getItem(pos);
                boolean on=face.id.equals(c.id),bigPig=c.id.equals("128022");
                tile.setBackground(a.round(on?BLUE:c.qq?0xfff0edff:SKY,14));
                tile.setContentDescription(c.name+"，"+(c.qq?"QQ 表情 ":"Emoji ")+c.id+(c.experimental?"，试贴":"")+(on?"，已选中":""));
                TextView icon=(TextView)tile.getChildAt(0);
                icon.setVisibility(bigPig?View.GONE:View.VISIBLE);
                tile.getChildAt(1).setVisibility(bigPig?View.VISIBLE:View.GONE);
                icon.setTextColor(on?WHITE:c.qq?0xff6053ae:INK);
                icon.setTextSize(c.qq?12:23);icon.setText(c.qq?"QQ · "+c.id:c.glyph);
                TextView label=(TextView)tile.getChildAt(2);
                label.setTextColor(on?WHITE:INK);
                label.setText(c.name+(c.experimental?" · 试贴":""));
                return tile;
            }
        }
        Menu menu=new Menu();
        for(int n=0;n<keys.length;n++){
            final int tab=n;
            if(n>0)a.gap(tabs,4);
            labels[n]=a.flex(tabs,a.btn(titles[n],SKY,BLUE,()->{
                menu.tab=tab;
                if(query.length()>0)query.setText("");else menu.refresh();
                grid.requestFocus();
                android.view.inputmethod.InputMethodManager im=a.getSystemService(android.view.inputmethod.InputMethodManager.class);
                im.hideSoftInputFromWindow(query.getWindowToken(),0);
            }));
            a.pad(labels[n],1,3);labels[n].setTextSize(13);labels[n].setMinHeight(a.dp(38));
        }
        grid.setAdapter(menu);
        grid.setOnItemClickListener((p,v,pos,id)->{
            if(!current()||reacting.get()||pos<0||pos>=menu.getCount())return;
            face=menu.getItem(pos);
            if(!demo)a.p.edit().putString("reaction",face.id).apply();
            updateFace();dialog.dismiss();render();a.bounce(choose);
            if(face.experimental)a.toast("已选试贴，QQ 可能不支持这款");
        });
        a.watch(query,s->menu.refresh());menu.refresh();
        dialog.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE | WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN);
        dialog.show();
        android.util.DisplayMetrics metrics=a.getResources().getDisplayMetrics();
        dialog.getWindow().setLayout(Math.min(a.dp(580),metrics.widthPixels-a.dp(12)),Math.min(a.dp(584),(int)(metrics.heightPixels*0.88)));
    }
    void resume(){
        if(!demo){
            face=Reaction.find(a.p.getString("reaction","12951"));
            updateFace();
            if(!busy && !reacting.get())render();
        }
        if(!demo && !busy && filter.isEmpty() && group>0 &&
            SystemClock.elapsedRealtime()-updated>14000 && !reacting.get())load(false);
    }
    void pick(OneBot.Group g){
        if(reacting.get()){a.toast("正等 QQ 确认，请稍等");return;}
        revision++;busy=false;
        group=g.id;groupName=g.name;
        if(!demo)a.p.edit().putLong("group",group).putString("groupName",groupName).apply();
        search.setText("");lines.clear();rows.removeAllViews();a.hideKeys();
        load(false);
    }
    void picker(){
        if(reacting.get()){a.toast("正在处理回应");return;}
        a.hideKeys();
        LinearLayout panel=a.box(false);a.pad(panel,16,15);
        a.add(panel,a.title("选一个群"),2);
        EditText input=a.add(panel,a.field("搜索群名，或输入完整群号",false),13);
        TextView prompt=a.add(panel,a.hint("正在读取群列表…"),9);
        TextView manual=a.add(panel,a.minor("打开这个群",()->{}),8);
        manual.setVisibility(View.GONE);
        ListView list=new ListView(a);
        list.setDivider(null);
        a.put(panel,list,FULL,Math.min(a.dp(340),a.getResources().getDisplayMetrics().heightPixels/3),4,0);
        AlertDialog dialog=new AlertDialog.Builder(a).setView(panel).setNegativeButton("取消",null).create();
        List<OneBot.Group> matches=new ArrayList<>();
        BaseAdapter adapter=new BaseAdapter(){
            public int getCount(){return matches.size();}
            public Object getItem(int i){return matches.get(i);}
            public long getItemId(int i){return matches.get(i).id;}
            public View getView(int i,View view,ViewGroup parent){
                OneBot.Group g=matches.get(i);
                LinearLayout entry=a.box(false);a.pad(entry,6,10);
                a.add(entry,a.cut(a.txt(g.name,16,g.id==group?BLUE:INK,true),1),0);
                a.add(entry,a.txt(g.id+(g.id==group?"   ·   当前群":""),13,MUTED,false),4);
                return entry;
            }
        };
        list.setAdapter(adapter);
        Runnable filterGroups=()->{
            if(!current()||!dialog.isShowing())return;
            String q=input.getText().toString().trim().toLowerCase(Locale.ROOT);
            matches.clear();
            for(OneBot.Group g:groups)
                if(g.name.toLowerCase(Locale.ROOT).contains(q)||Long.toString(g.id).contains(q))matches.add(g);
            adapter.notifyDataSetChanged();
            manual.setVisibility(!demo && OneBot.number(q)?View.VISIBLE:View.GONE);
            manual.setText("打开群  "+q);
            prompt.setText(loadingGroups?"正在读群列表，也可以直接填群号":
                matches.isEmpty()?demo?"没有匹配的示例群":"没找到？可以直接输入完整群号":"点群名查看最近的消息");
        };
        a.watch(input,q->filterGroups.run());
        list.setOnItemClickListener((v,row,i,id)->{dialog.dismiss();pick(matches.get(i));});
        manual.setOnClickListener(v->{
            String value=input.getText().toString().trim();
            if(!demo && OneBot.number(value)){dialog.dismiss();pick(new OneBot.Group(Long.parseLong(value),""));}
        });
        input.setOnEditorActionListener((v,k,e)->{
            if(manual.getVisibility()==View.VISIBLE)manual.performClick();
            else if(matches.size()==1){dialog.dismiss();pick(matches.get(0));}
            return true;
        });
        dialog.show();
        if(demo){
            groups.clear();
            groups.add(new OneBot.Group(10001,"周四吃什么"));groups.add(new OneBot.Group(10002,"宿舍开黑群"));
        }else if(groups.isEmpty()){
            loadingGroups=true;
            Bridge.worker.execute(()->{
                List<OneBot.Group> got=new ArrayList<>();
                try{got.addAll(bot.groups());}catch(Exception ignored){}
                a.main.post(()->{
                    if(!current())return;
                    loadingGroups=false;groups.clear();groups.addAll(got);filterGroups.run();
                });
            });
        }
        filterGroups.run();
    }
    List<OneBot.Line> sample(){
        String[][] mock=group==10001?new String[][]{
            {"小林","疯狂星期四，V 我 50"},{"阿圆","我已经把 0 转过去了，剩下的 5 你自己想办法"},
            {"小猪","[图片]"},{"阿彬","有没有人拼个全家桶？"},{"群主","今天才星期三啊"}}
            :new String[][]{{"老张","来个辅助，四等一"},{"小刘","等我两分钟"},{"路过的室友","上把你也是这么说的"}};
        List<OneBot.Line> got=new ArrayList<>();
        for(int i=0;i<mock.length;i++)
            got.add(new OneBot.Line(i+1,group,0,System.currentTimeMillis()/1000-60*i,
                mock[i][0],mock[i][1],""));
        return got;
    }
    void load(boolean more){
        if(!current() || busy || reacting.get() || group==0)return;
        caption();
        int request=++revision;
        long currentGroup=group, cursor=more?before:0;
        if(demo){lines.clear();lines.addAll(sample());older=false;render();scroll.scrollTo(0,0);return;}
        busy=true;status.setTextColor(MUTED);status.setText(more?"正在加载更早的消息…":"正在读最近的群消息…");
        reload.setEnabled(false);reload.setAlpha(0.5f);
        Bridge.worker.execute(()->{
            List<OneBot.Line> got=new ArrayList<>();
            String problem="";
            try{got.addAll(bot.recent(currentGroup,cursor));}
            catch(OneBot.Issue e){problem=e.getMessage();}
            catch(Exception e){problem="连不上本机 QQ，请检查 Termux 或重新启动";}
            final String error=problem;
            a.main.post(()->{
                if(!current() || revision!=request)return;
                busy=false;updated=SystemClock.elapsedRealtime();
                reload.setEnabled(true);reload.setAlpha(1f);
                if(!error.isEmpty()){
                    status.setTextColor(ROSE);status.setText(error);
                    if(lines.isEmpty()){
                        rows.removeAllViews();a.add(rows,a.minor("重试",()->load(false)),16);
                        if(!compact)a.add(rows,a.btn("连接设置",WHITE,BLUE,a::options),9);
                    }
                    return;
                }
                if(!more){lines.clear();before=Long.MAX_VALUE;}
                Set<Long> ids=new HashSet<>();for(OneBot.Line l:lines)ids.add(l.id);
                boolean added=false;
                for(OneBot.Line l:got)if(ids.add(l.id)){
                    lines.add(l);added=true;if(l.seq>0)before=Math.min(before,l.seq);
                }
                older=added && before<Long.MAX_VALUE && before>1 && lines.size()<180 && (cursor==0 || cursor>before);
                render();
                if(!more)scroll.scrollTo(0,0);
            });
        });
    }
    void render(){
        if(rows==null || !current() || group==0)return;
        rows.removeAllViews();
        int shown=0;
        long today=System.currentTimeMillis();
        SimpleDateFormat time=new SimpleDateFormat("HH:mm",Locale.CHINA);
        SimpleDateFormat date=new SimpleDateFormat("MM/dd HH:mm",Locale.CHINA);
        for(OneBot.Line line:lines){
            if(!line.matches(filter))continue;
            shown++;
            LinearLayout row=a.add(rows,a.box(true),9);
            row.setBackground(a.round(WHITE,18));a.pad(row,13,13);
            LinearLayout body=a.flex(row,a.box(false));
            LinearLayout top=a.add(body,a.box(true),0);
            a.flex(top,a.cut(a.txt(line.name,13,BLUE,true),1));
            a.gap(top,5);
            if(line.time>0)a.side(top,a.txt((today-line.time*1000<86400000?time:date).format(new Date(line.time*1000)),11,MUTED,false));
            TextView content=a.add(body,a.cut(a.txt(line.text,16,INK,false),3),6);
            body.setOnClickListener(v->{
                if(content.getMaxLines()==3)content.setMaxLines(100);else content.setMaxLines(3);
            });
            StringBuilder stamps=new StringBuilder();
            String prefix=line.key(account)+"/";
            synchronized(marks){
                for(String key:marks)if(key.startsWith(prefix))stamps.append(Reaction.find(key.substring(prefix.length())).glyph).append(" ");
            }
            if(stamps.length()>0)a.add(body,a.txt(stamps.toString().trim(),16,BLUE,false),6);
            a.gap(row,10);
            TextView react=a.side(row,a.btn("",SKY,BLUE,()->{}));a.pad(react,9,8);
            react.setMinWidth(a.dp(62));
            button(react,line);
            react.setOnClickListener(v->react(line,face,!marks.contains(face.key(account,line)),react));
            react.setOnLongClickListener(v->{
                Reaction selected=face;
                new AlertDialog.Builder(a).setTitle("撤下这条消息上的 "+selected.glyph+"？")
                    .setMessage(line.name+"  ·  "+line.text.substring(0,Math.min(70,line.text.length())))
                    .setPositiveButton("撤下",(d,w)->react(line,selected,false,react)).setNegativeButton("取消",null).show();
                return true;
            });
        }
        if(!busy){
            status.setTextColor(MUTED);
            status.setText(filter.isEmpty()?"点右侧贴上，再点撤下   ·   长按撤下以前贴的":"找到 "+shown+" 条消息");
        }
        if(shown==0){
            TextView t=a.add(rows,a.hint(filter.isEmpty()?"还没读到消息，点刷新再试试":"没找到，换个词搜搜"),28);
            t.setGravity(Gravity.CENTER);
        }
        if(older && !lines.isEmpty())a.add(rows,a.btn("再往前看看",SKY,BLUE,()->load(true)),12);
    }
    void button(TextView b,OneBot.Line line){
        boolean on=marks.contains(face.key(account,line));
        b.setMaxWidth(a.dp(100));b.setMaxLines(2);b.setEllipsize(android.text.TextUtils.TruncateAt.END);
        b.setText(on?face.glyph+" 撤下":face.glyph);b.setTextSize(face.qq?13:on?14:21);
        a.paint(b,on?PINK:SKY,on?ROSE:BLUE,15);
        b.setContentDescription((on?"撤下":"贴上")+face.name+"，"+line.name+"的消息");
        b.setEnabled(true);
    }
    void react(OneBot.Line line,Reaction choice,boolean add,TextView button){
        if(!current() || group!=line.group || busy || !lines.contains(line))return;
        if(demo){
            mark(line,choice,add);render();a.bounce(choose);
            a.toast((add?"模拟已贴 ":"模拟已撤下 ")+choice.glyph);return;
        }
        if(!Bridge.active(Bridge.phase(a)) || Bridge.phase(a).equals("stopping")){a.toast("服务已停止");return;}
        if(!reacting.compareAndSet(false,true)){a.toast("正等 QQ 确认");return;}
        final long selected=group;
        button.setEnabled(false);button.setText("…");choose.setEnabled(false);
        Bridge.worker.execute(()->{
            String message="";
            try{
                if(a.p.getLong("group",0)!=selected)throw new OneBot.Issue("已换群，请刷新");
                bot.react(selected,line,choice,add);
                mark(line,choice,add);
            }catch(OneBot.Issue e){message=e.getMessage();}
            catch(Exception e){message="没收到 QQ 确认，先到群里看一下";}
            String result=message;
            reacting.set(false);
            a.main.post(()->{
                if(!current())return;
                choose.setEnabled(true);
                if(selected!=group)return;
                render();
                if(!result.isEmpty()){a.toast(result);status.setTextColor(ROSE);status.setText(result);return;}
                a.bounce(choose);
                status.setTextColor(BLUE);status.setText(add?"已贴 "+choice.glyph+"  ·  再点撤下，换一个还能贴":"已撤下 "+choice.glyph);
            });
        });
    }
    void mark(OneBot.Line line,Reaction choice,boolean add){
        if(add)marks.add(choice.key(account,line));else marks.remove(choice.key(account,line));
    }
}
