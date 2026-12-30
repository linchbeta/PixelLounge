// SPDX-License-Identifier: GPL-3.0-or-later
package local.brick.player;

import android.app.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.text.TextUtils;
import android.view.*;
import android.widget.*;
import android.util.TypedValue;

/** TV dialog shared by the library and game processes. Sizes in 720p units. */
class TVPanel extends Dialog {
    static final int WHITE=0xfff5fbff,MINT=0xff56f4dc,SOFT=0xffaecddd,INK=0xff072939,
        DEEP=0xff08182b,SURFACE=0xff17354c,MUTED=0xff597388,GOLD=0xffffcf79;
    final Activity owner;
    final LinearLayout body;
    final float scale;
    final int inner;
    View initial;
    private int held=-1,lastDir;
    private View pressed;
    private long repeat;
    TVPanel(Activity context,int width,String name){
        super(context,android.R.style.Theme_Material_NoActionBar_Fullscreen);
        owner=context;
        android.util.DisplayMetrics d=context.getResources().getDisplayMetrics();
        scale=Math.min(d.widthPixels/1280f,d.heightPixels/720f);
        inner=width-72;
        Window w=getWindow();
        w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        w.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
        w.setWindowAnimations(0);
        w.getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN|View.SYSTEM_UI_FLAG_HIDE_NAVIGATION|View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
        FrameLayout veil=new FrameLayout(context);
        veil.setBackgroundColor(0xb9020c1b);
        body=box(false);
        GradientDrawable bg=new GradientDrawable(GradientDrawable.Orientation.TL_BR,new int[]{0xff13374a,0xff0b2136,0xff0a192d});
        bg.setCornerRadius(px(26));bg.setStroke(px(1.5f),0xff316075);
        body.setBackground(bg);
        body.setPadding(px(36),px(29),px(36),px(30));
        veil.addView(body,new FrameLayout.LayoutParams(px(width),-2,Gravity.CENTER));
        setContentView(veil);
        setTitle("org.pixellounge.tv/"+name);
        setCancelable(true);
    }
    int px(float n){return Math.round(n*scale);}
    GradientDrawable pill(int color,int rad){
        GradientDrawable g=new GradientDrawable();g.setColor(color);g.setCornerRadius(px(rad));return g;
    }
    LinearLayout box(boolean horizontal){
        LinearLayout v=new LinearLayout(owner);v.setOrientation(horizontal?LinearLayout.HORIZONTAL:LinearLayout.VERTICAL);
        v.setGravity(Gravity.CENTER_VERTICAL);return v;
    }
    <T extends View>T put(LinearLayout parent,T v,int w,int h,int gap){
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(w<0?w:px(w),h<0?h:px(h));
        if(parent.getOrientation()==LinearLayout.HORIZONTAL)lp.leftMargin=px(gap);else lp.topMargin=px(gap);
        parent.addView(v,lp);return v;
    }
    TextView text(String label,int size,int color,boolean bold){
        TextView v=new TextView(owner);v.setText(label);
        v.setTextSize(TypedValue.COMPLEX_UNIT_PX,px(size));v.setTextColor(color);
        v.setTypeface(Typeface.create("sans-serif",bold?Typeface.BOLD:Typeface.NORMAL));
        v.setIncludeFontPadding(false);v.setGravity(Gravity.CENTER_VERTICAL);v.setSingleLine(true);
        v.setEllipsize(TextUtils.TruncateAt.END);
        return v;
    }
    TextView center(String s,int size,int color){
        TextView t=text(s,size,color,false);t.setGravity(Gravity.CENTER);return t;
    }
    TextView button(String label,Runnable action){
        TextView v=text(label,21,WHITE,true);
        v.setGravity(Gravity.CENTER);v.setPadding(px(5),0,px(5),0);
        v.setFocusable(true);v.setClickable(true);v.setId(View.generateViewId());
        v.setDefaultFocusHighlightEnabled(false);
        v.setOnClickListener(k->action.run());
        v.setOnFocusChangeListener((k,on)->style(v,on));style(v,false);
        return v;
    }
    void style(TextView v,boolean on){
        GradientDrawable g=pill(on?MINT:SURFACE,12);
        g.setStroke(px(1),on?0xff98fff0:0xff28516a);
        v.setBackground(g);v.setTextColor(on?INK:WHITE);
    }
    void heading(String title,String sub){
        LinearLayout row=put(body,box(true),-1,45,0);
        put(row,new View(owner),6,27,0).setBackground(pill(MINT,3));
        int w=Math.min(inner/2,270);
        put(row,text(title,30,WHITE,true),w,44,13);
        TextView context=put(row,text(sub,20,MINT,false),inner-w-22,44,0);
        context.setGravity(Gravity.END|Gravity.CENTER_VERTICAL);
    }
    TextView note(String s,int gap){
        TextView t=text(s,20,SOFT,false);t.setSingleLine(false);t.setLineSpacing(px(5),1f);
        return put(body,t,-1,-2,gap);
    }
    @Override protected void onStart(){
        super.onStart();getWindow().setLayout(-1,-1);
        if(initial!=null)initial.requestFocus();
    }
    void move(int dir){
        View current=getCurrentFocus();
        if(current!=null){
            View next=current.focusSearch(dir);
            if(next!=null&&next.isShown())next.requestFocus();
        }else if(initial!=null)initial.requestFocus();
    }
    @Override public boolean dispatchKeyEvent(KeyEvent e){
        int k=e.getKeyCode();boolean down=e.getAction()==KeyEvent.ACTION_DOWN;
        if(k==4||k==97||k==111){
            if(!down&&!e.isCanceled())onBackPressed();
            return true;
        }
        if(k>=19&&k<=22){
            if(down&&(e.getRepeatCount()==0||e.getRepeatCount()%2==1))
                move(k==19?View.FOCUS_UP:k==20?View.FOCUS_DOWN:k==21?View.FOCUS_LEFT:View.FOCUS_RIGHT);
            return true;
        }
        if(k==23||k==66||k==96||k==160||k==108){
            if(down){
                if(e.getRepeatCount()==0){held=k;pressed=getCurrentFocus();}
            }else if(k==held){
                View v=pressed;pressed=null;held=-1;
                if(!e.isCanceled()&&v!=null&&v==getCurrentFocus()&&v.isEnabled())v.performClick();
            }
            return true;
        }
        return super.dispatchKeyEvent(e);
    }
    @Override public boolean dispatchGenericMotionEvent(MotionEvent e){
        if(e.isFromSource(InputDevice.SOURCE_JOYSTICK)&&e.getAction()==MotionEvent.ACTION_MOVE){
            float x=e.getAxisValue(MotionEvent.AXIS_HAT_X),y=e.getAxisValue(MotionEvent.AXIS_HAT_Y);
            if(x==0&&y==0){x=e.getAxisValue(MotionEvent.AXIS_X);y=e.getAxisValue(MotionEvent.AXIS_Y);}
            if(Math.max(Math.abs(x),Math.abs(y))<.55f){lastDir=0;return true;}
            int dir=Math.abs(x)>Math.abs(y)?(x<0?View.FOCUS_LEFT:View.FOCUS_RIGHT):(y<0?View.FOCUS_UP:View.FOCUS_DOWN);
            if(lastDir!=dir||e.getEventTime()>repeat){
                move(dir);repeat=e.getEventTime()+(dir==lastDir?155:360);lastDir=dir;
            }
            return true;
        }
        return super.dispatchGenericMotionEvent(e);
    }
    static TVPanel question(Activity owner,String title,String sub,String desc,String back,String ok,boolean safe,Runnable yes){
        return question(owner,title,sub,desc,back,ok,safe,yes,null);
    }
    static TVPanel question(Activity owner,String title,String sub,String desc,String back,String ok,boolean safe,Runnable yes,Runnable alternate){
        TVPanel d=new TVPanel(owner,768,"Confirm");
        d.heading(title,sub);d.note(desc,18);
        LinearLayout row=d.put(d.body,d.box(true),-1,58,32);
        TextView cancel=d.put(row,d.button(back,()->{
            if(alternate==null)d.cancel();else{d.dismiss();alternate.run();}
        }),333,56,0);
        TextView proceed=d.put(row,d.button(ok,()->{d.dismiss();yes.run();}),346,56,16);
        d.initial=safe?cancel:proceed;
        return d;
    }
}
