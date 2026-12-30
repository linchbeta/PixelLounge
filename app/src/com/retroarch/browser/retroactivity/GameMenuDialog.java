// SPDX-License-Identifier: GPL-3.0-or-later
package com.retroarch.browser.retroactivity;

import android.app.Activity;
import android.app.Dialog;
import android.graphics.*;
import android.graphics.drawable.ColorDrawable;
import android.text.TextPaint;
import android.text.TextUtils;
import android.view.*;
import android.widget.Button;
import java.io.IOException;
import java.io.InputStream;

/** TV game overlay. Coordinates are in 720p design units, never physical pixels. */
final class GameMenuDialog extends Dialog {
    interface Action { void select(int choice); }
    static final int RESUME=0,STATES=1,START=2,SELECT=3,DIAGNOSTICS=4,REASSIGN=5,EXIT=6,SAVE_EXIT=7;
    private static final String[] LABEL={"继续游戏","即时存档 / 读档","开始 / 暂停","选择 / 投币","输入诊断","重新分配手柄","退出游戏"};
    private static final String TEST_HINT="查看游戏输入记录，实时测试手柄。";
    private static final String RESTART_HINT="先暂存进度，重启游戏后自动恢复。";
    private static final String PLAYER_HINT="手柄自动分配，异常时可手动重试。";
    private static final int WHITE=0xfff5fbff, MINT=0xff56f4dc, SOFT=0xffaccaDC,
            INK=0xff062736, CORAL=0xffff9a91;
    private static final int WIDTH=512,HEIGHT=664;
    private static final int[] ROW_TOP={135,198,261,324,387,450,525};
    private final Panel panel;
    private final Action action;
    private final String title,controllers;
    private final TextPaint pen=new TextPaint(Paint.ANTI_ALIAS_FLAG|Paint.SUBPIXEL_TEXT_FLAG);
    private final Typeface regular=Typeface.create("sans-serif",Typeface.NORMAL);
    private final Typeface medium=Typeface.create("sans-serif-medium",Typeface.NORMAL);
    private final Bitmap landscape;
    private final RectF banner=new RectF(0,0,WIDTH,144);
    private final Path clip=new Path();
    private final Row[] rows=new Row[LABEL.length];
    private boolean confirm;
    private int held=-1,axis;
    private float scale;

    GameMenuDialog(Activity owner,String name,int pads,Action action){
        super(owner,android.R.style.Theme_Translucent_NoTitleBar_Fullscreen);
        this.action=action;
        title=TextUtils.isEmpty(name)?"像素客厅":name;
        String hint=owner.getIntent().getStringExtra("XBOX_HINT");
        controllers=pads==0?"遥控器单人操作    ·    OK 是 A，返回是 B":
                hint!=null?(pads==1?"共用玩家一":"独立手柄")+"  ·  "+hint:
                pads==1?"手柄与遥控器共用玩家一":pads+" 只手柄独立操作    ·    遥控器控制菜单";
        Bitmap bg=null;
        try(InputStream in=owner.getAssets().open("menu-sunset.png")){
            bg=BitmapFactory.decodeStream(in);
        }catch(IOException ignored){ /* Solid background remains usable. */ }
        landscape=bg;
        Window w=getWindow();
        w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        w.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
        w.setWindowAnimations(0);
        w.getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN
                |View.SYSTEM_UI_FLAG_HIDE_NAVIGATION|View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
        panel=new Panel();
        for(int i=0;i<rows.length;i++){
            rows[i]=new Row(i);
            panel.addView(rows[i]);
        }
        setContentView(panel);
        setTitle("游戏菜单");
        setCancelable(true);
    }

    @Override protected void onStart(){
        super.onStart();
        getWindow().setLayout(-1,-1);
        rows[RESUME].requestFocus();
    }

    void focusReassign(){
        if(!confirm)rows[REASSIGN].requestFocus();
    }

