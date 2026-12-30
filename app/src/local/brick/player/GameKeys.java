// SPDX-License-Identifier: GPL-3.0-or-later
package local.brick.player;

import android.app.Activity;
import android.content.SharedPreferences;
import android.widget.*;
import java.io.*;
import java.util.*;

final class GameKeys extends TVPanel {
    static final String BASE="ABXYLRst";
    static final String[] NAMES={"A","B","X","Y","L","R","SELECT","START"};
    static final int[] IDS={8,0,9,1,10,11,2,3};
    static final String[] CORES={"FCEUmm","Gambatte","mGBA","Snes9x","Genesis Plus GX","Geargrafx","FinalBurn Neo"};
    private final TextView[] rows=new TextView[8];
    private final TextView player;
    private int port,selected=-1;
    private final String[] layout;
    private final TextView info;
    // 0 = independent, 1 = share Start/Select, 2 = also send L/R as P1 B/A.
    private static final String SHARED_MENU="sharedMenu.";
    static int sharing(SharedPreferences prefs,String id){
        return prefs.getInt(SHARED_MENU+id,0);
    }
    static int nextSharing(SharedPreferences prefs,String id){
        int next=(sharing(prefs,id)+1)%3;
        prefs.edit().putInt(SHARED_MENU+id,next).apply();
        return next;
    }
    static String[] read(SharedPreferences prefs,String id){
        String[] result={BASE,BASE};
        for(int p=0;p<2;p++){
            String s=prefs.getString("buttons."+id+"."+p,BASE);
            if(s.length()!=8)continue;
            boolean valid=true;
            for(char c:BASE.toCharArray())if(s.indexOf(c)<0)valid=false;
            if(valid)result[p]=s;
        }
        return result;
    }
    static boolean custom(String[] layout){return !BASE.equals(layout[0])||!BASE.equals(layout[1]);}
    static void apply(File files,Map<String,String> cfg,String id,String[] layout)throws IOException{
        if(!custom(layout))return;
        StringBuilder b=new StringBuilder();
        for(int p=0;p<2;p++)for(int k=0;k<8;k++){
            int dest=BASE.indexOf(layout[p].charAt(k));
            if(dest!=k)b.append("input_player").append(p+1).append("_btn_")
                .append(NAMES[k].toLowerCase(Locale.ROOT)).append(" = \"").append(IDS[dest]).append("\"\n");
        }
        // Separate from user-created .rmp files. Use the same bindings for any supported core name.
        File root=Engine.mkdir(new File(files,"game-bindings/"+id));
        for(String name:CORES){
            File map=new File(Engine.mkdir(new File(root,name)),name+".rmp");
            java.nio.file.Files.write(map.toPath(),b.toString().getBytes("UTF-8"));
        }
        cfg.put("input_remapping_directory",root.getAbsolutePath());
    }
    GameKeys(Activity a,Main.Game game,SharedPreferences prefs,Runnable done){
        super(a,880,"Mapping");heading("独立按键",game.title);
        layout=read(prefs,game.id);
        LinearLayout top=put(body,box(true),-1,51,18);
        player=put(top,button("",()->{port^=1;selected=-1;update();}),211,50,0);
        put(top,text("输入位置  →  游戏按键    ·    RetroPad",20,SOFT,false),566,50,28);
        for(int i=0;i<4;i++){
            LinearLayout r=put(body,box(true),-1,54,10);
            for(int j=0;j<2;j++){
                final int k=i*2+j;
                rows[k]=put(r,button("",()->swap(k)),395,52,j==0?0:16);
            }
        }
        info=put(body,text("",20,MINT,false),-1,32,13);
        note("标准位置下，Xbox B 对应 A，Xbox A 对应 B。只影响这款游戏，遥控器共用玩家一时也受影响。菜单按键保持不变。",7);
        LinearLayout bar=put(body,box(true),-1,54,21);
        put(bar,button("恢复本玩家默认",()->{layout[port]=BASE;selected=-1;update();}),256,52,0);
        put(bar,button("取消",this::dismiss),256,52,17);
        put(bar,button("保存按键",()->{
            SharedPreferences.Editor e=prefs.edit();
            for(int p=0;p<2;p++)e.putString("buttons."+game.id+"."+p,layout[p]);
            e.apply();dismiss();done.run();
        }),260,52,17);
        initial=rows[0];update();
    }
    private void swap(int k){
        if(selected==-1)selected=k;
        else{
            char[] s=layout[port].toCharArray();char old=s[selected];s[selected]=s[k];s[k]=old;
            layout[port]=new String(s);selected=-1;
        }
        update();
    }
    private void update(){
        player.setText("玩家 "+(port+1)+"    ⇄");
        info.setText(selected<0?"依次选两个位置交换按键，完成后选择「保存按键」。":"已选 "+NAMES[selected]+"，请选择另一个位置。再次选择可取消。");
        for(int i=0;i<8;i++)rows[i].setText((i==selected?"●   ":"")+NAMES[i]+"     →     "+NAMES[BASE.indexOf(layout[port].charAt(i))]);
    }
}
