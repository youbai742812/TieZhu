package io.github.youbai742812.tiezhu;

import java.io.*;
import java.net.*;
import java.util.*;
import java.nio.charset.StandardCharsets;
import org.json.*;

/** One account per client. Never resolve a hostname or follow redirects. */
final class OneBot {
    final String uin;
    private final int port;
    private final String token;
    static final class Issue extends IOException {
        Issue(String reason) { super(reason); }
    }
    static final class Group {
        final long id;
        final String name;
        Group(long id, String name) { this.id = id; this.name = name; }
    }
    static final class Line {
        final long id, group, seq, time;
        final String name, text, from;
        Line(long id, long group, long seq, long time, String name, String text, String from) {
            this.id=id; this.group=group; this.seq=seq; this.time=time;
            this.name=name; this.text=text; this.from=from;
        }
        String key(String who) { return who+"/"+group+"/"+id; }
        boolean matches(String q) {
            return (name+"\n"+text+"\n"+from).toLowerCase(Locale.ROOT).contains(q.toLowerCase(Locale.ROOT));
        }
    }

    static boolean number(String value) { return value != null && value.matches("[1-9][0-9]{4,11}"); }
    OneBot(String uin, int port, String token) {
        if (!number(uin) || port < 1024 || port > 65535 || !token.matches("[a-f0-9]{64}"))
            throw new IllegalArgumentException("本机连接参数无效");
        this.uin=uin; this.port=port; this.token=token;
    }
    private Object call(String action, JSONObject body, String problem) throws Exception {
        HttpURLConnection c = (HttpURLConnection)new URL("http://127.0.0.1:"+port+"/"+action)
            .openConnection(Proxy.NO_PROXY);
        try {
            c.setInstanceFollowRedirects(false);
            c.setConnectTimeout(1700);
            c.setReadTimeout(action.equals("get_login_info") ? 3200 : 22000);
            c.setUseCaches(false);
            c.setRequestMethod("POST");
            c.setRequestProperty("Content-Type","application/json; charset=utf-8");
            c.setRequestProperty("Authorization","Bearer "+token);
            c.setDoOutput(true);
            byte[] bodyBytes = body.toString().getBytes(StandardCharsets.UTF_8);
            c.setFixedLengthStreamingMode(bodyBytes.length);
            try(OutputStream out=c.getOutputStream()){out.write(bodyBytes);}
            int status=c.getResponseCode();
            if (status==401 || status==403) throw new Issue("本机连接授权失效，请停止服务再启动");
            if (status!=200) throw new Issue(problem+"（HTTP "+status+"）");
            StringBuilder buf=new StringBuilder();
            try (Reader r=new InputStreamReader(c.getInputStream(), StandardCharsets.UTF_8)) {
                char[] ch=new char[8192]; int n;
                while ((n=r.read(ch))!=-1) {
                    buf.append(ch,0,n);
                    if(buf.length()>8000000) throw new Issue("这批消息太长，稍后再试");
                }
            }
            JSONObject result=new JSONObject(buf.toString());
            if(!"ok".equals(result.optString("status")) || result.optInt("retcode",-1)!=0)
                throw new Issue(problem+"（"+result.optInt("retcode",-1)+"）");
            return result.opt("data");
        } finally { c.disconnect(); }
    }
    void check() throws Exception {
        Object me=call("get_login_info",new JSONObject(),"QQ 暂未登录");
        if(!(me instanceof JSONObject) || !uin.equals(((JSONObject)me).optString("user_id")))
            throw new Issue("登录的 QQ 号和填写的不同，请停止后重新登录");
    }

