package io.github.youbai742812.tiezhu;

import com.sun.net.httpserver.*;
import java.net.*;
import java.io.*;
import java.util.*;
import java.util.concurrent.atomic.*;
import org.json.*;
import static java.nio.charset.StandardCharsets.UTF_8;

/** Local fake OneBot service. Never connects to QQ. */
public class LocalTest {
    static String token=String.join("", Collections.nCopies(64,"b"));
    static volatile String requested;
    static volatile boolean setting;
    static volatile boolean differentGroup, differentUser, unknownSender, redirect, refused;
    static volatile String failed="";
    static String reply(String path, JSONObject in) throws Exception {
        JSONObject o=new JSONObject().put("status","ok").put("retcode",0);
        JSONObject line=new JSONObject().put("message_type","group").put("user_id",86886)
            .put("group_id",54321).put("message_id",-32).put("time",523)
            .put("sender",new JSONObject().put("nickname","小猪"))
            .put("message", new JSONArray().put(new JSONObject().put("type","text")
            .put("data",new JSONObject().put("text","疯狂星期四 "))).put(new JSONObject().put("type","image")));
        switch(path) {
            case "/get_login_info": return o.put("data",new JSONObject().put("user_id",differentUser?11111:12345)).toString();
            case "/get_group_list": return o.put("data",new JSONArray().put(new JSONObject().put("group_id",54321)
                .put("group_name","周四"))).toString();
            case "/get_group_msg_history":
                if(in.getLong("group_id")!=54321 || in.getInt("count")!=30) throw new Exception("group");
                JSONArray messages=new JSONArray().put(line).put(line).put(new JSONObject(line.toString())
                    .put("message_id",12).put("group_id",23456)).put(new JSONObject(line.toString())
                    .put("message_id",23).put("time",543).put("message","V我50"));
                if(in.optLong("message_seq")==20 && in.optBoolean("reverse_order"))return o.put("data",messages).toString();
                return o.put("data",new JSONObject().put("messages",messages)).toString();
            case "/get_msg":
                if(differentGroup) line.put("group_id",23456);
                if(unknownSender) line.put("user_id",23456);
                return o.put("data",line).toString();
            case "/set_msg_emoji_like":
                if(in.getLong("message_id")!=-32 || !requested.equals(in.get("emoji_id")) || in.getBoolean("set")!=setting)
                    throw new Exception("reaction");
                if(refused) return o.put("retcode",1404).put("status","failed").toString();
                return o.toString();
            default:throw new Exception("unexpected request "+path);
        }
    }
    static void respond(HttpExchange x) throws IOException {
        try {
            if(!"POST".equals(x.getRequestMethod()) || !("Bearer "+token).equals(x.getRequestHeaders().getFirst("Authorization")))
                throw new Exception("transport");
            if(redirect){x.getResponseHeaders().set("Location","/bad");x.sendResponseHeaders(307,-1);return;}
            JSONObject body=new JSONObject(new String(x.getRequestBody().readAllBytes(),UTF_8));
            byte[] b=reply(x.getRequestURI().getPath(),body).getBytes(UTF_8);
            x.getResponseHeaders().set("Connection","close");
            x.sendResponseHeaders(200,b.length); x.getResponseBody().write(b);
        } catch(Exception e){failed=e.toString();x.sendResponseHeaders(500,-1);}
        finally {x.close();}
    }
    static void expectBlock(OneBot api,OneBot.Line line) throws Exception {
        try {api.react(54321,line,Reaction.ALL[0],true);throw new AssertionError("unexpected success");}
        catch(OneBot.Issue e){System.out.println("blocked: "+e.getMessage());}
    }
    public static void main(String[] args) throws Exception {
        Reaction.load(new FileInputStream(args.length>0?args[0]:"app/src/main/assets/catalog.tsv"));
        for(String q:new String[]{"猪","🐷","🐖","46","128055","🦔","㊗️","爱心","祝福","13"}){
            System.out.print(q+" -> ");
            Reaction.results("C",q).stream().limit(4).forEach(r->System.out.print(r.name+"("+r.id+") "));
            System.out.println();
        }
        HttpServer server=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);
        server.createContext("/",LocalTest::respond);
        server.start();
        try {
            OneBot api=new OneBot("12345",server.getAddress().getPort(),token);
            if(api.groups().get(0).id!=54321) throw new AssertionError("groups");
            for(long before:new long[]{0,20}) {
                List<OneBot.Line> rows=api.recent(54321,before);
                if(rows.size()!=2 || rows.get(0).id!=23 || !rows.get(1).matches("小猪") ||
                  !rows.get(1).matches("星期四 [图片]")) throw new AssertionError("history");
            }
            OneBot.Line line=api.recent(54321,0).get(1);
            for(Reaction face:Reaction.ALL){
                requested=face.qq?face.id:Integer.toString(face.glyph.codePointAt(0));
                setting=true;api.react(54321,line,face,true);
                setting=false;api.react(54321,line,face,false);
            }
            Reaction extra=Reaction.results("C","🦔").get(0);
            requested="129428";setting=true;api.react(54321,line,extra,true);
            setting=false;api.react(54321,line,extra,false);
            requested="12951";setting=true;
            differentGroup=true;expectBlock(api,line);differentGroup=false;
            differentUser=true;expectBlock(api,line);differentUser=false;
            unknownSender=true;expectBlock(api,line);unknownSender=false;
            redirect=true;expectBlock(api,line);redirect=false;
            refused=true;expectBlock(api,line);
            if(!failed.isEmpty()) throw new AssertionError(failed);
            System.out.println("OK: groups, history, filter, add/remove, blocked wrong user/group/sender/redirect, rejected action");
        } finally {server.stop(0);}
    }
}
