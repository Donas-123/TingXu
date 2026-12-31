package local.loop;

import android.content.Context;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.view.*;
import android.widget.*;

final class Transport extends LinearLayout {
    enum Icon { PREVIOUS, PAUSE, PLAY, NEXT, STOP }

    static final class Key extends View {
        private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path triangle=new Path();
        private Icon icon;

        Key(Context c,Icon initial){
            super(c);
            triangle.moveTo(-6,-9);
            triangle.lineTo(8,0);
            triangle.lineTo(-6,9);
            triangle.close();
            boolean primary=initial==Icon.PAUSE;
            GradientDrawable bg=new GradientDrawable();
            bg.setCornerRadius(15*c.getResources().getDisplayMetrics().density);
            bg.setColor(primary?0xffffacd2:initial==Icon.STOP?0xffbd2868:0xff783552);
            setBackground(bg);
            paint.setColor(primary?0xff502039:0xffffedf6);
            setIcon(initial);
        }
        void setIcon(Icon value){
            if(icon==value)return;
            icon=value;
            setContentDescription(icon==Icon.PLAY?"继续":icon==Icon.PAUSE?"暂停":
                icon==Icon.STOP?"停止":icon==Icon.NEXT?"下一曲":"上一曲");
            invalidate();
        }
        @Override public CharSequence getAccessibilityClassName(){return Button.class.getName();}
        @Override protected void drawableStateChanged(){
            super.drawableStateChanged();
            setAlpha(!isEnabled()?.36f:isPressed()?.65f:1f);
        }
        @Override protected void onDraw(Canvas c){
            super.onDraw(c);
            float scale=Math.min(getWidth(),getHeight())/45f;
            c.save();
            c.translate(getWidth()/2f,getHeight()/2f);
            c.scale(scale,scale);
            switch(icon){
                case STOP:c.drawRoundRect(-7,-7,7,7,2,2,paint);break;
                case PAUSE:
                    c.drawRoundRect(-7,-8,-2,8,1,1,paint);
                    c.drawRoundRect(2,-8,7,8,1,1,paint);break;
                case PLAY:c.drawPath(triangle,paint);break;
                default:
                    if(icon==Icon.PREVIOUS)c.scale(-1,1);
                    c.drawRoundRect(6,-8,9,8,1,1,paint);
                    c.translate(-3,0);
                    c.drawPath(triangle,paint);
            }
            c.restore();
        }
    }

    final Key previous,pause,next;
    final Player player;
    Transport(Context c,Player p){
        super(c);
        player=p;
        setOrientation(HORIZONTAL);
        previous=key(Icon.PREVIOUS,()->move(-1));
        pause=key(Icon.PAUSE,p::toggle);
        next=key(Icon.NEXT,()->move(1));
        key(Icon.STOP,()->p.finishList("已停止"));
        sync();
    }
    LayoutParams keyParams(){
        int margin=Math.round(2*getResources().getDisplayMetrics().density);
        LayoutParams params=new LayoutParams(0,-1,1);
        params.setMargins(margin,0,margin,0);
        return params;
    }
    Key key(Icon icon,Runnable action){
        Key k=new Key(getContext(),icon);
        addView(k,keyParams());
        k.setOnClickListener(v->{
            if(Player.current!=player)return;
            action.run();
            if(Player.current==player)sync();
        });
        return k;
    }
    void move(int direction){
        int target=player.seq.neighbor(direction);
        if(target>=0)player.jump(target);
    }
    void sync(){
        pause.setIcon(player.paused?Icon.PLAY:Icon.PAUSE);
        previous.setEnabled(player.seq.neighbor(-1)>=0);
        next.setEnabled(player.seq.neighbor(1)>=0);
    }
}