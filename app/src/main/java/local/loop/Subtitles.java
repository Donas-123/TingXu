package local.loop;

import java.util.*;
import java.util.regex.*;
import java.io.*;
import java.nio.charset.*;

final class Subtitles {
    static final Pattern RANGE=Pattern.compile("(?:(\\d+):)?(\\d{1,2}):(\\d{2})[,.](\\d{1,3})");
    static final Pattern LRC=Pattern.compile("\\[(\\d+):(\\d{2})(?:[.:](\\d{1,3}))?\\]");
    static final Pattern NO=Pattern.compile("^0*(\\d+)(?=\\D|$)");
    static String number(String name){
        Matcher m=NO.matcher(name);
        return m.find()?m.group(1):"";
    }
    static String sidecar(String audio,Set<String> files){
        String wanted=audio+".vtt";
        if(files.contains(wanted))return wanted;
        String found=null;
        for(String file:files){
            if(file.length()==wanted.length() && file.startsWith(audio) && file.regionMatches(true,audio.length(),".vtt",0,4)){
                if(found!=null)return null;
                found=file;
            }
        }
        return found;
    }
    static int rank(String key,String audio){
        if(key.equalsIgnoreCase(audio))return 3;
        String stem=TrackName.display(audio);
        if(key.equalsIgnoreCase(stem))return 2;
        String num=number(key);
        return !num.isEmpty() && num.equals(number(stem))?1:0;
    }
    static int match(String name,List<String> audio){
        String key=TrackName.display(name);
        int best=0,result=-1;
        for(int i=0;i<audio.size();i++){
            int score=rank(key,audio.get(i));
            if(score>best){best=score;result=i;}
            else if(score==best && score>0)result=-2;
        }
        return result;
    }
    static int preference(String name,String audio){
        return rank(TrackName.display(name),audio)*2+(name.toLowerCase(Locale.ROOT).endsWith(".vtt")?1:0);
    }
    static boolean supported(String name){
        return name.toLowerCase(Locale.ROOT).matches(".*\\.(srt|vtt|lrc)$");
    }
    final TreeMap<Long,String> lines=new TreeMap<>();
    String at(long ms){
        Map.Entry<Long,String> e=lines.floorEntry(ms);
        return e==null?"":e.getValue();
    }
    static long time(String h,String m,String s,String fraction){
        return ((h==null?0:Long.parseLong(h))*3600+Long.parseLong(m)*60+Long.parseLong(s))*1000+
            Integer.parseInt(((fraction==null?"":fraction)+"000").substring(0,3));
    }
    static long timestamp(String s){
        Matcher m=RANGE.matcher(s.trim());
        if(!m.lookingAt())throw new IllegalArgumentException();
        return time(m.group(1),m.group(2),m.group(3),m.group(4));
    }
    static String read(InputStream input)throws IOException{
        try(InputStream in=input){
            ByteArrayOutputStream out=new ByteArrayOutputStream();
            byte[] b=new byte[8192];
            for(int n;(n=in.read(b))!=-1;){
                if(out.size()+n>4194304)throw new IOException();
                out.write(b,0,n);
            }
            byte[] raw=out.toByteArray();
            String text=new String(raw,StandardCharsets.UTF_8);
            if(raw.length>1 && ((raw[0]==-1 && raw[1]==-2)||(raw[0]==-2 && raw[1]==-1)))
                text=new String(raw,StandardCharsets.UTF_16);
            else if(text.contains("\ufffd"))text=new String(raw,Charset.forName("GB18030"));
            return text.replace("\ufeff","").replace("\r\n","\n").replace('\r','\n');
        }
    }
    Subtitles(String text){
        String[] rows=text.split("\n");
        if(text.contains("-->")){
            TreeMap<Long,List<String>> events=new TreeMap<>();
            Map<Long,List<String>> ends=new HashMap<>();
            for(int i=0;i<rows.length;i++){
                if((i==0 || rows[i-1].trim().isEmpty()) &&
                   rows[i].matches("(NOTE([ \\t].*)?|STYLE|REGION)")){
                    while(i+1<rows.length && !rows[i+1].trim().isEmpty())i++;
                    continue;
                }
                if(!rows[i].contains("-->"))continue;
                try{
                    String[] times=rows[i].split("-->",2);
                    long start=timestamp(times[0]), end=timestamp(times[1]);
                    StringBuilder b=new StringBuilder();
                    while(i+1<rows.length && !rows[i+1].trim().isEmpty() && !rows[i+1].contains("-->"))
                        b.append(rows[++i]).append('\n');
                    String line=b.toString().replaceAll("<[^>\\n]+>","").trim();
                    line=line.replace("&lt;","<").replace("&gt;",">").replace("&nbsp;"," ")
                        .replace("&lrm;","\u200e").replace("&rlm;","\u200f")
                        .replace("&quot;","\"").replace("&#39;","'").replace("&amp;","&");
                    if(end<=start || line.isEmpty())continue;
                    events.computeIfAbsent(start,k->new ArrayList<>()).add(line);
                    events.computeIfAbsent(end,k->new ArrayList<>());
                    ends.computeIfAbsent(end,k->new ArrayList<>()).add(line);
                }catch(IllegalArgumentException ignored){}
            }
            List<String> active=new ArrayList<>();
            for(Long t:events.keySet()){
                if(ends.containsKey(t))for(String line:ends.get(t))active.remove(line);
                active.addAll(events.get(t));
                // Keep the last visible text across gaps, preserving overlapping cues.
                if(!active.isEmpty())lines.put(t,String.join("\n",active));
            }
        }else for(String row:rows){
            Matcher m=LRC.matcher(row);
            String line=LRC.matcher(row).replaceAll("").trim();
            if(line.isEmpty())continue;
            while(m.find()){
                long ms=time(null,m.group(1),m.group(2),m.group(3));
                lines.merge(ms,line,(a,b)->a+"\n"+b);
            }
        }
    }
}