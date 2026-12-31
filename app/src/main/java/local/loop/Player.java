package local.loop;

import android.app.*;
import android.content.*;
import android.media.*;
import android.os.*;
import android.widget.Toast;
import org.json.*;
import java.io.File;

public class Player extends Service {
    static Player current;
    static Runnable refresh;
    static String status = "";
    JSONArray tracks;
    Sequence seq;
    MediaPlayer media;
    boolean paused, ready;
    AudioManager audio;
    AudioFocusRequest focus;
    final AudioAttributes attrs = new AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build();

    public IBinder onBind(Intent i) { return null; }
    public void onCreate() {
        super.onCreate();
        audio = getSystemService(AudioManager.class);
        focus = new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
            .setAudioAttributes(attrs).setOnAudioFocusChangeListener(change -> {
                if (change < 0 && current == this && !paused) toggle();
            }).build();
        getSystemService(NotificationManager.class).createNotificationChannel(
            new NotificationChannel("play","歌单播放",NotificationManager.IMPORTANCE_LOW));
    }
    public int onStartCommand(Intent i,int flags,int id) {
        if ("stop".equals(i.getAction())) { finishList("已停止"); return START_NOT_STICKY; }
        int target=i.getIntExtra("track",0);
        int playlist=i.getIntExtra("index",0);
        if (current != null && seq.playlist==playlist) {
            if(target>=0 && target<seq.counts.length) jump(target);
            return START_NOT_STICKY;
        }
        try {
            JSONArray items = new JSONArray(getSharedPreferences("data",0).getString("lists","[]"))
                .getJSONObject(playlist).getJSONArray("items");
            int[] counts = new int[items.length()];
            for(int n=0;n<counts.length;n++) counts[n]=items.getJSONObject(n).getInt("count");
            Sequence queue = new Sequence(playlist,counts);
            for(int n=0;n<counts.length;n++) queue.skipped[n]=items.getJSONObject(n).optBoolean("skip",false);
            queue.jump(target);
            boolean needFocus=current==null || paused;
            current=this;
            paused=false;
            tracks=items;
            seq=queue;
            release();
            update();
            if (!needFocus || audio.requestAudioFocus(focus)==AudioManager.AUDIOFOCUS_REQUEST_GRANTED) prepareTrack();
            else finishList("无法获得音频焦点，请稍后重试");
        } catch(Exception e) { finishList("无法读取歌单"); }
        return START_NOT_STICKY;
    }
    void jump(int target){
        if(paused && audio.requestAudioFocus(focus)!=AudioManager.AUDIOFOCUS_REQUEST_GRANTED){
            Toast.makeText(this,"无法获得音频焦点，请稍后重试",Toast.LENGTH_SHORT).show();
            return;
        }
        seq.jump(target);
        paused=false;
        play();
    }
    JSONObject track() { return tracks.optJSONObject(seq.index); }
    String captionId;
    Subtitles cues;
    boolean loadingCues;
    int generation;
    void loadCaptions(){
        String id=track().optString("file");
        if(id.equals(captionId))return;
        captionId=id;
        int request=++generation;
        cues=null;
        Sources sources=new Sources(this);
        loadingCues=sources.hasSub(id);
        if(!loadingCues)return;
        new Thread(()->{
            Subtitles parsed=null;
            try{parsed=new Subtitles(Subtitles.read(sources.subtitle(id)));}
            catch(Exception ignored){}
            final Subtitles result=parsed;
            new Handler(Looper.getMainLooper()).post(()->{
                if(current!=this || generation!=request)return;
                cues=result;
                loadingCues=false;
            });
        }).start();
    }
    String captionAt(int ms,boolean fullscreen){
        if(!ready || loadingCues)return "";
        if(cues==null || cues.lines.isEmpty())return fullscreen?"此音频暂无字幕":"";
        return cues.at(ms);
    }
    void update() {
        loadCaptions();
        status = (paused?"已暂停 · ":"") + (seq.index+1)+"/"+tracks.length()+"   "+TrackName.display(track().optString("name"))
            +"   第 "+seq.round+"/"+seq.counts[seq.index]+" 遍";
        PendingIntent open = PendingIntent.getActivity(this,0,new Intent(this,Main.class),PendingIntent.FLAG_IMMUTABLE);
        PendingIntent stop = PendingIntent.getService(this,1,new Intent(this,Player.class).setAction("stop"),PendingIntent.FLAG_IMMUTABLE);
        startForeground(1,new Notification.Builder(this,"play").setSmallIcon(android.R.drawable.ic_media_play)
            .setContentTitle("听序").setContentText(status).setContentIntent(open).setOngoing(true)
            .addAction(android.R.drawable.ic_delete,"停止",stop).build());
        if(refresh!=null) refresh.run();
    }
    void play() {
        release();
        update();
        prepareTrack();
    }
    void prepareTrack() {
        try {
            media = new MediaPlayer();
            media.setWakeMode(this,PowerManager.PARTIAL_WAKE_LOCK);
            media.setAudioAttributes(attrs);
            String id=track().getString("file");
            Sources sources=new Sources(this);
            String ref=sources.audio(id);
            if(ref==null)media.setDataSource(sources.legacy(id).getPath());
            else media.setDataSource(this,android.net.Uri.parse(ref));
            media.setOnPreparedListener(m -> {
                if(m!=media) return;
                if(sources.prefs.contains("bad:"+id))sources.prefs.edit().remove("bad:"+id).apply();
                ready=true;
                if(!paused) m.start();
            });
            media.setOnErrorListener((m,w,x)->{ if(m==media) failed(); return true; });
            media.setOnCompletionListener(m -> {
                if(m!=media) return;
                if(seq.advance()) play();
                else finishList("歌单已播完 · 已自动停止");
            });
            media.prepareAsync();
        } catch(Exception e) { failed(); }
    }
    void failed() {
        String id=track().optString("file");
        getSharedPreferences("data",0).edit().putBoolean("bad:"+id,true).apply();
        release();
        int next=Sequence.nextPlayable(seq.skipped,seq.index+1);
        String msg="音频无法读取，请在 ≡ 中重新关联或检查格式";
        if(next>=seq.counts.length){finishList(msg);return;}
        Toast.makeText(this,"已跳过无法读取的音频",Toast.LENGTH_SHORT).show();
        Sequence queue=seq;
        new Handler(Looper.getMainLooper()).post(()->{
            if(current==this && queue==seq && media==null){seq.jump(next);play();}
        });
    }
    void toggle() {
        if(paused && audio.requestAudioFocus(focus)!=AudioManager.AUDIOFOCUS_REQUEST_GRANTED) return;
        paused=!paused;
        if(ready) { if(paused) media.pause(); else media.start(); }
        if(paused) audio.abandonAudioFocusRequest(focus);
        update();
    }
    void release() {
        ready=false;
        if(media!=null) { media.release(); media=null; }
    }
    void finishList(String msg) {
        release();
        audio.abandonAudioFocusRequest(focus);
        generation++;
        captionId=null;
        cues=null;
        current=null;
        status=msg;
        stopForeground(true);
        stopSelf();
        if(refresh!=null) refresh.run();
    }
    public void onDestroy() {
        if(current==this) finishList("已停止");
        super.onDestroy();
    }
}