    List<Group> groups() throws Exception {
        check();
        Object data=call("get_group_list",new JSONObject(),"群列表没加载出来，可以直接输入群号");
        if(!(data instanceof JSONArray)) throw new Issue("未收到群列表，可以直接输入群号");
        List<Group> all=new ArrayList<>();
        JSONArray items=(JSONArray)data;
        for(int i=0;i<items.length();i++) {
            JSONObject g=items.optJSONObject(i);
            if(g!=null && g.optLong("group_id")>0)
                all.add(new Group(g.optLong("group_id"),field(g,"group_name","未命名的群")));
        }
        return all;
    }
    private static String clean(String s) {
        return s.replaceAll("[\\s\\p{Cc}\\u202a-\\u202e\\u2066-\\u2069]+"," ").trim();
    }
    private static String field(JSONObject o,String k,String fallback) {
        String s=o==null || o.isNull(k) ? "" : clean(o.optString(k,""));
        return s.isEmpty()?fallback:s;
    }
    private static String describe(JSONObject msg) {
        JSONArray segs=msg.optJSONArray("message");
        if(segs==null)
            return field(msg,"message",field(msg,"raw_message","[消息]")).replaceAll("\\[CQ:(\\w+)[^\\]]*\\]","[$1]");
        StringBuilder b=new StringBuilder();
        for(int i=0;i<segs.length();i++) {
            JSONObject s=segs.optJSONObject(i);
            if(s==null) continue;
            JSONObject d=s.optJSONObject("data");
            switch(s.optString("type")) {
                case "text": b.append(d==null?"":d.optString("text","")); break;
                case "image": b.append("[图片]"); break;
                case "at": b.append("@").append(field(d,"qq","群友")); break;
                case "face": b.append("[表情]"); break;
                case "reply": b.append("[回复] "); break;
                case "video": b.append("[视频]"); break;
                case "record": b.append("[语音]"); break;
                case "file": b.append("[文件]"); break;
                case "json": b.append("[分享]"); break;
                case "forward": b.append("[聊天记录]"); break;
                default: b.append("[消息]");
            }
        }
        String out=clean(b.toString());
        return out.isEmpty()?"[消息]":out;
    }
    private boolean inGroup(JSONObject o,long group,boolean history) {
        return o!=null && group>0 && o.optLong("group_id")==group && o.optLong("message_id")!=0
            && uin.equals(o.optString("self_id",uin))
            && "group".equals(o.optString("message_type",history?"group":""));
    }
    List<Line> recent(long group,long before) throws Exception {
        if(group<=0) throw new Issue("先选一个群");
        check();
        JSONObject query=new JSONObject().put("group_id",group).put("count",30);
        if(before>0) query.put("message_seq",before).put("reverse_order",true);
        Object data=call("get_group_msg_history",query,"无法读取群消息，请检查群号");
        if(data instanceof JSONObject) data=((JSONObject)data).opt("messages");
        if(!(data instanceof JSONArray)) throw new Issue("QQ 没有返回消息列表");
        JSONArray rows=(JSONArray)data;
        List<Line> all=new ArrayList<>();
        Set<Long> seen=new HashSet<>();
        for(int i=0;i<rows.length();i++) {
            JSONObject row=rows.optJSONObject(i);
            if(!inGroup(row,group,true) || !seen.add(row.optLong("message_id"))) continue;
            JSONObject sender=row.optJSONObject("sender");
            String uid=field(row,"user_id",field(sender,"user_id",""));
            all.add(new Line(row.optLong("message_id"),group,row.optLong("message_seq"),
                row.optLong("time"), field(sender,"card",field(sender,"nickname",uid.isEmpty()?"群友":uid)),
                describe(row),uid));
        }
        Collections.sort(all,(a,b)->a.time==b.time?Long.compare(b.seq,a.seq):Long.compare(b.time,a.time));
        return all;
    }
    void react(long group,Line line,Reaction face,boolean add) throws Exception {
        if(line==null || line.group!=group || line.id==0) throw new Issue("群聊已切换，请刷新");
        check();
        JSONObject id=new JSONObject().put("message_id",line.id);
        Object data=call("get_msg",id,"这条消息已失效，请刷新");
        JSONObject msg=data instanceof JSONObject?(JSONObject)data:null;
        if(!inGroup(msg,group,false) || msg.optLong("message_id")!=line.id ||
          (!line.from.isEmpty() && !line.from.equals(field(msg,"user_id",field(msg.optJSONObject("sender"),"user_id","")))) ||
          (line.time>0 && msg.optLong("time",line.time)!=line.time))
            throw new Issue("消息或群聊对不上，已取消");
        call("set_msg_emoji_like",id.put("emoji_id",face.id).put("set",add),"QQ 未确认这次回应，先查原消息，或换个表情");
    }
}
