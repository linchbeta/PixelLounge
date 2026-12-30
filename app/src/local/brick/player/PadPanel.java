// SPDX-License-Identifier: GPL-3.0-or-later
package local.brick.player;

import android.app.Activity;
import android.hardware.input.InputManager;
import android.os.SystemClock;
import android.view.*;
import android.widget.*;
import java.util.Arrays;
import java.util.Locale;

/** Changes to a profile stay in memory until the user chooses Save. */
public final class PadPanel extends TVPanel implements InputManager.InputDeviceListener {
    static final int[] AXES={MotionEvent.AXIS_X,MotionEvent.AXIS_Y,MotionEvent.AXIS_Z,MotionEvent.AXIS_RZ};
    private static final String[] MODE={"智能","左杆转方向","原生摇杆"};
    private static final String[] KEYS={"B","Y","Select","Start","上","下","左","右","A","X","L","R","L2","R2","L3","R3"};
    // Only the two bundled Mi Box profiles have known Android defaults.
    // Leave HAT / trigger axes and core-dependent face buttons untouched.
    private static final int[] XBOX={96,99,109,108,-1,-1,-1,-1,97,100,102,103,-1,-1,106,107};
    private static final int HOME=0,TEST=1,CAL=2,MAP=3;
    private final InputManager manager;
    private int[] ids=new int[0];
    private int selected=-1,page,hat,capture=-1,heldCode=-1;
    private boolean xbox,variableLetters;
    private InputDevice device;
    private PadSettings draft;
    private PadMeter meter;
    private TextView hint,mode,zone,horizontal,vertical,flipX,flipY;
    private final TextView[] mappings=new TextView[16];
    private TVPanel confirm;
    private long until;
    private float peak;
    private final Runnable refresh=this::updateDevices;
    private final Runnable measure=this::sample;

