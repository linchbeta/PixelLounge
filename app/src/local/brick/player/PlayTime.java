// SPDX-License-Identifier: GPL-3.0-or-later
package local.brick.player;

import java.io.*;
import java.util.Locale;
import android.os.*;
import android.util.AtomicFile;
import android.util.Log;

/** Only the foreground native window accrues time. The game process is the sole writer. */
public final class PlayTime {
    private final Handler ui=new Handler(Looper.getMainLooper());
    private final File dir;
    private final String id;
    private long since=-1,total;
    public PlayTime(File files,String game){
        dir=new File(files,"playtime");id=game;total=read(files,id);
    }
    public static long read(File files,String id){
        File f=new File(new File(files,"playtime"),id);
        try(DataInputStream in=new DataInputStream(new AtomicFile(f).openRead())){return Math.max(0,in.readLong());}
        catch(IOException ignored){return 0;}
    }
    public static String format(long ms){
        long s=ms/1000;
        if(s<60)return s+" 秒";
        if(s<3600)return (s/60)+" 分 "+(s%60)+" 秒";
        return String.format(Locale.ROOT,"%d 小时 %02d 分",s/3600,s/60%60);
    }
    private final Runnable tick=()->checkpoint(true);
    private void checkpoint(boolean more){
        if(since<0)return;
        long now=SystemClock.uptimeMillis();
        total+=Math.max(0,now-since);since=more?now:-1;
        ui.removeCallbacks(tick);
        if(more)ui.postDelayed(tick,30000);
        AtomicFile a=new AtomicFile(new File(dir,id));
        FileOutputStream stream=null;
        try{
            stream=a.startWrite();new DataOutputStream(stream).writeLong(total);a.finishWrite(stream);
        }catch(IOException fail){a.failWrite(stream);Log.w("PixelLounge","Time not written",fail);}
    }
    public void focus(boolean active){
        if(!active)checkpoint(false);
        else if(since<0){since=SystemClock.uptimeMillis();ui.postDelayed(tick,30000);}
    }
}
