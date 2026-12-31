package local.loop;

import android.app.Activity;
import android.os.*;
import android.view.*;
import android.widget.*;
import android.content.pm.ActivityInfo;
import android.content.res.Configuration;
import android.graphics.drawable.GradientDrawable;

public class SubtitlePage extends Activity {
    final Handler timer=new Handler(Looper.getMainLooper());
    TextView words;
    ScrollView scroll;
    String last=null;
    FrameLayout controls;
    Transport transport;
    TextView rotate,elapsed,total;
    SeekBar bar;
    android.media.MediaPlayer source;
    boolean dragging;
    long holdUntil;
    TextView clockLabel(LinearLayout row,String initial){
        TextView stamp=new TextView(this);
        stamp.setText(initial);
        stamp.setTextColor(0xffffedf6);
        stamp.setGravity(Gravity.CENTER);
        stamp.setTypeface(android.graphics.Typeface.MONOSPACE);
        stamp.setSingleLine();
        stamp.setAutoSizeTextTypeUniformWithConfiguration(9,13,1,android.util.TypedValue.COMPLEX_UNIT_SP);
        row.addView(stamp,new LinearLayout.LayoutParams(dp(66),dp(48)));
        return stamp;
    }
    void addTimeline(){
        LinearLayout row=new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        GradientDrawable bg=new GradientDrawable();
        bg.setColor(0xff502039);
        bg.setCornerRadius(dp(25));
        row.setBackground(bg);
        controls.addView(row,new FrameLayout.LayoutParams(-1,dp(50),Gravity.BOTTOM));
        elapsed=clockLabel(row,"00:00");
        bar=new SeekBar(this);
        bar.setEnabled(false);
        bar.setContentDescription("音频进度，拖动预览字幕");
        android.content.res.ColorStateList pink=android.content.res.ColorStateList.valueOf(0xffffacd2);
        bar.setThumbTintList(pink);
        bar.setProgressTintList(pink);
        bar.setProgressBackgroundTintList(android.content.res.ColorStateList.valueOf(0xff96627d));
        row.addView(bar,new LinearLayout.LayoutParams(0,dp(48),1));
        total=clockLabel(row,"--:--");
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            public void onStartTrackingTouch(SeekBar b){dragging=true;}
            public void onProgressChanged(SeekBar b,int ms,boolean user){
                String time=PlaybackTime.format(ms);
                if(!time.contentEquals(elapsed.getText()))elapsed.setText(time);
                if(user){
                    if(Player.current!=null)show(Player.current.captionAt(ms,true));
                    if(!dragging)seek(ms);
                }
            }
            public void onStopTrackingTouch(SeekBar b){
                if(!dragging)return;
                dragging=false;
                seek(b.getProgress());
            }
        });
    }
    void seek(int ms){
        Player p=Player.current;
        if(p==null || !p.ready || p.media!=source)return;
        source.seekTo((long)ms,android.media.MediaPlayer.SEEK_CLOSEST);
        // Keep the preview stable while the asynchronous seek settles.
        holdUntil=SystemClock.uptimeMillis()+250;
    }
    int position(Player p){
        if(source!=p.media || !p.ready){
            source=p.media;
            dragging=false;
            holdUntil=0;
            bar.setEnabled(false);
            bar.setProgress(0,false);
            total.setText("--:--");
        }
        if(!p.ready)return 0;
        if(!bar.isEnabled()){
            int duration=source.getDuration();
            if(duration>0){
                bar.setMax(duration);
                total.setText(PlaybackTime.format(duration));
                bar.setEnabled(true);
            }
        }
        if(dragging || SystemClock.uptimeMillis()<holdUntil)return bar.getProgress();
        int ms=source.getCurrentPosition();
        bar.setProgress(ms,false);
        return ms;
    }
    int dp(int value){return Math.round(value*getResources().getDisplayMetrics().density);}
    TextView control(String text,int side,View.OnClickListener action){
        TextView button=new TextView(this);
        button.setText(text);
        button.setTextSize(15);
        button.setTextColor(0xffffd3e9);
        button.setGravity(Gravity.CENTER);
        button.setPadding(dp(16),0,dp(16),0);
        button.setMinHeight(dp(48));
        GradientDrawable bg=new GradientDrawable();
        bg.setCornerRadius(dp(24));
        bg.setColor(0xff502039);
        button.setBackground(bg);
        button.setOnClickListener(action);
        controls.addView(button,new FrameLayout.LayoutParams(-2,-2,Gravity.TOP|side));
        return button;
    }
    boolean landscape(){
        return getResources().getConfiguration().orientation==Configuration.ORIENTATION_LANDSCAPE;
    }
    void arrangeButtons(){
        if(transport==null)return;
        int usable=controls.getWidth()-controls.getPaddingLeft()-controls.getPaddingRight();
        int space=usable-2*Math.max(rotate.getMeasuredWidth(),controls.getChildAt(0).getMeasuredWidth())-dp(20);
        boolean top=space>=dp(208);
        FrameLayout.LayoutParams lp=new FrameLayout.LayoutParams(
            Math.min(dp(288),top?space:usable),dp(48),Gravity.CENTER_HORIZONTAL|(top?Gravity.TOP:Gravity.BOTTOM));
        lp.bottomMargin=top?0:dp(56);
        transport.setLayoutParams(lp);
        boolean show=controls.getVisibility()==View.VISIBLE;
        int margin=dp(24);
        words.setPadding(margin,show?dp(70):dp(12),margin,show?dp(top?70:128):dp(12));
    }
    void updateRotation(){
        rotate.setText(landscape()?"↻  转竖屏":"↻  转横屏");
        getWindow().getDecorView().setSystemUiVisibility(5894);
    }
    @Override public void onConfigurationChanged(Configuration config){
        super.onConfigurationChanged(config);
        updateRotation();
        controls.requestApplyInsets();
    }
    public void onCreate(Bundle state){
        super.onCreate(state);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        scroll=new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(0xff24101e);
        words=new TextView(this);
        words.setGravity(Gravity.CENTER);
        words.setTextColor(0xffffedf6);
        words.setTextSize(42);
        words.setLineSpacing(0,1.18f);
        int pad=(int)(24*getResources().getDisplayMetrics().density);
        words.setPadding(pad,dp(12),pad,dp(12));
        scroll.addView(words);
        FrameLayout root=new FrameLayout(this);
        root.setBackgroundColor(0xff24101e);
        root.addView(scroll);
        controls=new FrameLayout(this);
        controls.setVisibility(View.INVISIBLE);
        root.addView(controls);
        control("退出",Gravity.START,v->finish()).setContentDescription("退出字幕页，继续播放");
        rotate=control("",Gravity.END,v->setRequestedOrientation(landscape()
            ?ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
            :ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE));
        words.setOnClickListener(v->{
            controls.setVisibility(controls.isShown()?View.INVISIBLE:View.VISIBLE);
            arrangeButtons();
        });
        root.setOnApplyWindowInsetsListener((v,insets)->{
            int left=0,top=0,right=0,bottom=0;
            if(Build.VERSION.SDK_INT>=28 && insets.getDisplayCutout()!=null){
                DisplayCutout cut=insets.getDisplayCutout();
                left=cut.getSafeInsetLeft();top=cut.getSafeInsetTop();
                right=cut.getSafeInsetRight();bottom=cut.getSafeInsetBottom();
            }
            v.setPadding(left,top,right,bottom);
            return insets;
        });
        controls.setPadding(dp(14),dp(10),dp(14),dp(16));
        addTimeline();
        Player p=Player.current;
        if(p==null){finish();return;}
        transport=new Transport(this,p);
        controls.addView(transport,new FrameLayout.LayoutParams(dp(208),dp(48),Gravity.TOP|Gravity.CENTER_HORIZONTAL));
        controls.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->{
            if(r-l!=or-ol || b-t!=ob-ot)arrangeButtons();
        });
        setContentView(root);
        updateRotation();
    }
    void show(String text){
        if(text.equals(last))return;
        last=text;
        words.setText(text);
        scroll.scrollTo(0,0);
    }
    void tick(){
        Player p=Player.current;
        if(p==null){finish();return;}
        transport.sync();
        show(p.captionAt(position(p),true));
        timer.postDelayed(this::tick,80);
    }
    protected void onStart(){super.onStart();tick();}
    protected void onStop(){dragging=false;timer.removeCallbacksAndMessages(null);super.onStop();}
}