// SPDX-License-Identifier: GPL-3.0-or-later
package local.brick.player;

import android.app.Activity;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.hardware.input.InputManager;
import android.view.*;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.util.Locale;

/** A frozen per-port sample from the game, plus a live Android-only pad test. */
public final class PadDiagnostics extends TVPanel implements InputManager.InputDeviceListener {
    private static final int STRIDE=10,CARD=534;
    private static final String[] BUTTONS={
        "B","Y","选择","开始","上","下","左","右","A","X","L","R","L2","R2","L3","R3"
    };
    private final LivePad[] live=new LivePad[2];
    private final TextView[] status=new TextView[2];
    private final InputManager manager;

    public PadDiagnostics(Activity owner,int[] snapshot){
        super(owner,1160,"PadDiagnostics");
        manager=(InputManager)owner.getSystemService(Context.INPUT_SERVICE);
        heading("输入诊断","游戏已暂停    ·    下方测试只读取 Android 输入");
        put(body,text("游戏记录保留各项最后一次非零输入，可能来自不同时间。返回游戏后再操作即可更新。",20,SOFT,false),-1,32,5);
        LinearLayout cards=put(body,box(true),-1,456,14);
        for(int p=0;p<2;p++){
            int[] data=new int[STRIDE];
            if(snapshot!=null&&snapshot.length>=(p+1)*STRIDE)
                System.arraycopy(snapshot,p*STRIDE,data,0,STRIDE);
            else data[0]=-1;
            card(cards,p,data,p==0?MINT:GOLD);
        }
        LinearLayout footer=put(body,box(true),-1,48,14);
        put(footer,text("拨动左摇杆、十字键或按键试试。遥控器返回键或手柄 B 键可关闭。",20,SOFT,false),inner-203,44,0);
        initial=put(footer,button("返回游戏菜单",this::dismiss),193,48,10);
    }

    private static String device(int id,int vid,int pid){
        if(id<0)return "未连接手柄";
        if(vid==0x045e&&pid==0x0b20)return "Xbox One";
        if(vid==0x045e&&pid==0x0b13)return "Xbox Series";
        InputDevice d=InputDevice.getDevice(id);
        return d==null?"手柄":d.getName();
    }

    private static String key(int code){
        if(code<=0)return "—";
        String name=KeyEvent.keyCodeToString(code).replace("KEYCODE_","").replace("BUTTON_","");
        return name+"  ("+code+")";
    }

    private static String buttons(int mask){
        StringBuilder result=new StringBuilder();
        for(int i=0;i<BUTTONS.length;i++)if((mask&(1<<i))!=0){
            if(result.length()>0)result.append(" + ");
            result.append(BUTTONS[i]);
        }
        return result.length()==0?"暂无输入":result.toString();
    }

    private void maskRow(LinearLayout card,String label,int mask,int color){
        LinearLayout row=put(card,box(true),-1,50,6);
        row.setBackground(pill(DEEP,10));
        put(row,text(label,18,SOFT,false),137,44,13);
        TextView value=put(row,text(buttons(mask),20,(mask&0xffff)==0?SOFT:WHITE,true),238,44,0);
        if(android.os.Build.VERSION.SDK_INT>=26)
            value.setAutoSizeTextTypeUniformWithConfiguration(px(15),px(20),1,android.util.TypedValue.COMPLEX_UNIT_PX);
        TextView raw=put(row,text(String.format(Locale.ROOT,"0x%04X",mask&0xffff),18,color,false),90,44,0);
        raw.setGravity(Gravity.END|Gravity.CENTER_VERTICAL);
    }

    private void card(LinearLayout cards,int p,int[] data,int color){
        LinearLayout card=put(cards,box(false),CARD,-1,p==0?0:20);
        card.setBackground(pill(0xff143247,18));
        card.setPadding(px(20),px(16),px(20),px(16));
        LinearLayout header=put(card,box(true),-1,42,0);
        TextView badge=put(header,center("P"+(p+1),21,INK),56,35,0);
        badge.setBackground(pill(color,9));
        put(header,text(device(data[0],data[1],data[2]),23,WHITE,true),240,40,13);
        String id=data[0]<0?"":String.format(Locale.ROOT,"#%d   %04X:%04X",data[0],data[1]&65535,data[2]&65535);
        TextView ident=put(header,text(id,18,SOFT,false),183,40,0);
        ident.setGravity(Gravity.END|Gravity.CENTER_VERTICAL);
        put(card,new View(owner),-1,1,12).setBackgroundColor(0xff34586a);
        LinearLayout android=put(card,box(true),-1,32,10);
        put(android,text("01   Android",18,SOFT,false),137,30,13);
        put(android,text("按键   "+key(data[7]),19,WHITE,false),338,30,0);
        String xy=data[3]==0&&data[4]==0?"—":data[3]+" / "+data[4];
        String hat=data[5]==0&&data[6]==0?"—":data[5]+" / "+data[6];
        LinearLayout axes=put(card,box(true),-1,32,0);
        put(axes,text("左摇杆   "+xy,18,SOFT,false),286,30,13);
        put(axes,text("十字键   "+hat,18,SOFT,false),190,30,0);
        maskRow(card,"02   RetroPad",data[8],color);
        maskRow(card,"03   游戏收到",data[9],color);
        put(card,new View(owner),-1,1,14).setBackgroundColor(0xff34586a);
        LinearLayout now=put(card,box(true),-1,34,9);
        put(now,text("实时测试",19,color,true),105,32,13);
        status[p]=put(now,text("",18,SOFT,false),362,32,0);
        status[p].setGravity(Gravity.CENTER_VERTICAL|Gravity.END);
        live[p]=put(card,new LivePad(color),-1,118,5);
    }