    private void choose(int i){
        if(i==EXIT&&!confirm){confirmation(true);return;}
        if(!confirm&&(i==STATES||i==DIAGNOSTICS)){action.select(i);return;}
        action.select(i==STATES?SAVE_EXIT:i);
        dismiss();
    }
    private void confirmation(boolean show){
        confirm=show;
        rows[START].setVisibility(show?View.GONE:View.VISIBLE);
        rows[SELECT].setVisibility(show?View.GONE:View.VISIBLE);
        rows[DIAGNOSTICS].setVisibility(show?View.GONE:View.VISIBLE);
        rows[REASSIGN].setVisibility(show?View.GONE:View.VISIBLE);
        rows[STATES].setContentDescription(show?"保存并退出":LABEL[STATES]);
        rows[STATES].invalidate();
        rows[EXIT].setContentDescription(show?"直接退出":LABEL[EXIT]);
        rows[EXIT].invalidate();
        rows[RESUME].requestFocus();
        panel.requestLayout();
        panel.invalidate();
        panel.announceForAccessibility(show?"退出游戏？可保存到独立的退出存档。":"游戏菜单");
    }
    @Override public void onBackPressed(){
        if(confirm)confirmation(false);else dismiss();
    }
    private int index(){
        for(Row row:rows)if(row.isFocused())return row.index;
        return RESUME;
    }
    private void move(int step){
        int next=Math.max(RESUME,Math.min(EXIT,index()+step));
        if(confirm&&next>STATES&&next<EXIT)next=step<0?STATES:EXIT;
        rows[next].requestFocus();
    }
    @Override public boolean dispatchKeyEvent(KeyEvent e){
        int k=e.getKeyCode();
        boolean down=e.getAction()==KeyEvent.ACTION_DOWN;
        if(k>=KeyEvent.KEYCODE_DPAD_UP&&k<=KeyEvent.KEYCODE_DPAD_RIGHT){
            if(down&&(e.getRepeatCount()==0||e.getRepeatCount()%3==0))
                move(k==KeyEvent.KEYCODE_DPAD_UP||k==KeyEvent.KEYCODE_DPAD_LEFT?-1:1);
            return true;
        }
        if(k==KeyEvent.KEYCODE_BACK||k==KeyEvent.KEYCODE_BUTTON_B||k==KeyEvent.KEYCODE_ESCAPE){
            if(!down&&!e.isCanceled())onBackPressed();
            return true;
        }
        if(k==KeyEvent.KEYCODE_DPAD_CENTER||k==KeyEvent.KEYCODE_ENTER||
                k==KeyEvent.KEYCODE_NUMPAD_ENTER||k==KeyEvent.KEYCODE_BUTTON_A){
            if(down){
                if(e.getRepeatCount()==0)held=index();
            }else{
                int chosen=held; held=-1;
                if(!e.isCanceled()&&chosen==index())rows[chosen].performClick();
            }
            return true;
        }
        return super.dispatchKeyEvent(e);
    }
    @Override public boolean dispatchGenericMotionEvent(MotionEvent e){
        if(e.isFromSource(InputDevice.SOURCE_JOYSTICK)&&e.getAction()==MotionEvent.ACTION_MOVE){
            float v=e.getAxisValue(MotionEvent.AXIS_HAT_Y);
            if(v==0)v=e.getAxisValue(MotionEvent.AXIS_Y);
            if(Math.abs(v)<.32f)axis=0;
            else if(Math.abs(v)>.62f&&axis!=(v<0?-1:1)){axis=v<0?-1:1;move(axis);}
            return true;
        }
        return super.dispatchGenericMotionEvent(e);
    }

