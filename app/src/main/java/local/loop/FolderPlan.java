package local.loop;

import java.util.*;

final class FolderPlan {
    static int compare(String a,String b){
        int i=0,j=0;
        while(i<a.length() && j<b.length()){
            char x=a.charAt(i),y=b.charAt(j);
            if(Character.isDigit(x) && Character.isDigit(y)){
                int start=i,other=j;
                while(i<a.length() && Character.isDigit(a.charAt(i)))i++;
                while(j<b.length() && Character.isDigit(b.charAt(j)))j++;
                while(start<i-1 && a.charAt(start)=='0')start++;
                while(other<j-1 && b.charAt(other)=='0')other++;
                int cmp=Integer.compare(i-start,j-other);
                if(cmp==0)cmp=a.substring(start,i).compareTo(b.substring(other,j));
                if(cmp!=0)return cmp;
            }else{
                int cmp=Character.compare(Character.toLowerCase(x),Character.toLowerCase(y));
                if(cmp!=0)return cmp;
                i++;j++;
            }
        }
        int cmp=Integer.compare(a.length()-i,b.length()-j);
        return cmp==0?a.compareTo(b):cmp;
    }
    static Map<String,String> captions(List<String> audio,Set<String> files){
        Map<String,String> picks=new HashMap<>();
        Map<String,Integer> scores=new HashMap<>();
        for(String name:files){
            if(!Subtitles.supported(name))continue;
            int index=Subtitles.match(name,audio);
            if(index<0)continue;
            String track=audio.get(index);
            int score=Subtitles.preference(name,track);
            int prev=scores.getOrDefault(track,0);
            if(score>prev){scores.put(track,score);picks.put(track,name);}
            else if(score==prev)picks.remove(track);
        }
        return picks;
    }
}