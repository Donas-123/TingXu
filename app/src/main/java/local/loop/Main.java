package local.loop;

import android.app.*;
import android.content.*;
import android.database.Cursor;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.*;
import android.provider.OpenableColumns;
import android.provider.DocumentsContract;
import android.provider.DocumentsContract.Document;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.util.*;
import org.json.*;

public class Main extends Activity {
    static final int ink=0xff502039, rose=0xffbd2868, pale=0xffffe4ef, white=0xffffffff;
    static boolean busy;
    static Main visible;
    JSONArray lists;
    int index, scroll;
    final Set<Integer> selected=new TreeSet<>();
    SharedPreferences prefs;
    Sources sources;
    ScrollView body;
    LinearLayout page;
    public void onCreate(Bundle b) {
        super.onCreate(b);
        sources=new Sources(this);
        prefs=getSharedPreferences("data",0);
        getWindow().setStatusBarColor(ink);
        getWindow().setNavigationBarColor(ink);
        load();
        if(lists.length()==0) create("我的歌单");
    }
    void load(){
        try { lists=new JSONArray(prefs.getString("lists","[]")); }
        catch(Exception e){ throw new IllegalStateException(e); }
        index=prefs.getInt("index",0);
        if(lists.length()>0)favIndex();
    }
    void save(){
        prefs.edit().putString("lists",lists.toString()).putInt("index",index).apply();
        if(Player.current==null)Player.status="";
        if(visible==this) draw();
    }
    public void onStart(){
        super.onStart();
        visible=this;
        load();
        Player.refresh=this::refreshPlayback;
        draw();
    }
    public void onStop(){
        timer.removeCallbacksAndMessages(null);
        if(visible==this){visible=null; Player.refresh=null;}
        super.onStop();
    }
    JSONObject list(){return lists.optJSONObject(index);}
    JSONArray items(){return list().optJSONArray("items");}
    void put(JSONObject obj,String key,Object value){
        try {obj.put(key,value);} catch(Exception e){throw new IllegalArgumentException(e);}
    }
    void create(String name){
        JSONObject obj=new JSONObject();
        put(obj,"name",name);
        put(obj,"items",new JSONArray());
        lists.put(obj);
        index=lists.length()-1;favIndex();
        body=null;
        save();
    }
    int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
    LinearLayout box(boolean vertical){
        LinearLayout v=new LinearLayout(this);
        v.setOrientation(vertical?1:0);
        v.setGravity(Gravity.CENTER_VERTICAL);
        return v;
    }
    void bg(View v,int color,int radius){
        GradientDrawable g=new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(radius));
        v.setBackground(g);
    }
    TextView label(LinearLayout parent,String str,int size,int color,boolean fill){
        TextView t=new TextView(this);
        t.setText(str); t.setTextSize(size); t.setTextColor(color);
        t.setPadding(dp(6),dp(7),dp(6),dp(7));
        t.setGravity(Gravity.CENTER_VERTICAL);
        if(fill) parent.addView(t,new LinearLayout.LayoutParams(0,-2,1));
        else parent.addView(t);
        return t;
    }
    TextView button(LinearLayout p,String s,int color,int fg,boolean fill,Runnable action){
        TextView t=label(p,s,15,fg,fill);
        t.setMinWidth(dp(48)); t.setMinHeight(dp(48)); t.setGravity(Gravity.CENTER);
        bg(t,color,14);
        ((LinearLayout.LayoutParams)t.getLayoutParams()).setMargins(dp(3),dp(4),dp(3),dp(4));
        t.setOnClickListener(v->action.run());
        return t;
    }
    void edit(Runnable r){
        if(Player.current!=null) toast("请先停止播放再编辑");
        else browse(r);
    }
    void browse(Runnable r){
        if(busy) toast("正在导入，请稍候");
        else r.run();
    }
    void toast(String s){Toast.makeText(this,s,Toast.LENGTH_SHORT).show();}
    final ArrayList<Runnable> rowUpdates=new ArrayList<>();
    Timeline timeline;
    TextView nowPlaying;
    Transport transport;
    int highlighted;
    void refreshPlayback(){
        Player p=Player.current;
        if(p==null || timeline==null || timeline.player!=p){
            draw();
            return;
        }
        int next=p.seq.visibleIndex(index);
        if(next!=highlighted){
            if(highlighted>=0)rowUpdates.get(highlighted).run();
            if(next>=0)rowUpdates.get(next).run();
            highlighted=next;
        }
        nowPlaying.setText(Player.status);
        transport.sync();
        if(!p.ready)timeline.reset();
    }
    void draw(){
        timeline=null;
        transport=null;
        rowUpdates.clear();
        timer.removeCallbacksAndMessages(null);
        if(body!=null) scroll=body.getScrollY(); else scroll=0;
        page=box(true);
        page.setBackgroundColor(paper);
        page.setOnApplyWindowInsetsListener((v,w)->{
            v.setPadding(dp(13),w.getSystemWindowInsetTop()+dp(8),dp(13),w.getSystemWindowInsetBottom()+dp(8));
            return w.consumeSystemWindowInsets();
        });
        LinearLayout top=box(false);
        page.addView(top);
        JSONArray a=items();
        boolean multi=!selected.isEmpty();
        if(multi){
            button(top,"取消",white,ink,false,this::cancelSelection);
            label(top,"已选 "+selected.size()+" 首",18,ink,true);
            button(top,selected.size()==a.length()?"全不选":"全选",pale,rose,false,()->{
                if(selected.size()==a.length())selected.clear();
                else for(int i=0;i<a.length();i++) selected.add(i);
                draw();
            });
        } else {
        label(top,"听序",26,ink,true).setTypeface(null,1);
        button(top,"♥ 收藏",pale,rose,false,()->browse(this::openFavorites));
        button(top,"导入文件夹",rose,white,false,()->edit(()->folderPicker(WHOLE_FOLDER)));
        button(top,"新建",pale,ink,false,()->edit(()->input("新建歌单","",false,this::create)));
        LinearLayout chooser=box(false);
        page.addView(chooser);
        TextView chooserTitle=button(chooser,list().optString("name")+"  ▾",rose,white,true,()->browse(this::choose));
        chooserTitle.setMaxLines(2);
        chooserTitle.setEllipsize(android.text.TextUtils.TruncateAt.END);
        if(!inFavorites())button(chooser,"管理",white,ink,false,()->edit(this::manage));
        long total=0;
        for(int i=0;i<a.length();i++) if(!a.optJSONObject(i).optBoolean("skip",false))
            total+=a.optJSONObject(i).optInt("count");
        LinearLayout info=box(false);
        page.addView(info);
        label(info,a.length()+" 首  ·  顺播 "+total+" 遍",14,rose,true);
        if(!inFavorites())button(info,busy?"导入中…":"＋ 音频 / 字幕",pale,rose,false,()->edit(this::pick));
        }
        body=new ScrollView(this);
        page.addView(body,new LinearLayout.LayoutParams(-1,0,1));
        LinearLayout rows=box(true);
        body.addView(rows);
        if(!busy && !multi && a.length()>1) body.setOnDragListener(new SortListener(rows));
        if(a.length()==0) {
            TextView t=label(rows,inFavorites()?"点击音频旁的 ♡ 加入收藏":"还没有音频\n\n点击「音频 / 字幕」选择本地文件\n支持一次选择多个文件",16,rose,false);
            t.setGravity(Gravity.CENTER); t.setPadding(0,dp(55),0,0); t.setWidth(getResources().getDisplayMetrics().widthPixels);
        }
        int markerWidth=dp(36);
        for(int i=0;i<a.length();i++){
            final int n=i;
            JSONObject song=a.optJSONObject(i);
            LinearLayout row=box(false);
            boolean checked=selected.contains(n);
            bg(row,checked?0xffffcfe3:white,16);
            row.setOnLongClickListener(v->{edit(()->toggleSelection(n));return true;});
            if(multi)row.setOnClickListener(v->toggleSelection(n));
            else row.setOnClickListener(v->playFrom(n));
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);
            lp.bottomMargin=dp(8);
            rows.addView(row,lp);
            row.setPadding(dp(5),dp(9),dp(4),dp(9));
            row.setMinimumHeight(dp(74));
            boolean active=Player.current!=null && Player.current.seq.visibleIndex(index)==i;
            TextView marker=label(row,multi?(checked?"●":"○"):active?"▶":String.format(Locale.ROOT,"%02d",i+1),multi?22:14,rose,false);
            marker.setGravity(Gravity.CENTER);
            marker.setSingleLine();
            marker.setPadding(0,dp(7),0,dp(7));
            if(i==0 && !multi) markerWidth=Math.max(markerWidth,
                (int)Math.ceil(marker.getPaint().measureText(String.format(Locale.ROOT,"%02d",a.length())))+dp(8));
            marker.setLayoutParams(new LinearLayout.LayoutParams(markerWidth,-2));
            TextView title=label(row,TrackName.display(song.optString("name")),16,active?rose:ink,true);
            if(prefs.getBoolean("bad:"+song.optString("file"),false))title.setText("⚠ "+title.getText());
            title.setSingleLine();
            title.setEllipsize(android.text.TextUtils.TruncateAt.END);
            if(song.optBoolean("skip",false)){
                TextView tag=label(row,"仅点播",12,rose,false);
                tag.setSingleLine();
                tag.setPadding(dp(6),dp(2),dp(6),dp(2));
                ((LinearLayout.LayoutParams)tag.getLayoutParams()).setMarginEnd(dp(4));
                bg(tag,pale,7);
            }
            if(multi) label(row,song.optInt("count")+" 遍",15,rose,false);
            else {
                boolean liked=favoritePosition(song)>=0;
                TextView heart=label(row,liked?"♥":"♡",22,rose,false);
                heart.setGravity(Gravity.CENTER);
                heart.setLayoutParams(new LinearLayout.LayoutParams(dp(40),dp(48)));
                heart.setContentDescription(liked?"取消收藏":"收藏");
                heart.setOnClickListener(v->toggleFavorite(song,heart));
                TextView countButton=button(row,song.optInt("count")+" 遍",active?rose:pale,active?white:rose,false,
                    ()->edit(()->counts(Collections.singleton(n))));
                rowUpdates.add(()->{
                    boolean playing=Player.current.seq.visibleIndex(index)==n;
                    marker.setText(playing?"▶":String.format(Locale.ROOT,"%02d",n+1));
                    title.setTextColor(playing?rose:ink);
                    countButton.setTextColor(playing?white:rose);
                    bg(countButton,playing?rose:pale,14);
                });
                TextView grip=label(row,"≡",25,rose,false);
                grip.setGravity(Gravity.CENTER);
                grip.setMinWidth(dp(48));grip.setMinHeight(dp(48));
                grip.setContentDescription("长按拖动排序，轻点管理");
                grip.setOnClickListener(v->edit(()->options(n)));
                grip.setOnLongClickListener(v->{
                    edit(()->{
                        if(a.length()>1) v.startDragAndDrop(ClipData.newPlainText("order",""),
                            new View.DragShadowBuilder(row),Integer.valueOf(n),0);
                        else toast("添加更多音频后可排序");
                    });
                    return true;
                });
            }
        }
        ScrollView listView=body;
        final int restoreY=scroll;
        listView.addOnLayoutChangeListener(new View.OnLayoutChangeListener(){
            public void onLayoutChange(View v,int l,int t,int r,int b,int ol,int ot,int or,int ob){
                v.removeOnLayoutChangeListener(this);
                listView.scrollTo(0,restoreY);
            }
        });
        if(multi){
            LinearLayout bar=box(false);
            page.addView(bar);
            button(bar,"修改次数",rose,white,true,()->counts(new TreeSet<>(selected)));
            button(bar,"删除 ("+selected.size()+")",0xffffe5df,0xffa22b21,true,()->
                confirm("从当前歌单移除选中的 "+selected.size()+" 首音频？",()->{
                    for(int i=a.length()-1;i>=0;i--) if(selected.contains(i)){
                        removeFile((JSONObject)a.remove(i));
                    }
                    selected.clear();save();
                }));
            setContentView(page);
            return;
        }
        if(a.length()>0 && Player.current==null)
            label(page,"轻点播放 · 长按多选 · 长按 ≡ 排序",13,rose,false);
        LinearLayout panel=box(true);
        bg(panel,ink,20);
        panel.setPadding(dp(9),dp(7),dp(9),dp(9));
        page.addView(panel,new LinearLayout.LayoutParams(-1,-2));
        nowPlaying=label(panel,Player.status.isEmpty()?"顺序播放 · 全部播完自动停止":Player.status,14,white,false);
        if(Player.current!=null){
            nowPlaying.setLines(2);
            nowPlaying.setEllipsize(android.text.TextUtils.TruncateAt.END);
            highlighted=Player.current.seq.visibleIndex(index);
            timeline=new Timeline(panel,Player.current);
        }
        LinearLayout controls=box(false);panel.addView(controls,new LinearLayout.LayoutParams(-1,-2));
        Player player=Player.current;
        if(player!=null){
            TextView subtitle=new TextView(this);
            subtitle.setText("字幕");
            subtitle.setTextColor(rose);
            subtitle.setGravity(Gravity.CENTER);
            bg(subtitle,pale,15);
            subtitle.setOnClickListener(v->startActivity(new Intent(this,SubtitlePage.class)));
            subtitle.setTextSize(19);
            subtitle.setTypeface(null,1);
            subtitle.setSingleLine();
            subtitle.setAutoSizeTextTypeUniformWithConfiguration(12,19,1,android.util.TypedValue.COMPLEX_UNIT_SP);
            transport=new Transport(this,player);
            transport.addView(subtitle,0,transport.keyParams());
            LinearLayout.LayoutParams rowParams=new LinearLayout.LayoutParams(-1,dp(56));
            rowParams.setMargins(0,dp(4),0,dp(4));
            controls.addView(transport,rowParams);
        }
        else button(controls,"▶  播放歌单",0xffffacd2,ink,true,()->{
            if(busy || a.length()==0) toast(busy?"请等待导入完成":"请先导入音频");
            else {
                boolean[] skipped=new boolean[a.length()];
                for(int n=0;n<a.length();n++) skipped[n]=a.optJSONObject(n).optBoolean("skip",false);
                int first=Sequence.nextPlayable(skipped,0);
                if(first==a.length())toast("全部音频均为仅点播，请点击音频播放");
                else playFrom(first);
            }
        });
        setContentView(page);
    }
    void playFrom(int track){
        if(busy){toast("请等待导入完成");return;}
        if(Player.current!=null && Player.current.seq.playlist==index) Player.current.jump(track);
        else startForegroundService(new Intent(this,Player.class)
            .putExtra("index",index).putExtra("track",track));
    }
    final Handler timer=new Handler(Looper.getMainLooper());
    class Timeline implements Runnable, SeekBar.OnSeekBarChangeListener {
        final Player player;
        final SeekBar bar=new SeekBar(Main.this);
        final TextView elapsed,total,caption;
        long holdUntil;
        android.media.MediaPlayer source;
        boolean dragging;
        Timeline(LinearLayout panel,Player p){
            player=p;
            caption=label(panel,"",21,0xffffd3e9,false);
            caption.setGravity(Gravity.CENTER);
            caption.setPadding(dp(5),0,dp(5),0);
            caption.setMaxLines(3);
            caption.setEllipsize(android.text.TextUtils.TruncateAt.END);
            caption.setAutoSizeTextTypeUniformWithConfiguration(14,21,1,android.util.TypedValue.COMPLEX_UNIT_SP);
            caption.setLayoutParams(new LinearLayout.LayoutParams(-1,dp(82)));
            caption.setOnClickListener(v->startActivity(new Intent(Main.this,SubtitlePage.class)));
            resetCaption();
            LinearLayout line=box(false);
            panel.addView(line,new LinearLayout.LayoutParams(-1,-2));
            elapsed=label(line,"00:00",12,white,false);
            bar.setEnabled(false);
            bar.setContentDescription("当前音频播放进度");
            android.content.res.ColorStateList accent=android.content.res.ColorStateList.valueOf(0xffffacd2);
            bar.setThumbTintList(accent);
            bar.setProgressTintList(accent);
            bar.setProgressBackgroundTintList(android.content.res.ColorStateList.valueOf(0xff96627d));
            line.addView(bar,new LinearLayout.LayoutParams(0,dp(48),1));
            total=label(line,"--:--",12,white,false);
            for(TextView stamp:new TextView[]{elapsed,total}){
                stamp.setTypeface(android.graphics.Typeface.MONOSPACE);
                stamp.setGravity(Gravity.CENTER);
                stamp.setSingleLine();
                stamp.setLayoutParams(new LinearLayout.LayoutParams(dp(68),dp(44)));
                stamp.setAutoSizeTextTypeUniformWithConfiguration(9,12,1,android.util.TypedValue.COMPLEX_UNIT_SP);
            }
            bar.setOnSeekBarChangeListener(this);
            timer.post(this);
        }
        void resetCaption(){
            holdUntil=0;
            caption.setText("");
            caption.setVisibility(player.loadingCues || player.cues!=null?View.VISIBLE:View.GONE);
        }
        void renderCaption(int ms){
            if(!player.loadingCues && (player.cues==null || player.cues.lines.isEmpty())){
                if(caption.getVisibility()!=View.GONE)caption.setVisibility(View.GONE);
                return;
            }
            String text=player.captionAt(ms,false);
            if(!text.contentEquals(caption.getText()))caption.setText(text);
        }
        void reset(){
            resetCaption();
            dragging=false;
            source=null;
            bar.setEnabled(false);
            bar.setProgress(0,false);
            total.setText("--:--");
            timer.removeCallbacks(this);
            timer.post(this);
        }
        public void run(){
            if(visible!=Main.this || Player.current!=player)return;
            if(player.ready && !dragging && SystemClock.uptimeMillis()>=holdUntil){
                source=player.media;
                int duration=source.getDuration();
                if(duration>0){
                    if(!bar.isEnabled()){
                        bar.setEnabled(true);
                        bar.setMax(duration);
                        total.setText(PlaybackTime.format(duration));
                    }
                    bar.setProgress(source.getCurrentPosition(),false);
                }
            }
            if(player.ready)renderCaption(bar.getProgress());
            timer.postDelayed(this,player.cues!=null?80:200);
        }
        public void onStartTrackingTouch(SeekBar b){dragging=true;}
        public void onProgressChanged(SeekBar b,int ms,boolean user){
            String time=PlaybackTime.format(ms);
            if(!time.contentEquals(elapsed.getText()))elapsed.setText(time);
            if(user)renderCaption(ms);
            if(user && !dragging)seek(ms);
        }
        public void onStopTrackingTouch(SeekBar b){
            dragging=false;
            seek(b.getProgress());
        }
        void seek(int ms){
            if(player==Player.current && player.ready && source==player.media){
                source.seekTo((long)ms,android.media.MediaPlayer.SEEK_CLOSEST);
                holdUntil=SystemClock.uptimeMillis()+250;
            }
        }
    }
    void cancelSelection(){selected.clear();draw();}
    void toggleSelection(int n){
        if(!selected.add(n))selected.remove(n);
        draw();
    }
    @Override public void onBackPressed(){
        if(!selected.isEmpty())cancelSelection();else super.onBackPressed();
    }
    void counts(Set<Integer> targets){
        int common=items().optJSONObject(targets.iterator().next()).optInt("count");
        for(int n:targets)if(items().optJSONObject(n).optInt("count")!=common) common=0;
        final String initial=common==0?"":Integer.toString(common);
        Accept apply=value->{
            for(int n:targets)put(items().optJSONObject(n),"count",Integer.parseInt(value));
            selected.clear();save();
        };
        Sheet dialog=new Sheet("播放次数");
        dialog.note(targets.size()==1?"当前设置 · "+initial+" 遍":"已选 "+targets.size()+" 首 · 统一设置播放次数");
        LinearLayout choices=box(false);
        dialog.content.addView(choices);
        for(int i=1;i<=5;i++){
            String value=Integer.toString(i);
            button(choices,value,i==common?rose:pale,i==common?white:rose,true,()->{
                dialog.dismiss();apply.apply(value);
            });
        }
        dialog.item("自定义次数",initial.isEmpty()?"":initial+" 遍",false,false,
            ()->input("自定义次数",initial,true,apply));
        dialog.show();
    }
    class SortListener implements View.OnDragListener,Runnable {
        final LinearLayout rows;
        final ScrollView viewport=body;
        final View marker=new View(Main.this);
        int from,slot,step;
        float y;
        SortListener(LinearLayout rows){
            this.rows=rows;
            marker.setBackgroundColor(rose);
        }
        void indicate(){
            int count=rows.getChildCount();
            slot=0;
            while(slot<count){
                View child=rows.getChildAt(slot);
                if(y+viewport.getScrollY()<child.getTop()+child.getHeight()/2f)break;
                slot++;
            }
            int pos=slot==count?rows.getHeight()-dp(5):rows.getChildAt(slot).getTop();
            marker.layout(dp(6),pos,rows.getWidth()-dp(6),pos+dp(3));
            rows.invalidate();
        }
        public void run(){
            if(step==0 || !viewport.isAttachedToWindow())return;
            viewport.scrollBy(0,step);
            indicate();
            viewport.postOnAnimation(this);
        }
        void clear(){
            step=0;
            viewport.removeCallbacks(this);
            rows.getOverlay().remove(marker);
            rows.getChildAt(from).setAlpha(1f);
        }
        public boolean onDrag(View v,DragEvent e){
            switch(e.getAction()){
                case DragEvent.ACTION_DRAG_STARTED:
                    if(!(e.getLocalState() instanceof Integer))return false;
                    from=(Integer)e.getLocalState();
                    rows.getChildAt(from).setAlpha(.35f);
                    return true;
                case DragEvent.ACTION_DRAG_ENTERED:
                    rows.getChildAt(from).setAlpha(.35f);
                    rows.getOverlay().add(marker);
                    break;
                case DragEvent.ACTION_DRAG_LOCATION:
                    y=e.getY();
                    indicate();
                    step=y<dp(48)?-dp(6):y>viewport.getHeight()-dp(48)?dp(6):0;
                    viewport.removeCallbacks(this);
                    if(step!=0)viewport.postOnAnimation(this);
                    break;
                case DragEvent.ACTION_DROP:
                    y=e.getY();indicate();clear();
                    ArrayList<JSONObject> order=new ArrayList<>();
                    for(int i=0;i<items().length();i++)order.add(items().optJSONObject(i));
                    if(Order.move(order,from,slot)){
                        JSONArray result=new JSONArray();
                        for(JSONObject track:order)result.put(track);
                        put(list(),"items",result);
                        save();
                    }
                    break;
                case DragEvent.ACTION_DRAG_EXITED:
                case DragEvent.ACTION_DRAG_ENDED:
                    clear();break;
            }
            return true;
        }
    }
    static final int muted=0xff785568, danger=0xffa22b21, paper=0xfffff5f9;
    class Sheet extends Dialog {
        final LinearLayout content=box(true);
        Sheet(String title){
            super(Main.this,android.R.style.Theme_Material_Light_Dialog_NoActionBar);
            requestWindowFeature(Window.FEATURE_NO_TITLE);
            Window window=getWindow();
            window.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(0));
            window.setGravity(Gravity.BOTTOM|Gravity.CENTER_HORIZONTAL);
            window.setDimAmount(.42f);
            window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
            setCanceledOnTouchOutside(true);
            ScrollView frame=new ScrollView(Main.this);
            frame.setVerticalScrollBarEnabled(false);
            frame.setOverScrollMode(View.OVER_SCROLL_NEVER);
            frame.setPadding(dp(10),dp(12),dp(10),dp(14));
            frame.addView(content,new ScrollView.LayoutParams(-1,-2));
            bg(content,paper,26);
            content.setPadding(dp(14),dp(12),dp(14),dp(16));
            LinearLayout header=box(false);
            content.addView(header);
            label(header,title,21,ink,true).setTypeface(null,1);
            TextView close=label(header,"×",24,rose,false);
            close.setGravity(Gravity.CENTER);
            close.setContentDescription("关闭");
            close.setLayoutParams(new LinearLayout.LayoutParams(dp(48),dp(48)));
            close.setOnClickListener(v->dismiss());
            setContentView(frame);
            window.setLayout(Math.min(getResources().getDisplayMetrics().widthPixels,dp(500)),-2);
        }
        void note(String value){
            TextView t=label(content,value,14,muted,false);
            t.setPadding(dp(6),dp(2),dp(6),dp(14));
        }
        void item(String name,String detail,boolean active,boolean destructive,Runnable action){
            LinearLayout row=box(false);
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);
            lp.setMargins(dp(3),dp(4),dp(3),dp(4));
            content.addView(row,lp);
            row.setMinimumHeight(dp(54));
            row.setPadding(dp(9),dp(4),dp(9),dp(4));
            bg(row,active?rose:destructive?0xffffe5df:white,15);
            label(row,name,16,active?white:destructive?danger:ink,true);
            if(!detail.isEmpty())label(row,detail,13,active?pale:muted,false);
            if(!destructive)label(row,active?"✓":"›",21,active?0xffffacd2:rose,false);
            row.setOnClickListener(v->{dismiss();action.run();});
        }
        void actions(String text,boolean destructive,Runnable action){
            LinearLayout bar=box(false);
            bar.setPadding(0,dp(10),0,0);
            content.addView(bar);
            button(bar,"取消",pale,ink,true,this::dismiss);
            button(bar,text,destructive?danger:rose,white,true,action);
        }
    }
    interface Accept {void apply(String s);}
    void input(String title,String initial,boolean number,Accept accept){
        Sheet d=new Sheet(title);
        EditText field=new EditText(this);
        bg(field,white,14);
        field.setPadding(dp(16),dp(15),dp(16),dp(15));
        field.setTextColor(ink);
        field.setTextSize(17);
        field.setHintTextColor(muted);
        field.setHighlightColor(0xffffcfe3);
        field.setHint(number?"输入 1 到 9999 的整数":"输入歌单名称");
        d.content.addView(field);
        if(number){
            field.setSingleLine();
            field.setInputType(2);
        }else{
            field.setMaxLines(5);
            field.setHorizontallyScrolling(false);
            field.setFilters(new android.text.InputFilter[]{(src,start,end,dest,dstart,dend)->{
                String part=src.subSequence(start,end).toString();
                return part.contains("\n") || part.contains("\r") ? part.replace('\n',' ').replace('\r',' ') : null;
            }});
            TextView counter=label(d.content,"",13,muted,false);
            counter.setGravity(Gravity.END);
            field.addTextChangedListener(new android.text.TextWatcher(){
                public void beforeTextChanged(CharSequence s,int start,int count,int after){}
                public void onTextChanged(CharSequence s,int start,int before,int count){}
                public void afterTextChanged(android.text.Editable s){
                    int size=PlaylistName.length(s.toString());
                    counter.setText(size+" / "+PlaylistName.MAX);
                    counter.setTextColor(size>PlaylistName.MAX?danger:muted);
                }
            });
        }
        field.setText(initial);field.selectAll();
        TextView error=label(d.content,"",13,danger,false);
        error.setVisibility(View.GONE);
        Runnable submit=()->{
            String value=field.getText().toString().trim();
            if(number?!value.matches("[1-9][0-9]{0,3}"):!PlaylistName.valid(value)){
                error.setText(number?"请输入 1 到 9999 的整数":"请输入 1 到 "+PlaylistName.MAX+" 个字符");
                error.setVisibility(View.VISIBLE);return;
            }
            accept.apply(value);d.dismiss();
        };
        d.actions("保存",false,submit);
        field.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_DONE);
        field.setOnEditorActionListener((v,id,event)->{
            if(id!=android.view.inputmethod.EditorInfo.IME_ACTION_DONE)return false;
            submit.run();return true;
        });
        field.requestFocus();
        d.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE |
            WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE);
        d.show();
    }
    void choose(){
        Sheet d=new Sheet("切换歌单");
        for(int i=0;i<lists.length();i++){
            final int n=i;
            JSONObject entry=lists.optJSONObject(i);
            d.item(entry.optString("name"),entry.optJSONArray("items").length()+" 首"+(Player.current!=null && Player.current.seq.playlist==n?" · 播放队列":""),n==index,false,
                ()->{index=n;body=null;save();});
        }
        d.show();
    }
    void confirm(String msg,Runnable ok){
        Sheet d=new Sheet("确认删除");
        label(d.content,msg,16,ink,false);
        d.note("手机中的原文件会保留。");
        d.actions("删除",true,()->{d.dismiss();ok.run();});
        d.show();
    }
    int favIndex(){
        for(int i=0;i<lists.length();i++)if(lists.optJSONObject(i).optBoolean("favorites",false))return i;
        JSONObject f=new JSONObject();
        put(f,"name","我的收藏");put(f,"favorites",true);put(f,"items",new JSONArray());
        lists.put(f);
        return lists.length()-1;
    }
    boolean inFavorites(){return list().optBoolean("favorites",false);}
    JSONArray favorites(){return lists.optJSONObject(favIndex()).optJSONArray("items");}
    int favoritePosition(JSONObject song){
        JSONArray f=favorites();
        for(int i=0;i<f.length();i++)if(f.optJSONObject(i).optString("file").equals(song.optString("file")))return i;
        return -1;
    }
    void toggleFavorite(JSONObject song,TextView heart){
        if(busy){toast("请等待导入完成");return;}
        if(Player.current!=null && Player.current.seq.playlist==favIndex()){toast("请先停止收藏歌单播放再修改收藏");return;}
        int pos=favoritePosition(song);
        if(pos<0){
            JSONObject copy=new JSONObject();
            for(String key:new String[]{"name","file","count","skip"})put(copy,key,song.opt(key));
            favorites().put(copy);
        }else{
            favorites().remove(pos);
            removeFile(song);
        }
        if(inFavorites()){save();return;}
        prefs.edit().putString("lists",lists.toString()).apply();
        heart.setText(pos<0?"♥":"♡");
        heart.setContentDescription(pos<0?"取消收藏":"收藏");
    }
    void removeFile(JSONObject o){
        String id=o.optString("file");
        for(int i=0;i<lists.length();i++){
            JSONArray a=lists.optJSONObject(i).optJSONArray("items");
            for(int j=0;j<a.length();j++)
                if(id.equals(a.optJSONObject(j).optString("file")))return;
        }
        sources.forget(id);
    }
    void openFavorites(){
        index=favIndex();body=null;save();
    }
    void pickSub(JSONObject song){
        prefs.edit().putString("subtitleTarget",song.optString("file")).apply();
        startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
            .setType("*/*"),6);
    }
    String displayName(Uri u){
        try(Cursor c=getContentResolver().query(u,new String[]{OpenableColumns.DISPLAY_NAME},null,null,null)){
            if(c!=null && c.moveToFirst() && c.getString(0)!=null)return c.getString(0);
        }catch(Exception ignored){}
        return u.getLastPathSegment()==null?"音频":u.getLastPathSegment();
    }
    void migrateMenu(){
        Sheet sheet=new Sheet("旧副本转为直读");
        sheet.note("请选择原音频所在文件夹。将检查所有歌单，逐字节核对同名音频，保存读取授权和关联后清理一致的应用副本。未匹配的副本会保留。大文件核对需要一些时间。");
        sheet.actions("选择目录",false,()->{
            sheet.dismiss();
            startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION),8);
        });
        sheet.show();
    }
    void reconnect(JSONObject song){
        prefs.edit().putString("relinkTarget",song.optString("file")).apply();
        startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
            .setType("audio/*").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION),9);
    }
    void migrate(Uri source,boolean single){
        Map<String,String> entries=new LinkedHashMap<>();
        String target=prefs.getString("relinkTarget","");
        for(int i=0;i<lists.length();i++){
            JSONArray tracks=lists.optJSONObject(i).optJSONArray("items");
            for(int k=0;k<tracks.length();k++){
                JSONObject t=tracks.optJSONObject(k);
                String id=t.optString("file");
                if(single?target.equals(id):sources.legacy(id).exists() || sources.legacy(id+".sub").exists())
                    entries.put(id,t.optString("name"));
            }
        }
        busy=true;
        if(visible==this)draw();
        new Thread(()->{
            int done=0;
            try{
                if(!sources.persist(source))throw new IOException();
                Folder dir=single?null:new Folder(source);
                for(String id:entries.keySet()){
                    String name=entries.get(id);
                    Uri u=single?source:dir.byName.get(name);
                    if(u==null)continue;
                    try{
                        if(single || sources.legacy(id).exists()){
                            if(!sources.linkAudio(id,u))continue;
                            done++;
                        }
                        if(!single && !prefs.contains("sub:"+id)){
                            Uri sub=dir.sidecar(u,name);
                            if(sub!=null)sources.linkSubtitle(id,sub,true);
                        }
                    }catch(Exception ignored){}
                }
            }catch(Exception ignored){}
            String msg=single?(done>0?"已关联原文件":"关联失败，请确认文件内容一致且可长期读取"):
                "已转为直读 "+done+" 首，未核对成功的副本已保留";
            runOnUiThread(()->{
                busy=false;
                if(visible!=null){visible.load();visible.draw();}
                toast(msg);
            });
        }).start();
    }
    void manage(){
        Sheet d=new Sheet("管理歌单");
        d.note(list().optString("name")+" · "+items().length()+" 首");
        d.item("旧副本转为直读","释放空间",false,false,this::migrateMenu);
        d.item("重命名","",false,false,()->input("重命名歌单",list().optString("name"),false,s->{put(list(),"name",s);save();}));
        d.item("删除歌单","",false,true,()->confirm("删除「"+list().optString("name")+"」？收藏中的音频将保留。",()->{
                JSONArray removed=items();
                lists.remove(index);index=0;body=null;
                for(int i=0;i<removed.length();i++)removeFile(removed.optJSONObject(i));
                if(lists.length()==0) create("我的歌单");else save();
        }));
        d.show();
    }
    void options(int n){
        JSONArray a=items();
        JSONObject obj=a.optJSONObject(n);
        Sheet d=new Sheet("音频选项");
        d.note(TrackName.display(obj.optString("name")));
        d.item("播放次数",obj.optInt("count")+" 遍",false,false,()->counts(Collections.singleton(n)));
        String id=obj.optString("file");
        boolean has=sources.hasSub(id);
        d.item("重新关联原音频",sources.audio(id)==null?"旧副本":"直读",false,false,()->reconnect(obj));
        d.item(has?"更换字幕":"关联字幕","VTT / SRT / LRC",false,false,()->pickSub(obj));
        if(has)d.item("移除字幕","",false,true,()->confirm("移除此音频的字幕？收藏中也会同步移除。",()->{sources.removeSub(id);draw();}));
        boolean skip=obj.optBoolean("skip",false);
        d.item("顺序播放时跳过",skip?"已开启":"已关闭",skip,false,()->{
            put(obj,"skip",!skip);
            save();
        });
        if(n>0)d.item("上移一位","",false,false,()->swap(n,n-1));
        if(n+1<a.length())d.item("下移一位","",false,false,()->swap(n,n+1));
        d.item("从歌单移除","",false,true,()->confirm("从歌单移除这首音频？",()->{a.remove(n);removeFile(obj);save();}));
        d.show();
    }
    void swap(int n,int dest){
        JSONArray a=items();
        JSONObject obj=a.optJSONObject(n);
        try {a.put(n,a.get(dest));a.put(dest,obj);} catch(JSONException e){return;}
        save();
    }
    static final int WHOLE_FOLDER=10;
    void importDirectory(Uri tree){
        busy=true;
        if(visible==this)draw();
        int existing=-1;
        for(int i=0;i<lists.length();i++)
            if(tree.toString().equals(lists.optJSONObject(i).optString("directory")))existing=i;
        final int dest=existing;
        final Map<String,String> known=new HashMap<>();
        if(dest>=0){
            JSONArray old=lists.optJSONObject(dest).optJSONArray("items");
            for(int i=0;i<old.length();i++){
                String id=old.optJSONObject(i).optString("file");
                known.put(sources.audio(id),id);
            }
        }
        final String snapshot=lists.toString();
        new Thread(()->{
            try{
                Folder dir=new Folder(tree);
                Uri root=DocumentsContract.buildDocumentUriUsingTree(tree,DocumentsContract.getTreeDocumentId(tree));
                String title=displayName(root);
                if(title.trim().isEmpty())title="本地歌单";
                List<String> names=new ArrayList<>(dir.audio.values());
                names.sort(FolderPlan::compare);
                Map<String,String> captions=FolderPlan.captions(names,dir.byName.keySet());
                List<JSONObject> added=new ArrayList<>();
                SharedPreferences.Editor refs=prefs.edit();
                int linked=0,failed=0,seen=0;
                for(String name:names){
                    Uri audio=dir.byName.get(name);
                    String id=known.get(audio.toString());
                    if(id==null){
                        try(InputStream in=getContentResolver().openInputStream(audio)){
                            if(in==null || in.read()<0){failed++;continue;}
                        }catch(Exception unreadable){failed++;continue;}
                        id=UUID.randomUUID().toString();
                        JSONObject item=new JSONObject();
                        put(item,"file",id);put(item,"name",name);put(item,"count",1);
                        added.add(item);
                        refs.putString("audio:"+id,audio.toString());
                        known.put(audio.toString(),id);
                    }else seen++;
                    String caption=captions.get(name);
                    if(caption==null || sources.hasSub(id))continue;
                    Uri sub=dir.byName.get(caption);
                    try{
                        if(new Subtitles(Subtitles.read(getContentResolver().openInputStream(sub))).lines.isEmpty()){
                            failed++;continue;
                        }
                        refs.putString("sub:"+id,sub.toString());linked++;
                    }catch(Exception invalid){failed++;}
                }
                if(added.isEmpty() && dest<0){
                    finishDirectory(names.isEmpty()?"此目录没有音频，请选择音频所在目录":"没有可读取的音频，未创建歌单");
                    return;
                }
                JSONArray updated=new JSONArray(snapshot);
                int pos=dest;
                if(dest<0){
                    JSONObject entry=new JSONObject();
                    put(entry,"name",title);put(entry,"directory",tree.toString());put(entry,"items",new JSONArray());
                    pos=updated.length();updated.put(entry);
                }
                JSONArray songs=updated.getJSONObject(pos).getJSONArray("items");
                for(JSONObject song:added)songs.put(song);
                if(!refs.putString("lastFolder",tree.toString()).putString("lists",updated.toString())
                    .putInt("index",pos).commit())throw new IOException();
                finishDirectory("新增 "+added.size()+" 首 · 关联字幕 "+linked+" 份"+
                    (seen>0?" · 已有 "+seen+" 首":"")+(failed>0?" · 读取失败 "+failed+" 项":""));
            }catch(Exception e){finishDirectory("文件夹导入失败，请检查读取权限和剩余空间");}
        }).start();
    }
    void finishDirectory(String message){
        runOnUiThread(()->{
            busy=false;Player.status="";
            if(visible!=null){
                visible.load();visible.body=null;visible.selected.clear();visible.draw();
            }
            toast(message);
        });
    }
    static final int FOLDER=7;
    void folderPicker(){folderPicker(FOLDER);}
    void folderPicker(int request){
        startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION),request);
    }
    void pick(){
        Sheet menu=new Sheet("导入音频");
        menu.note("直接读取原文件，不复制音频和字幕。请保留原文件和读取权限。");
        menu.item("导入文件夹","自动建歌单",false,false,()->folderPicker(WHOLE_FOLDER));
        menu.item("旧副本转为直读","释放空间",false,false,this::migrateMenu);
        menu.item("从文件夹选音频","自动配字幕",false,false,this::folderPicker);
        String remembered=prefs.getString("lastFolder","");
        if(!remembered.isEmpty())menu.item("上次的文件夹","自动配字幕",false,false,()->openFolder(Uri.parse(remembered)));
        menu.item("直接选文件","音频 / 字幕",false,false,this::pickFiles);
        menu.show();
    }
    class Folder {
        final Uri tree;
        final Map<String,Uri> byName=new HashMap<>();
        final Map<String,String> audio=new HashMap<>();
        Folder(Uri tree){
            this.tree=tree;
            Uri children=DocumentsContract.buildChildDocumentsUriUsingTree(tree,DocumentsContract.getTreeDocumentId(tree));
            String[] cols={Document.COLUMN_DOCUMENT_ID,Document.COLUMN_DISPLAY_NAME,Document.COLUMN_MIME_TYPE};
            try(Cursor c=getContentResolver().query(children,cols,null,null,null)){
                if(c==null)throw new IllegalStateException();
                while(c.moveToNext()){
                    String id=c.getString(0),name=c.getString(1),type=c.getString(2);
                    if(name==null || Document.MIME_TYPE_DIR.equals(type))continue;
                    byName.put(name,DocumentsContract.buildDocumentUriUsingTree(tree,id));
                    if(!Subtitles.supported(name) && isAudio(name,type))audio.put(id,name);
                }
            }
        }
        Uri sidecar(Uri file,String name){
            if(!tree.getAuthority().equals(file.getAuthority()) || !DocumentsContract.isDocumentUri(Main.this,file)
                || !name.equals(audio.get(DocumentsContract.getDocumentId(file))))return null;
            String match=Subtitles.sidecar(name,byName.keySet());
            return match==null?null:byName.get(match);
        }
    }
    void openFolder(Uri tree){
        new Thread(()->{
            try{
                Folder dir=new Folder(tree);
                runOnUiThread(()->{
                    if(visible!=this || busy || Player.current!=null)return;
                    prefs.edit().putString("lastFolder",tree.toString()).apply();
                    if(dir.audio.isEmpty()){toast("此目录没有音频，请选择音频所在的子文件夹");return;}
                    Sheet sheet=new Sheet("选择音频");
                    sheet.note("只保存文件引用，自动关联同名 VTT。");
                    ArrayList<String> names=new ArrayList<>(dir.audio.values());
                    Collections.sort(names,String.CASE_INSENSITIVE_ORDER);
                    List<CheckBox> checks=new ArrayList<>();
                    button(sheet.content,"全选 / 全不选",pale,rose,false,()->{
                        boolean all=true;
                        for(CheckBox b:checks)if(!b.isChecked())all=false;
                        for(CheckBox b:checks)b.setChecked(!all);
                    });
                    for(String name:names){
                        CheckBox b=new CheckBox(this);
                        b.setText(name+(Subtitles.sidecar(name,dir.byName.keySet())!=null?"  ·  VTT":""));
                        b.setTextColor(ink);b.setMinHeight(dp(48));
                        b.setButtonTintList(android.content.res.ColorStateList.valueOf(rose));
                        checks.add(b);sheet.content.addView(b);
                    }
                    sheet.actions("导入",false,()->{
                        List<Uri> uris=new ArrayList<>();
                        for(int n=0;n<names.size();n++)if(checks.get(n).isChecked())uris.add(dir.byName.get(names.get(n)));
                        if(uris.isEmpty()){toast("请选择音频");return;}
                        sheet.dismiss();
                        importFiles(5,uris,dir);
                    });
                    sheet.show();
                });
            }catch(Exception e){runOnUiThread(()->toast("无法读取，请重新选择并授权文件夹"));}
        }).start();
    }
    boolean isAudio(String name,String mime){
        return (mime!=null && mime.startsWith("audio/")) ||
            name.toLowerCase(Locale.ROOT).matches(".*\\.(mp3|wav|ogg|m4a|aac|flac|opus|amr|wma|ape|aiff|mka|mid|webm)$");
    }
    Uri nearby(Uri audio,String name,List<Folder> dirs){
        for(Folder dir:dirs){
            Uri sub=dir.sidecar(audio,name);
            if(sub!=null)return sub;
        }
        return null;
    }
    void pickFiles(){
        startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
            .setType("*/*").putExtra(Intent.EXTRA_ALLOW_MULTIPLE,true),5);
    }
    protected void onActivityResult(int code,int result,Intent data){
        super.onActivityResult(code,result,data);
        if((code==8 || code==9) && result==RESULT_OK && data!=null && data.getData()!=null){
            migrate(data.getData(),code==9);return;
        }
        if((code==FOLDER || code==WHOLE_FOLDER) && result==RESULT_OK && data!=null && data.getData()!=null){
            Uri tree=data.getData();
            if(!sources.persist(tree)){toast("无法保留读取权限，请使用本地文件夹");return;}
            if(code==WHOLE_FOLDER)importDirectory(tree);else openFolder(tree);
            return;
        }
        if((code!=5 && code!=6)||result!=RESULT_OK||data==null)return;
        List<Uri> uris=new ArrayList<>();
        ClipData clip=data.getClipData();
        if(clip!=null) for(int i=0;i<clip.getItemCount();i++) uris.add(clip.getItemAt(i).getUri());
        else if(data.getData()!=null) uris.add(data.getData());
        importFiles(code,uris,null);
    }
    void importFiles(int code,List<Uri> uris,Folder selectedFolder){
        final String target=code==6?prefs.getString("subtitleTarget",""):"";
        busy=true;
        if(visible==this)draw();
        List<JSONObject> tracks=new ArrayList<>();
        for(int i=0;i<items().length();i++)tracks.add(items().optJSONObject(i));
        new Thread(()->{
            List<Folder> dirs=new ArrayList<>();
            if(selectedFolder!=null)dirs.add(selectedFolder);
            else if(code==5){
                for(UriPermission perm:getContentResolver().getPersistedUriPermissions()){
                    if(!perm.isReadPermission() || !DocumentsContract.isTreeUri(perm.getUri()))continue;
                    boolean relevant=false;
                    for(Uri u:uris)if(perm.getUri().getAuthority().equals(u.getAuthority()))relevant=true;
                    if(relevant)try{dirs.add(new Folder(perm.getUri()));}catch(Exception ignored){}
                }
            }
            Map<String,Uri> automatic=new HashMap<>();
            List<JSONObject> added=new ArrayList<>();
            Map<Uri,String> subs=new LinkedHashMap<>();
            for(Uri u:uris){
                String name=displayName(u);
                if(code==6 || Subtitles.supported(name)){subs.put(u,name);continue;}
                String id=UUID.randomUUID().toString();
                try{
                    String mime=getContentResolver().getType(u);
                    if(!isAudio(name,mime))continue;
                    if(!sources.linkAudio(id,u))continue;
                    JSONObject o=new JSONObject();
                    put(o,"name",name);put(o,"file",id);put(o,"count",1);
                    added.add(o);tracks.add(o);
                    try{
                        Uri sub=nearby(u,name,dirs);
                        if(sub!=null)automatic.put(id,sub);
                    }catch(Exception ignored){}
                }catch(Exception e){continue;}
            }
            List<String> names=new ArrayList<>();
            for(JSONObject song:tracks)names.add(song.optString("name"));
            Map<String,List<Uri>> matches=new HashMap<>();
            for(Uri u:subs.keySet()){
                int n=Subtitles.match(subs.get(u),names);
                String id=code==6?target:n<0?"":tracks.get(n).optString("file");
                if(!id.isEmpty() && (sources.audio(id)!=null || sources.legacy(id).isFile()))
                    matches.computeIfAbsent(id,k->new ArrayList<>()).add(u);
            }
            int linked=0,unused=0;
            for(String id:matches.keySet()){
                List<Uri> candidates=matches.get(id);
                String audio="";
                for(JSONObject t:tracks)if(id.equals(t.optString("file"))){audio=t.optString("name");break;}
                int best=-1;
                Uri choice=null;
                for(Uri u:candidates){
                    int score=Subtitles.preference(subs.get(u),audio);
                    if(score>best){best=score;choice=u;}
                    else if(score==best)choice=null;
                }
                if(choice==null)continue;
                try{sources.linkSubtitle(id,choice,false);linked++;unused+=candidates.size()-1;}catch(Exception ignored){}
            }
            int failures=uris.size()-added.size()-linked-unused;
            for(Map.Entry<String,Uri> e:automatic.entrySet()){
                if(sources.hasSub(e.getKey()))continue;
                try{sources.linkSubtitle(e.getKey(),e.getValue(),false);linked++;}catch(Exception err){failures++;}
            }
            String message="音频 "+added.size()+" 首 · 字幕 "+linked+" 份"+
                (unused>0?" · 其他版本跳过 "+unused+" 份":"")+(failures>0?" · 未导入 "+failures+" 项，请检查格式和长期读取权限":"");
            runOnUiThread(()->{
                for(JSONObject o:added)items().put(o);
                busy=false;save();
                if(visible!=null&&visible!=this){visible.load();visible.draw();}
                toast(message);
            });
        }).start();
    }
}