    private void fill(int color){
        pen.setStyle(Paint.Style.FILL);pen.setColor(color);
    }
    private void rect(Canvas c,float l,float t,float r,float b,float rad,int color){
        fill(color);c.drawRoundRect(l,t,r,b,rad,rad,pen);
    }
    private void outline(Canvas c,float l,float t,float r,float b,float rad,int color,float thick){
        fill(color);pen.setStyle(Paint.Style.STROKE);pen.setStrokeWidth(thick);
        c.drawRoundRect(l,t,r,b,rad,rad,pen);
    }
    private void txt(Canvas c,String text,float x,float y,float size,int color,boolean strong){
        fill(color);pen.setTypeface(strong?medium:regular);pen.setFakeBoldText(strong);
        pen.setTextSize(size);c.drawText(text,x,y,pen);pen.setFakeBoldText(false);
    }
    private void line(Canvas c,float x,float y,float x2,float y2,int color,float width){
        fill(color);pen.setStrokeWidth(width);pen.setStrokeCap(Paint.Cap.ROUND);
        c.drawLine(x,y,x2,y2,pen);
    }
    private void icon(Canvas c,int i,int color){
        if(i==RESUME){
            // Stepped play glyph, reminiscent of the small TV on the home screen.
            for(int a=0;a<9;a++){
                int w=5-Math.abs(a-4);
                rect(c,0,a*3,w*4.6f,a*3+3,0,color);
            }
        }else if(i==STATES){
            outline(c,0,1,24,26,3,color,2.5f);
            rect(c,6,1,18,10,1,color);outline(c,5,16,19,26,1,color,2.5f);
        }else if(i==START){
            rect(c,1,2,8,25,1.5f,color);rect(c,15,2,22,25,1.5f,color);
        }else if(i==SELECT){
            outline(c,-1,1,24,26,12.5f,color,2.5f);
            rect(c,9,7,14,20,1.2f,color);
        }else if(i==DIAGNOSTICS){
            line(c,-1,14,5,14,color,2.6f);line(c,5,14,10,3,color,2.6f);
            line(c,10,3,15,24,color,2.6f);line(c,15,24,20,14,color,2.6f);
            line(c,20,14,26,14,color,2.6f);
        }else if(i==REASSIGN){
            line(c,1,7,24,7,color,2.6f);line(c,18,1,24,7,color,2.6f);
            line(c,24,7,18,13,color,2.6f);
            line(c,24,20,1,20,color,2.6f);line(c,7,14,1,20,color,2.6f);
            line(c,1,20,7,26,color,2.6f);
        }else{
            line(c,11,2,0,2,color,2.6f);line(c,0,2,0,25,color,2.6f);
            line(c,0,25,11,25,color,2.6f);line(c,9,13.5f,26,13.5f,color,2.6f);
            line(c,19,6.5f,26,13.5f,color,2.6f);line(c,19,20.5f,26,13.5f,color,2.6f);
        }
    }
    private void heading(Canvas c){
        rect(c,31,32,59,52,4,MINT);
        rect(c,34,35,56,49,2,INK);
        rect(c,39,38,42,42,0,0xffffd271);rect(c,48,38,51,42,0,0xffffd271);
        rect(c,43,44,47,46,0,WHITE);rect(c,38,54,52,56.4f,1,MINT);
        txt(c,"游戏菜单",70,51,20,MINT,true);
        String name=confirm?"退出游戏？":title;
        pen.setTypeface(medium);pen.setFakeBoldText(true);pen.setTextSize(35);
        if(pen.measureText(name)<=294)txt(c,name,30,104,35,WHITE,true);
        else{
            pen.setTextSize(25);
            int end=pen.breakText(name,true,290,null);
            String rest=TextUtils.ellipsize(name.substring(end).trim(),pen,290,TextUtils.TruncateAt.END).toString();
            txt(c,name.substring(0,end),30,88,25,WHITE,true);
            if(!rest.isEmpty())txt(c,rest,30,119,25,WHITE,true);
        }
    }
    private final class Panel extends ViewGroup {
        private int left,top;
        Panel(){
            super(GameMenuDialog.this.getContext());
            setWillNotDraw(false);
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        }
        @Override protected void onMeasure(int w,int h){
            int ww=MeasureSpec.getSize(w),hh=MeasureSpec.getSize(h);
            scale=Math.min(ww/1280f,hh/720f);
            if(ww<hh)scale=Math.min(ww/560f,hh/(HEIGHT+48f));
            setMeasuredDimension(ww,hh);
            for(Row row:rows)row.measure(MeasureSpec.makeMeasureSpec(Math.round(464*scale),MeasureSpec.EXACTLY),
                    MeasureSpec.makeMeasureSpec(Math.round((confirm?67:58)*scale),MeasureSpec.EXACTLY));
        }
        private int height(){return confirm?447:HEIGHT;}
        @Override protected void onLayout(boolean changed,int l,int t,int r,int b){
            left=Math.round((getWidth()-WIDTH*scale)/2);top=Math.round((getHeight()-height()*scale)/2);
            int x=left+Math.round(24*scale);
            for(Row row:rows){
                int y=top+Math.round((confirm?(row.index==RESUME?196:row.index==STATES?273:350):ROW_TOP[row.index])*scale);
                row.layout(x,y,x+row.getMeasuredWidth(),y+row.getMeasuredHeight());
            }
        }
        @Override protected void onDraw(Canvas c){
            c.drawColor(0xad020b19);
            c.save();c.translate(left,top);c.scale(scale,scale);
            int h=height();
            for(int i=5;i>0;i--)rect(c,-i*3,5-i*2,WIDTH+i*3,h+8+i*3,26+i*3,0x10000611);
            clip.reset();clip.addRoundRect(0,0,WIDTH,h,26,26,Path.Direction.CW);c.clipPath(clip);
            c.drawColor(0xff0a1b2e);
            if(landscape!=null){fill(WHITE);pen.setFilterBitmap(false);c.drawBitmap(landscape,null,banner,pen);}
            heading(c);
            if(confirm){
                txt(c,"保存并退出只更新「退出存档」，保留手动档。",31,165,20,0xffd4e4ef,false);
            }else{
                line(c,35,516,477,516,0x343c7287,1.5f);
                boolean reassign=rows[REASSIGN].isFocused();
                int y=reassign?610:623;
                rect(c,32,y-11,40,y-3,4,MINT);
                txt(c,reassign?RESTART_HINT:rows[DIAGNOSTICS].isFocused()?TEST_HINT:controllers,52,y,19,SOFT,false);
                if(reassign)txt(c,PLAYER_HINT,52,636,19,MINT,false);
            }
            outline(c,1,1,WIDTH-1,h-1,25,0x506ea7bc,1.5f);
            c.restore();
        }
    }
    private final class Row extends View {
        final int index;
        Row(int i){
            super(GameMenuDialog.this.getContext());
            index=i;
            setFocusable(true);setFocusableInTouchMode(true);setClickable(true);
            if(android.os.Build.VERSION.SDK_INT>=26)setDefaultFocusHighlightEnabled(false);
            setContentDescription(LABEL[i]+(i==START?" START":i==SELECT?" SELECT":
                    i==REASSIGN?"。"+RESTART_HINT+PLAYER_HINT:i==DIAGNOSTICS?"。"+TEST_HINT:""));
            setOnClickListener(v->choose(index));
        }
        @Override public CharSequence getAccessibilityClassName(){return Button.class.getName();}
        @Override protected void drawableStateChanged(){
            super.drawableStateChanged();invalidate();
            if(index==REASSIGN||index==DIAGNOSTICS)panel.invalidate();
        }
        @Override protected void onDraw(Canvas c){
            c.save();c.scale(scale,scale);
            boolean focus=isFocused()||isPressed(),exit=index==EXIT;
            int ink=focus?(exit?0xff411923:INK):(exit?CORAL:WHITE);
            int height=confirm?67:58;
            if(focus){
                rect(c,0,0,464,height,15,exit?CORAL:MINT);
                outline(c,1,1,463,height-1,14,0x75ffffff,1.5f);
            }else if(!exit)rect(c,0,0,464,height,15,0xff132c42);
            c.translate(0,(height-67)/2f);
            c.save();c.translate(24,20);icon(c,index,focus||exit?ink:0xff94c7d9);c.restore();
            txt(c,confirm&&exit?"直接退出，不存档":confirm&&index==STATES?"保存并退出":LABEL[index],68,43,25,ink,focus);
            if(index==START||index==SELECT){
                String key=index==START?"START":"SELECT";
                int color=focus?INK:SOFT;
                outline(c,351,17,443,50,8,focus?0x66062a39:0x5578a7ba,1.5f);
                pen.setTypeface(medium);pen.setTextSize(16);pen.setFakeBoldText(true);
                txt(c,key,397-pen.measureText(key)/2,39.5f,16,color,true);
            }else if(focus){
                line(c,425,26,433,34,ink,3);line(c,433,34,425,42,ink,3);
            }
            c.restore();
        }
    }
}