    public PadPanel(Activity owner){
        super(owner,1112,"Controllers");
        manager=owner.getSystemService(InputManager.class);
    }
    @Override protected void onStart(){
        super.onStart();
        manager.registerInputDeviceListener(this,null);
        ids=PadSettings.order(owner);
        overview(null);
    }
    @Override protected void onStop(){
        manager.unregisterInputDeviceListener(this);
        body.removeCallbacks(refresh);
        stopSampling();
        if(confirm!=null)confirm.dismiss();
        super.onStop();
    }
    private void schedule(){body.removeCallbacks(refresh);body.postDelayed(refresh,120);}
    @Override public void onInputDeviceAdded(int id){schedule();}
    @Override public void onInputDeviceRemoved(int id){schedule();}
    @Override public void onInputDeviceChanged(int id){schedule();}
    private void updateDevices(){
        int[] next=PadSettings.order(owner);
        InputDevice now=InputDevice.getDevice(selected);
        boolean retained=now!=null&&device!=null&&index(next,selected)>=0
                &&now.getVendorId()==device.getVendorId()&&now.getProductId()==device.getProductId();
        if(Arrays.equals(ids,next)&&(retained||next.length==0))return;
        ids=next;
        if(retained&&page!=HOME)return;
        if(confirm!=null)confirm.dismiss();
        overview(!retained&&page!=HOME?"手柄已断开，未保存的更改已取消。":null);
    }
    private static int index(int[] devices,int id){
        for(int i=0;i<devices.length;i++)if(devices[i]==id)return i;
        return -1;
    }
    private boolean connected(){
        InputDevice d=InputDevice.getDevice(selected);
        boolean valid=d!=null&&device!=null&&d.getVendorId()==device.getVendorId()
                &&d.getProductId()==device.getProductId();
        if(!valid)schedule();
        return valid;
    }
    private void clear(int next){
        stopSampling();
        page=next;meter=null;hat=0;capture=heldCode=-1;
        body.removeAllViews();
    }
    private void focus(View v){initial=v;v.requestFocus();}
    private TextView row(LinearLayout group,String name,Runnable action,int width){
        return put(group,button(name,action),width,53,group.getChildCount()==0?0:14);
    }
    private LinearLayout line(int margin){return put(body,box(true),-1,55,margin);}
    private void message(String value){
        hint=put(body,text(value,19,SOFT,false),-1,35,11);
    }
    private static String model(InputDevice d){
        switch(d.getVendorId()){
            case 0x45e:return d.getProductId()==0xb13?"Xbox Series":d.getProductId()==0xb20?"Xbox One":"Microsoft";
            case 0x54c:return d.getProductId()==0xce6?"Sony DualSense":"Sony";
            case 0x2dc8:return "8BitDo";
            case 0x57e:return "Nintendo";
            case 0x46d:return "Logitech";
            default:return d.getName();
        }
    }
    private static String identity(InputDevice d){
        return String.format(Locale.ROOT,"VID %04X   PID %04X    ·    %s",d.getVendorId(),d.getProductId(),model(d));
    }
    private void overview(String info){
        clear(HOME);
        int slot=index(ids,selected);
        if(slot<0)slot=0;
        selected=ids.length==0?-1:ids[slot];
        device=selected<0?null:InputDevice.getDevice(selected);
        heading("手柄管理",ids.length==0?"等待连接":"已连接 "+ids.length+" 只    ·    按型号保存设置");
        LinearLayout players=line(16);
        TextView chosen=null;
        for(int i=0;i<2;i++){
            int id=i<ids.length?ids[i]:-1;
            InputDevice d=id<0?null:InputDevice.getDevice(id);
            String name=(i==0?"玩家一":"玩家二")+"    "+(d==null?"未连接":model(d)+"   #"+id);
            boolean active=id>=0&&selected==id;
            TextView card=row(players,(active?"●   ":"")+name,()->{selected=id;overview(null);},ids.length>2?398:512);
            if(d==null){card.setFocusable(false);card.setEnabled(false);card.setAlpha(.45f);}
            if(active)chosen=card;
        }
        if(ids.length>2){
            TextView extra=row(players,slot<2?"其他手柄":"●   手柄 "+(slot+1),()->{
                int at=index(ids,selected);
                selected=ids[at<2||at+1>=ids.length?2:at+1];
                overview(null);
            },214);
            if(slot>=2)chosen=extra;
        }
        if(device==null){
            draft=null;
            note("先在电视的「遥控器与配件」中连接蓝牙手柄，或插入 USB 手柄。连接成功后会自动显示。",30);
            focus(put(body,button("返回设置",this::dismiss),-1,53,28));
            if(ids.length>0)schedule();
            return;
        }
        draft=new PadSettings(owner,device);
        xbox=PadLayout.isXbox(device.getVendorId(),device.getProductId());
        variableLetters=xbox&&owner.getSharedPreferences("shelf",Activity.MODE_PRIVATE)
                .getBoolean(PadLayout.PREFERENCE,false);
        put(body,text(identity(device)+"    ·    "+device.getName(),20,MINT,false),-1,35,11);
        meter=put(body,new PadMeter(owner,draft),-1,196,8);
        put(body,text("左摇杆    "+MODE[draft.mode]+"       /       死区    "+zoneText()+"       /       按键    "+
                mappingCount()+" 项自定义",20,SOFT,false),-1,33,9);
        LinearLayout actions=line(13);
        TextView test=row(actions,"测试输入",this::test,337);
        row(actions,"校准左摇杆",this::calibrate,337);
        row(actions,"按键映射",this::map,337);
        LinearLayout other=line(11);
        row(other,draft.preferred()?"取消优先玩家一":"设为优先玩家一",()->{
            if(!connected())return;
            draft.prefer(!draft.preferred());
            ids=PadSettings.order(owner);
            overview("已更新优先顺序。同型号手柄间按连接顺序分配。");
        },337);
        row(other,"恢复本型号默认",this::reset,337);
        row(other,"返回设置",this::dismiss,337);
        message(info!=null?info:"选中上方手柄后可测试或调整。同型号共用设置，重新进入游戏后生效。");
        focus(chosen==null?test:chosen);
    }
    private void reset(){
        confirm=TVPanel.question(owner,"恢复默认设置？",model(device),
            "将重置此型号的摇杆设置和按键映射。游戏存档和各游戏的独立按键不变。",
            "取消","恢复默认",true,()->{
                if(connected()){draft.reset();overview("本型号已恢复默认。重新进入游戏后生效。");}
            });
        confirm.setOnDismissListener(d->confirm=null);
        confirm.show();
    }
    private void test(){
        clear(TEST);
        heading("输入测试",identity(device));
        meter=put(body,new PadMeter(owner,draft),-1,196,24);
        note("拨动两根摇杆、按下十字键和扳机，再逐个按键。这里显示所选手柄的输入，左摇杆按当前轴向预览。",17);
        message("短按 B 可测试，长按 B 一秒后松开可结束测试。遥控器按返回或 OK 也可结束。");
        focus(put(body,button("长按 B 结束测试",()->overview(null)),-1,53,16));
    }
    private void save(){
        if(!connected())return;
        draft.save();overview("已保存本型号的设置。重新进入游戏后生效。");
    }
    private void footer(){
        LinearLayout bar=line(13);
        row(bar,"取消",()->overview(null),512);
        row(bar,"保存设置",this::save,512);
    }
    private void calibrate(){
        clear(CAL);
        heading("校准左摇杆",identity(device));
        meter=put(body,new PadMeter(owner,draft),-1,196,12);
        LinearLayout first=line(15);
        mode=row(first,"",()->{draft.mode=(draft.mode+1)%3;labels();},337);
        zone=row(first,"",()->{draft.deadzone=draft.deadzone>=45?0:(draft.deadzone/5+1)*5;labels();},337);
        row(first,"测量静止死区",this::startSampling,337);
        LinearLayout second=line(11);
        horizontal=row(second,"",()->cycleAxis(true),249);
        flipX=row(second,"",()->{draft.invertX=!draft.invertX;labels();},249);
        vertical=row(second,"",()->cycleAxis(false),249);
        flipY=row(second,"",()->{draft.invertY=!draft.invertY;labels();},249);
        labels();
        message("拨动左摇杆检查方向。测量前先松手，让摇杆保持居中。用十字键或遥控器操作。");
        note("按 OK 或 A 轮换选项。只有选择「保存设置」才会更改本型号的配置。",2);
        footer();focus(mode);
    }
    private String zoneText(){return draft.deadzone==0?"自动":draft.deadzone+"%";}
    private String axisName(int axis){return MotionEvent.axisToString(axis).replace("AXIS_","");}
    private void labels(){
        mode.setText("模式    "+MODE[draft.mode]);
        zone.setText("死区    "+zoneText());
        horizontal.setText("水平轴    "+axisName(draft.axisX));
        vertical.setText("垂直轴    "+axisName(draft.axisY));
        flipX.setText(draft.invertX?"左右    反向":"左右    正常");
        flipY.setText(draft.invertY?"上下    反向":"上下    正常");
        meter.invalidate();
    }
    private void cycleAxis(boolean x){
        int current=x?draft.axisX:draft.axisY,other=x?draft.axisY:draft.axisX;
        int next=index(AXES,current);
        do{next=(next+1)%AXES.length;}while(AXES[next]==other);
        if(x)draft.axisX=AXES[next];else draft.axisY=AXES[next];
        meter.axesChanged();
        labels();
    }
    private void startSampling(){
        if(!meter.hasMotion()){hint.setText("请先拨动左摇杆并松手，然后再测量。");return;}
        peak=0;until=SystemClock.uptimeMillis()+2000;sample();
    }
    private void stopSampling(){body.removeCallbacks(measure);until=0;}
    private void sample(){
        long remaining=until-SystemClock.uptimeMillis();
        if(remaining<1600)peak=Math.max(peak,meter.resting());
        if(remaining>0){
            hint.setText("请勿触碰摇杆    ·    正在测量 "+((remaining+99)/100)/10f+" 秒    ·    返回可取消");
            body.postDelayed(measure,50);
        }else{
            until=0;
            if(peak>.42f){hint.setText("静止偏移过大，原设置已保留。请检查轴向并松手后重试。");return;}
            draft.deadzone=Math.min(45,Math.max(5,(int)Math.ceil(peak*100)+3));labels();
            hint.setText("测得最大偏移 "+Math.round(peak*100)+"%，建议死区 "+zoneText()+"。选择保存后生效。");
        }
    }
    private int mappingCount(){int count=0;for(int k:draft.keys)if(k>0)count++;return count;}
    static String keyName(int key){
        if(key<1)return "自动";
        String value=KeyEvent.keyCodeToString(key).replace("KEYCODE_","").replace("BUTTON_","");
        return value.length()>13?"按键 "+key:value;
    }
    private void map(){
        clear(MAP);heading("按键映射",identity(device));
        put(body,text("选择 RetroPad 目标，再按所选手柄的实体键。按遥控器返回可取消录入。",20,SOFT,false),-1,35,13);
        for(int j=0;j<4;j++){
            LinearLayout group=line(10);
            for(int i=0;i<4;i++){
                int slot=j*4+i;
                mappings[slot]=row(group,"",()->begin(slot),249);
            }
        }
        updateMap();
        message(variableLetters?"已开启 Xbox 字母模式，面键随游戏变化。面键只有在手动指定后才参与交换。":
                "自动沿用手柄配置。摇杆、十字轴和模拟扳机产生的轴信号不作为实体按键录入。");
        LinearLayout bar=line(12);
        row(bar,"全部设为自动",()->{Arrays.fill(draft.keys,-1);updateMap();hint.setText("已清除自定义按键，保存后生效。");},337);
        row(bar,"取消",()->overview(null),337);
        row(bar,"保存设置",this::save,337);
        note("录入时长按 B 可取消，遥控器 OK 恢复该项自动。冲突的自动按键可能被替换。",13);
        focus(mappings[0]);
    }
    private void updateMap(){
        for(int i=0;i<16;i++)mappings[i].setText(KEYS[i]+"    ←    "+(capture==i?"请按键":keyName(draft.keys[i])));
    }
    private void begin(int slot){
        capture=slot;heldCode=-1;updateMap();
        hint.setText("正在设置 "+KEYS[slot]+"。请按所选手柄的一个按键，遥控器 OK 恢复自动，返回取消。");
    }
    private void cancelCapture(){
        capture=heldCode=-1;updateMap();hint.setText("已取消本次录入。");
    }
    private int effectiveKey(int slot){
        int code=draft.keys[slot];
        if(code>0||!xbox)return code;
        if(variableLetters&&(slot==0||slot==1||slot==8||slot==9))return -1;
        // A manual assignment takes priority over the matching default.
        return index(draft.keys,XBOX[slot])<0?XBOX[slot]:-1;
    }
    private void bind(int key){
        int slot=capture;
        capture=heldCode=-1;
        int duplicate=-1,old=effectiveKey(slot);
        for(int i=0;i<16;i++)if(i!=slot&&key>0&&effectiveKey(i)==key)duplicate=i;
        if(duplicate>=0&&old>0){
            draft.keys[duplicate]=old;
            hint.setText("已交换 "+KEYS[slot]+" 和 "+KEYS[duplicate]+" 的实体按键。保存后生效。");
        }else if(duplicate>=0){
            draft.keys[duplicate]=-1;
            hint.setText("实体键已转给 "+KEYS[slot]+"，请检查 "+KEYS[duplicate]+" 是否需要重新指定按键。");
        }else hint.setText("已设置 "+KEYS[slot]+" ← "+keyName(key)+"，保存后生效。");
        draft.keys[slot]=key;updateMap();
    }
    @Override public void onBackPressed(){
        if(until!=0){stopSampling();hint.setText("测量已取消。");}
        else if(capture>=0)cancelCapture();
        else if(page!=HOME)overview(null);
        else dismiss();
    }
    @Override public boolean dispatchKeyEvent(KeyEvent e){
        int key=e.getKeyCode();
        boolean own=selected>=0&&e.getDeviceId()==selected;
        boolean back=key==KeyEvent.KEYCODE_BACK||key==KeyEvent.KEYCODE_ESCAPE;
        boolean up=e.getAction()==KeyEvent.ACTION_UP&&!e.isCanceled();
        if(own&&meter!=null)meter.button(key,e.getAction()==KeyEvent.ACTION_DOWN);
        if(until!=0||capture>=0||page==TEST){
            if(back||(!own&&key==KeyEvent.KEYCODE_BUTTON_B)){
                if(up)onBackPressed();
                return true;
            }
            if(until!=0){if(up&&key==KeyEvent.KEYCODE_BUTTON_B)onBackPressed();return true;}
            if(!own){
                if(up&&(key==KeyEvent.KEYCODE_DPAD_CENTER||key==KeyEvent.KEYCODE_ENTER)){
                    if(capture>=0)bind(-1);else onBackPressed();
                }
                return true;
            }
            if(key==KeyEvent.KEYCODE_BUTTON_B&&up&&e.getEventTime()-e.getDownTime()>=900){
                onBackPressed();return true;
            }
            if(capture>=0){
                if((KeyEvent.isGamepadButton(key)&&key!=KeyEvent.KEYCODE_BUTTON_MODE)
                        ||(key>=KeyEvent.KEYCODE_DPAD_UP&&key<=KeyEvent.KEYCODE_DPAD_RIGHT)){
                    if(e.getAction()==KeyEvent.ACTION_DOWN&&e.getRepeatCount()==0)heldCode=key;
                    if(up&&key==heldCode)bind(key);
                }else if(up)hint.setText("不支持这个系统按键。请换一个实体键，或按返回取消。");
            }
            return true;
        }
        return super.dispatchKeyEvent(e);
    }
    @Override public boolean dispatchGenericMotionEvent(MotionEvent e){
        if(e.isFromSource(InputDevice.SOURCE_JOYSTICK)){
            boolean own=selected>=0&&e.getDeviceId()==selected;
            if(own&&meter!=null){
                meter.read(e);
                if(until!=0&&until-SystemClock.uptimeMillis()<1600)peak=Math.max(peak,meter.resting());
            }
            if(until!=0||capture>=0||page==TEST)return true;
            if(own&&page==CAL){
                float x=e.getAxisValue(MotionEvent.AXIS_HAT_X),y=e.getAxisValue(MotionEvent.AXIS_HAT_Y);
                int next=x<-.5f?View.FOCUS_LEFT:x>.5f?View.FOCUS_RIGHT:y<-.5f?View.FOCUS_UP:y>.5f?View.FOCUS_DOWN:0;
                if(next!=0&&next!=hat)move(next);
                hat=next;return true;
            }
        }
        return super.dispatchGenericMotionEvent(e);
    }
}
