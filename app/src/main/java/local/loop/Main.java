package local.loop;

import android.app.*;
import android.content.*;
import android.database.Cursor;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.*;
import android.provider.OpenableColumns;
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
    ScrollView body;
    LinearLayout page;
    public void onCreate(Bundle b) {
        super.onCreate(b);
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
    }
    void save(){
        prefs.edit().putString("lists",lists.toString()).putInt("index",index).apply();
        Player.status="";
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
        index=lists.length()-1;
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
        if(Player.current!=null) toast("请先停止播放再编辑或切换歌单");
        else if(busy) toast("正在导入，请稍候");
        else r.run();
    }
    void toast(String s){Toast.makeText(this,s,Toast.LENGTH_SHORT).show();}
    final ArrayList<Runnable> rowUpdates=new ArrayList<>();
    Timeline timeline;
    TextView nowPlaying,pauseButton;
    int highlighted;
    void refreshPlayback(){
        Player p=Player.current;
        if(p==null || timeline==null || timeline.player!=p){
            draw();
            return;
        }
        int next=p.seq.index;
        if(next!=highlighted){
            rowUpdates.get(highlighted).run();
            rowUpdates.get(next).run();
            highlighted=next;
        }
        nowPlaying.setText(Player.status);
        pauseButton.setText(p.paused?"▶  继续":"暂停");
        if(!p.ready)timeline.reset();
    }
    void draw(){
        timeline=null;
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
        button(top,"＋ 新建歌单",pale,ink,false,()->edit(()->input("新建歌单","",false,this::create)));
        LinearLayout chooser=box(false);
        page.addView(chooser);
        button(chooser,list().optString("name")+"  ▾",rose,white,true,()->edit(this::choose));
        button(chooser,"管理",white,ink,false,()->edit(this::manage));
        long total=0;
        for(int i=0;i<a.length();i++) if(!a.optJSONObject(i).optBoolean("skip",false))
            total+=a.optJSONObject(i).optInt("count");
        LinearLayout info=box(false);
        page.addView(info);
        label(info,a.length()+" 首  ·  顺播 "+total+" 遍",14,rose,true);
        button(info,busy?"导入中…":"＋ 导入音频",pale,rose,false,()->edit(this::pick));
        }
        body=new ScrollView(this);
        page.addView(body,new LinearLayout.LayoutParams(-1,0,1));
        LinearLayout rows=box(true);
        body.addView(rows);
        if(!multi && a.length()>1) body.setOnDragListener(new SortListener(rows));
        if(a.length()==0) {
            TextView t=label(rows,"还没有音频\n\n点击「导入音频」选择本地文件\n支持一次选择多个文件",16,rose,false);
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
            boolean active=Player.current!=null && Player.current.seq.index==i;
            TextView marker=label(row,multi?(checked?"●":"○"):active?"▶":String.format(Locale.ROOT,"%02d",i+1),multi?22:14,rose,false);
            marker.setGravity(Gravity.CENTER);
            marker.setSingleLine();
            marker.setPadding(0,dp(7),0,dp(7));
            if(i==0 && !multi) markerWidth=Math.max(markerWidth,
                (int)Math.ceil(marker.getPaint().measureText(String.format(Locale.ROOT,"%02d",a.length())))+dp(8));
            marker.setLayoutParams(new LinearLayout.LayoutParams(markerWidth,-2));
            TextView title=label(row,TrackName.display(song.optString("name")),16,active?rose:ink,true);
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
                TextView countButton=button(row,song.optInt("count")+" 遍",active?rose:pale,active?white:rose,false,
                    ()->edit(()->counts(Collections.singleton(n))));
                rowUpdates.add(()->{
                    boolean playing=Player.current.seq.index==n;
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
                confirm("删除选中的 "+selected.size()+" 首音频副本？",()->{
                    for(int i=a.length()-1;i>=0;i--) if(selected.contains(i)){
                        removeFile(a.optJSONObject(i));a.remove(i);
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
            highlighted=Player.current.seq.index;
            timeline=new Timeline(panel,Player.current);
        }
        LinearLayout controls=box(false);panel.addView(controls,new LinearLayout.LayoutParams(-1,-2));
        Player player=Player.current;
        pauseButton=button(controls,player==null?"▶  播放歌单":player.paused?"▶  继续":"暂停",0xffffacd2,ink,true,()->{
            if(player!=null) player.toggle();
            else if(busy || a.length()==0) toast(busy?"请等待导入完成":"请先导入音频");
            else {
                boolean[] skipped=new boolean[a.length()];
                for(int n=0;n<a.length();n++) skipped[n]=a.optJSONObject(n).optBoolean("skip",false);
                int first=Sequence.nextPlayable(skipped,0);
                if(first==a.length())toast("全部音频均为仅点播，请点击音频播放");
                else playFrom(first);
            }
        });
        if(player!=null) button(controls,"■  停止",rose,white,true,()->player.finishList("已停止"));
        setContentView(page);
    }
    void playFrom(int track){
        if(busy){toast("请等待导入完成");return;}
        if(Player.current!=null) Player.current.jump(track);
        else startForegroundService(new Intent(this,Player.class)
            .putExtra("index",index).putExtra("track",track));
    }
    final Handler timer=new Handler(Looper.getMainLooper());
    class Timeline implements Runnable, SeekBar.OnSeekBarChangeListener {
        final Player player;
        final SeekBar bar=new SeekBar(Main.this);
        final TextView elapsed,total;
        android.media.MediaPlayer source;
        boolean dragging;
        Timeline(LinearLayout panel,Player p){
            player=p;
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
        void reset(){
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
            if(player.ready && !dragging){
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
            timer.postDelayed(this,player.ready?250:100);
        }
        public void onStartTrackingTouch(SeekBar b){dragging=true;}
        public void onProgressChanged(SeekBar b,int ms,boolean user){
            elapsed.setText(PlaybackTime.format(ms));
            if(user && !dragging)seek(ms);
        }
        public void onStopTrackingTouch(SeekBar b){
            dragging=false;
            seek(b.getProgress());
        }
        void seek(int ms){
            if(player==Player.current && player.ready && source==player.media)
                source.seekTo((long)ms,android.media.MediaPlayer.SEEK_CLOSEST);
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
        field.setSingleLine();
        if(number) field.setInputType(2);
        field.setText(initial);field.selectAll();
        TextView error=label(d.content,"",13,danger,false);
        error.setVisibility(View.GONE);
        Runnable submit=()->{
            String value=field.getText().toString().trim();
            if(number?!value.matches("[1-9][0-9]{0,3}"):value.length()<1||value.length()>30){
                error.setText(number?"请输入 1 到 9999 的整数":"请输入 1 到 30 个字符");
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
            d.item(entry.optString("name"),entry.optJSONArray("items").length()+" 首",n==index,false,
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
    void removeFile(JSONObject o){new File(getFilesDir(),o.optString("file")).delete();}
    void manage(){
        Sheet d=new Sheet("管理歌单");
        d.note(list().optString("name")+" · "+items().length()+" 首");
        d.item("重命名","",false,false,()->input("重命名歌单",list().optString("name"),false,s->{put(list(),"name",s);save();}));
        d.item("删除歌单","",false,true,()->confirm("删除「"+list().optString("name")+"」和其中的所有音频副本？",()->{
                for(int i=0;i<items().length();i++) removeFile(items().optJSONObject(i));
                lists.remove(index);index=0;body=null;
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
    void pick(){
        startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
            .setType("audio/*").putExtra(Intent.EXTRA_ALLOW_MULTIPLE,true),5);
    }
    protected void onActivityResult(int code,int result,Intent data){
        super.onActivityResult(code,result,data);
        if(code!=5||result!=RESULT_OK||data==null)return;
        List<Uri> uris=new ArrayList<>();
        ClipData clip=data.getClipData();
        if(clip!=null) for(int i=0;i<clip.getItemCount();i++) uris.add(clip.getItemAt(i).getUri());
        else if(data.getData()!=null) uris.add(data.getData());
        busy=true;
        if(visible==this)draw();
        new Thread(()->{
            List<JSONObject> added=new ArrayList<>();
            for(Uri u:uris){
                File file=new File(getFilesDir(),UUID.randomUUID().toString());
                try {
                    String name="音频";
                    try(Cursor c=getContentResolver().query(u,new String[]{OpenableColumns.DISPLAY_NAME},null,null,null)){
                        if(c!=null && c.moveToFirst()) name=c.getString(0);
                    }
                    try(InputStream in=getContentResolver().openInputStream(u);OutputStream out=new FileOutputStream(file)){
                        byte[] buf=new byte[65536];int len;
                        while((len=in.read(buf))!=-1)out.write(buf,0,len);
                    }
                    if(file.length()==0)throw new IOException();
                    JSONObject o=new JSONObject();
                    put(o,"name",name);put(o,"file",file.getName());put(o,"count",1);added.add(o);
                }catch(Exception e){file.delete();}
            }
            runOnUiThread(()->{
                for(JSONObject o:added)items().put(o);
                busy=false;save();
                if(visible!=null&&visible!=this){visible.load();visible.draw();}
                toast("已导入 "+added.size()+" 首，失败 "+(uris.size()-added.size())+" 首");
            });
        }).start();
    }
}