    /** Use the same routing as the game, even if a pad reconnects with a new id. */
    private void refresh(){
        int[] ids=PadSettings.order(owner);
        int[] plan={ids.length>0?ids[0]:-1,ids.length>1?ids[1]:-1};
        for(int p=0;p<2;p++){
            InputDevice d=plan[p]<0?null:InputDevice.getDevice(plan[p]);
            live[p].assign(d==null?-1:plan[p]);
            status[p].setText(d==null?"等待连接":"#"+plan[p]+"   "+device(plan[p],d.getVendorId(),d.getProductId()));
        }
    }

    @Override protected void onStart(){
        super.onStart();
        if(manager!=null)manager.registerInputDeviceListener(this,null);
        refresh();
    }
    @Override protected void onStop(){
        if(manager!=null)manager.unregisterInputDeviceListener(this);
        super.onStop();
    }
    @Override public void onInputDeviceAdded(int id){refresh();}
    @Override public void onInputDeviceRemoved(int id){refresh();}
    @Override public void onInputDeviceChanged(int id){refresh();}

    @Override public boolean dispatchKeyEvent(KeyEvent e){
        int k=e.getKeyCode();
        if(k==KeyEvent.KEYCODE_BACK||k==KeyEvent.KEYCODE_BUTTON_B||k==KeyEvent.KEYCODE_ESCAPE){
            if(e.getAction()==KeyEvent.ACTION_UP&&!e.isCanceled())dismiss();
            return true;
        }
        if(e.getDeviceId()>=0)for(LivePad pad:live)if(pad.id==e.getDeviceId()){
            if(k==KeyEvent.KEYCODE_VOLUME_UP||k==KeyEvent.KEYCODE_VOLUME_DOWN||
                    k==KeyEvent.KEYCODE_VOLUME_MUTE)return super.dispatchKeyEvent(e);
            pad.press(e);
            return true;
        }
        return super.dispatchKeyEvent(e);
    }
    @Override public boolean dispatchGenericMotionEvent(MotionEvent e){
        if(e.isFromSource(InputDevice.SOURCE_JOYSTICK)){
            if(e.getDeviceId()>=0)for(LivePad pad:live)if(pad.id==e.getDeviceId())pad.motion(e);
            return true;
        }
        return super.dispatchGenericMotionEvent(e);
    }

    private final class LivePad extends View {
        final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
        final int color;
        int id=-1,last;
        boolean pressed;
        int x,y,hx,hy;
        String label="—";
        LivePad(int color){
            super(owner);
            this.color=color;
            setBackground(pill(DEEP,12));
        }
        void assign(int next){
            if(id==next)return;
            id=next;
            x=y=hx=hy=last=0;pressed=false;label="—";
            invalidate();
        }
        void press(KeyEvent e){
            if(e.getAction()==KeyEvent.ACTION_DOWN){
                last=e.getKeyCode();label=key(last);pressed=true;
            }else if(last==e.getKeyCode())pressed=false;
            invalidate();
        }
        void motion(MotionEvent e){
            x=Math.round(e.getAxisValue(MotionEvent.AXIS_X)*100);
            y=Math.round(e.getAxisValue(MotionEvent.AXIS_Y)*100);
            hx=Math.round(e.getAxisValue(MotionEvent.AXIS_HAT_X));
            hy=Math.round(e.getAxisValue(MotionEvent.AXIS_HAT_Y));
            invalidate();
        }
        @Override protected void onDraw(Canvas c){
            c.save();c.scale(scale,scale);
            paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(2);paint.setColor(0xff3e647b);
            c.drawCircle(57,59,37,paint);
            c.drawLine(20,59,94,59,paint);c.drawLine(57,22,57,96,paint);
            paint.setStyle(Paint.Style.FILL);paint.setColor(x==0&&y==0?MUTED:color);
            c.drawCircle(57+x*.30f,59+y*.30f,8,paint);
            for(int i=-1;i<=1;i++)for(int j=-1;j<=1;j++){
                if(i!=0&&j!=0)continue;
                paint.setColor(i*hx+j*hy>0?color:0xff284d65);
                int l=143+i*24,t=48+j*24;
                c.drawRoundRect(l,t,l+22,t+22,4,4,paint);
            }
            paint.setTextSize(18);paint.setColor(id<0?SOFT:WHITE);
            c.drawText("摇杆    X "+x+"%     Y "+y+"%",211,34,paint);
            c.drawText("十字    X "+hx+"          Y "+hy,211,65,paint);
            paint.setColor(pressed?color:SOFT);
            String line="按键    "+label;
            c.drawText(line,0,paint.breakText(line,true,272,null),211,96,paint);
            c.restore();
        }
    }
}
