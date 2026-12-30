// SPDX-License-Identifier: GPL-3.0-or-later
package local.brick.player;

import android.content.Context;
import android.graphics.*;
import android.view.*;
import static local.brick.player.TVPanel.*;

/** Input preview. Values belong to one selected Android device only. */
final class PadMeter extends View {
    private final Paint pen=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float[] axes=new float[15];
    private final PadSettings draft;
    private float lt,rt,hx,hy;
    private boolean motion,leftTrigger,rightTrigger;
    private int key=-1;
    private boolean down;
    PadMeter(Context context,PadSettings draft){
        super(context);
        this.draft=draft;
    }
    void button(int code,boolean pressed){
        if(code==KeyEvent.KEYCODE_BUTTON_L2)leftTrigger=pressed;
        if(code==KeyEvent.KEYCODE_BUTTON_R2)rightTrigger=pressed;
        invalidate();
        if(pressed||code==key){key=code;down=pressed;}
    }
    void read(MotionEvent e){
        for(int a:PadPanel.AXES)axes[a]=e.getAxisValue(a);
        hx=e.getAxisValue(MotionEvent.AXIS_HAT_X);
        hy=e.getAxisValue(MotionEvent.AXIS_HAT_Y);
        lt=Math.max(e.getAxisValue(MotionEvent.AXIS_LTRIGGER),e.getAxisValue(MotionEvent.AXIS_BRAKE));
        rt=Math.max(e.getAxisValue(MotionEvent.AXIS_RTRIGGER),e.getAxisValue(MotionEvent.AXIS_GAS));
        if(resting()>.15f)motion=true;
        postInvalidateOnAnimation();
    }
    boolean hasMotion(){return motion;}
    void axesChanged(){motion=false;invalidate();}
    float resting(){
        return Math.max(Math.abs(axes[draft.axisX]),Math.abs(axes[draft.axisY]));
    }
    private void label(Canvas canvas,String value,float x,float y,float size,int color){
        pen.setStyle(Paint.Style.FILL);pen.setColor(color);pen.setTextSize(size);
        pen.setTextAlign(Paint.Align.CENTER);
        canvas.drawText(value,x,y,pen);
    }
    private void stick(Canvas target,float cx,String title,float x,float y,boolean left){
        label(target,title,cx,30,19,WHITE);
        pen.setStyle(Paint.Style.STROKE);pen.setStrokeWidth(2);pen.setColor(0xff356078);
        target.drawCircle(cx,95,50,pen);
        target.drawLine(cx-50,95,cx+50,95,pen);
        target.drawLine(cx,45,cx,145,pen);
        if(left&&draft.deadzone>0){
            pen.setColor(0x7056f4dc);target.drawCircle(cx,95,draft.deadzone*.5f,pen);
        }
        pen.setStyle(Paint.Style.FILL);pen.setColor(left?MINT:GOLD);
        float mag=Math.max(1f,(float)Math.hypot(x,y));
        target.drawCircle(cx+x*50/mag,95+y*50/mag,8,pen);
        label(target,"X "+Math.round(x*100)+"    Y "+Math.round(y*100),cx,177,18,SOFT);
    }
    private void trigger(Canvas target,float cy,String title,float amount){
        amount=Math.max(0,Math.min(1,amount));
        label(target,title,483,cy+7,20,WHITE);
        pen.setColor(0xff23445b);target.drawRoundRect(516,cy-6,681,cy+6,6,6,pen);
        pen.setColor(MINT);target.drawRoundRect(516,cy-6,516+amount*165,cy+6,6,6,pen);
        label(target,Math.round(100*amount)+"%",722,cy+7,18,SOFT);
    }
    @Override protected void onDraw(Canvas canvas){
        canvas.save();
        canvas.scale(getWidth()/1040f,getHeight()/196f);
        pen.setColor(DEEP);pen.setStyle(Paint.Style.FILL);
        canvas.drawRoundRect(0,0,1040,196,16,16,pen);
        pen.setColor(0xff274458);
        canvas.drawRect(431,23,433,173,pen);canvas.drawRect(767,23,769,173,pen);
        stick(canvas,112,"左摇杆",axes[draft.axisX]*(draft.invertX?-1:1),axes[draft.axisY]*(draft.invertY?-1:1),true);
        stick(canvas,320,"右摇杆 · Z / RZ",axes[MotionEvent.AXIS_Z],axes[MotionEvent.AXIS_RZ],false);
        trigger(canvas,49,"LT",leftTrigger&&lt==0?1:lt);trigger(canvas,96,"RT",rightTrigger&&rt==0?1:rt);
        String hat=(hx<-.5f?"左":hx>.5f?"右":"")+(hy<-.5f?"上":hy>.5f?"下":"");
        label(canvas,"十字轴    "+(hat.isEmpty()?"居中":hat),599,154,20,SOFT);
        label(canvas,key<0?"按键测试":down?"按下":"已松开",905,52,19,SOFT);
        label(canvas,key<0?"—":PadPanel.keyName(key),905,104,26,down?MINT:WHITE);
        label(canvas,key<0?"等待输入":"Android  "+key,905,149,19,SOFT);
        canvas.restore();
    }
}
