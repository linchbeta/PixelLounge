// SPDX-License-Identifier: GPL-3.0-or-later
package local.brick.player;

import android.content.Context;
import android.content.SharedPreferences;
import android.view.InputDevice;
import android.view.MotionEvent;
import android.view.KeyEvent;
import java.util.Arrays;

/** Per-model local settings. The library process writes; each new game reads.
 * No persistent Android device IDs, Bluetooth addresses or device descriptors. */
public final class PadSettings {
    public int mode,deadzone,axisX=0,axisY=1;
    public boolean invertX,invertY;
    public final int[] keys=new int[16];
    private final String model;
    private final SharedPreferences store;
    private static final int[] STANDARD={96,99,109,108,19,20,21,22,97,100,102,103,104,105,106,107};
    static final int STRIDE=26;
    private static final int LSTICK=1,HAT=2,TRIGGERS=4,PEDALS=8,BACK=16,MANUAL=32,RSTICK=64;
    private static SharedPreferences prefs(Context c){
        return c.getSharedPreferences("controllers-v1",Context.MODE_PRIVATE);
    }
    private static String model(InputDevice d){
        int v=d.getVendorId(),p=d.getProductId();
        String m=v+"-"+p;
        if(v==0||p==0)m+="-"+Integer.toHexString(d.getName().hashCode());
        return m;
    }
    private static int slot(int axis){
        return axis==0?0:axis==1?1:axis==11?2:axis==14?3:-1;
    }
    public PadSettings(Context context,InputDevice device){
        store=prefs(context);model=model(device);
        Arrays.fill(keys,-1);
        String[] a=store.getString("pad."+model,"").split(",");
        if(a.length!=21)return;
        try{
            int[] v=new int[a.length];
            for(int i=0;i<a.length;i++)v[i]=Integer.parseInt(a[i]);
            if(v[0]<0||v[0]>2||v[1]<0||v[1]>45||slot(v[2])<0||slot(v[3])<0||v[2]==v[3])return;
            mode=v[0];deadzone=v[1];axisX=v[2];axisY=v[3];
            invertX=(v[4]&1)!=0;invertY=(v[4]&2)!=0;
            for(int i=0;i<keys.length;i++)if(v[i+5]>0&&v[i+5]<256)keys[i]=v[i+5];
        }catch(NumberFormatException ignored){}
    }
    public boolean preferred(){return model.equals(store.getString("first",""));}
    public void prefer(boolean on){
        if(on)store.edit().putString("first",model).commit();
        else if(preferred())store.edit().remove("first").commit();
    }
    public void save(){
        StringBuilder value=new StringBuilder();
        value.append(mode).append(',').append(deadzone).append(',').append(axisX)
            .append(',').append(axisY).append(',').append((invertX?1:0)|(invertY?2:0));
        for(int k:keys)value.append(',').append(k);
        store.edit().putString("pad."+model,value.toString()).commit();
    }
    public void reset(){
        mode=deadzone=axisX=0;axisY=1;invertX=invertY=false;
        Arrays.fill(keys,-1);
        store.edit().remove("pad."+model).commit();
    }
    public static int[] order(Context context){
        int[] ids=Engine.padIds();
        if(ids.length<2)return ids;
        int n=ids.length;
        String priority=prefs(context).getString("first","");
        int[] v=new int[n],p=new int[n];int first=-1;
        for(int i=0;i<n;i++){
            InputDevice d=InputDevice.getDevice(ids[i]);
            if(d==null)continue;
            v[i]=d.getVendorId();p[i]=d.getProductId();
            if(first<0&&priority.equals(model(d)))first=ids[i];
        }
        int[] def=PadPlan.route(ids,v,p,false,false);
        int[] result=new int[n];
        result[0]=first<0?def[0]:first;
        result[1]=result[0]==def[0]?def[1]:def[0];
        int pos=2;
        for(int id:ids)if(id!=result[0]&&id!=result[1])result[pos++]=id;
        return result;
    }
    private static boolean has(InputDevice d,int a){
        return d.getMotionRange(a,InputDevice.SOURCE_JOYSTICK)!=null;
    }
    private static final java.util.Set<String> DIGITAL=new java.util.HashSet<>(Arrays.asList(
        "fceumm","gambatte","mgba","snes9x","genesis_plus_gx","geargrafx"));
    private void write(int[] result,int i,InputDevice d,String core){
        boolean left=has(d,axisX)&&has(d,axisY);
        boolean manual=axisX!=0||axisY!=1||invertX||invertY;
        int flags=(left?LSTICK:0)|(has(d,15)&&has(d,16)?HAT:0)
            |(has(d,17)&&has(d,18)?TRIGGERS:0)|(has(d,23)&&has(d,22)?PEDALS:0)
            |(d.hasKeys(KeyEvent.KEYCODE_BACK)[0]?BACK:0)|(manual&&left?MANUAL:0)
            |(has(d,11)&&has(d,14)?RSTICK:0);
        // Digital cores must not depend on the order the core polls analog
        // inputs. Arcade and unknown cores keep native analog by default.
        result[i]=mode!=0?mode:DIGITAL.contains(core)&&left?1:2;
        result[i+1]=deadzone;
        if(left&&deadzone==0){
            float flat=Math.max(d.getMotionRange(axisX,InputDevice.SOURCE_JOYSTICK).getFlat(),
                                d.getMotionRange(axisY,InputDevice.SOURCE_JOYSTICK).getFlat());
            result[i+1]=Math.min(30,Math.max(0,Math.round(100*flat)));
        }
        result[i+2]=left?slot(axisX):0;result[i+3]=left?slot(axisY):1;
        result[i+4]=left?((invertX?1:0)|(invertY?2:0)):0;
        result[i+5]=flags;
        System.arraycopy(keys,0,result,i+6,16);
        boolean[] supported=d.hasKeys(STANDARD);
        for(int k=0;k<16;k++)if(supported[k])result[i+22]|=1<<k;
        result[i+23]=d.getVendorId();result[i+24]=d.getProductId();
        result[i+25]=d.getSources();
    }
    public static int[] snapshot(Context context,int[] ids,boolean shared,boolean shortcuts,String core){
        int[] data=new int[3+2*STRIDE];data[0]=data[1]=-1;
        for(int i=0;i<Math.min(ids.length,2);i++){
            InputDevice d=InputDevice.getDevice(ids[i]);if(d==null)continue;
            data[i]=ids[i];new PadSettings(context,d).write(data,3+i*STRIDE,d,core);
        }
        if(shared&&data[0]>=0)data[2]=(data[1]>=0?1:0)|(shortcuts?2:0);
        return data;
    }
}
