package io.github.youbai742812.tiezhu;

import java.io.*;
import java.util.*;

/** OneBot takes a QQ face ID or a single decimal Unicode code point. */
final class Reaction {
    final String id, name, glyph, tags, aliases;
    final boolean qq, experimental;
    private Reaction(int code,String name,String tags,String aliases) {
        id=Integer.toString(code);
        this.name=name;
        this.tags=tags;
        this.aliases=aliases;
        qq=tags.contains("Q");
        experimental=tags.contains("P");
        glyph=qq?"["+name+"]":new String(Character.toChars(code))+(code<65000?"\ufe0f":"");
    }
    static Reaction[] ALL={new Reaction(12951,"祝","CE","祝福")};
    static final Map<String,Reaction> known=new LinkedHashMap<>();
    static boolean loaded;
    static synchronized void load(InputStream in) throws IOException {
        try(BufferedReader br=new BufferedReader(new InputStreamReader(in,"UTF-8"))){
            if(loaded)return;
            List<Reaction> rows=new ArrayList<>();
            for(String s;(s=br.readLine())!=null;){
                if(s.isEmpty())continue;
                String[] c=s.split("\t",-1);
                Reaction f=new Reaction(Integer.parseInt(c[0]),c[1],c[2],c[4]);
                rows.add(f);known.put(f.id,f);
            }
            ALL=rows.toArray(new Reaction[0]);
            loaded=true;
        }
    }
    static boolean allowed(int cp){
        return (cp>=0 && cp<=999) || (cp>=0x1f000 && cp<=0x1faff)
            || (cp>=0x2300 && cp<=0x27ff) || (cp>=0x2900 && cp<=0x2bff)
            || (cp>=0x2190 && cp<=0x21ff) || cp==0x3297 || cp==0x3299
            || cp==0x203c || cp==0x2049 || cp==0x2122 || cp==0x2139 || cp==0x3030 || cp==0x303d;
    }
    static Reaction typed(String s){
        if(s.isEmpty())return null;
        int cp;
        if(s.matches("[0-9]{1,6}"))cp=Integer.parseInt(s);
        else if(s.codePointCount(0,s.length())==1 && s.codePointAt(0)>999)cp=s.codePointAt(0);
        else return null;
        String id=Integer.toString(cp);
        Reaction knownChoice=known.get(id);
        if(knownChoice!=null)return knownChoice;
        if(!allowed(cp))return null;
        return new Reaction(cp,cp<1000?"QQ "+id:"自选",cp<1000?"QP":"EP","");
    }
    static Reaction find(String id){
        Reaction f=known.get(id);
        if(f==null)f=typed(id);
        return f==null?ALL[0]:f;
    }
    static List<Reaction> results(String tab, String raw){
        String q=raw.replace("\ufe0f","").replace("\ufe0e","").trim().toLowerCase(Locale.ROOT);
        List<Reaction> list=new ArrayList<>();
        if(q.isEmpty()){
            for(Reaction f:ALL)if(f.tags.contains(tab))list.add(f);
            return list;
        }
        Reaction exact=typed(q);
        if(exact!=null)list.add(exact);
        for(Reaction f:ALL){
            if(f==exact)continue;
            if(f.name.toLowerCase(Locale.ROOT).contains(q)||f.aliases.toLowerCase(Locale.ROOT).contains(q)
                ||f.glyph.contains(q)||f.id.startsWith(q))list.add(f);
        }
        return list;
    }
    String key(String account,OneBot.Line line){return line.key(account)+"/"+id;}
}
