// SPDX-License-Identifier: GPL-3.0-or-later
package local.brick.player;

import android.content.SharedPreferences;
import android.graphics.*;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.text.SimpleDateFormat;
import java.util.*;
import java.util.concurrent.ExecutorService;

final class GameDetails extends TVPanel {
    private final TextView toggleMenu;
    private final TextView sharingHint,sharingDetail;
    private void showSharing(int mode){
        toggleMenu.setText(mode==0?"共享菜单按键    关":mode==1?"共享菜单按键    开":"共享菜单键 + 肩键");
        sharingHint.setText(mode==0?"两位玩家独立操作。按 OK 或 A 切换共享方式。":
                "两只手柄的 SELECT 和 START 都发给玩家一。");
        sharingDetail.setText(mode==2?"LB / RB 也会触发玩家一的 B / A，游戏中持续生效。":
                mode==1?"方向和动作仍各自独立。再按一次可加上肩键。":
                "适用于只接受玩家一选择和开始的双人游戏。");
    }
    GameDetails(Main a,Main.Game g,Bitmap poster,SharedPreferences prefs,QuickStates s,
                File root,boolean star,Runnable toggle,Runnable play,ExecutorService worker,Runnable refresh){
        super(a,990,"Details");
        heading("游戏详情",g.sys+"    /    "+g.core);
        LinearLayout main=put(body,box(true),-1,281,19);
        FrameLayout cover=put(main,new FrameLayout(a),348,271,0);cover.setBackground(pill(DEEP,18));
        int recent=s.latest(),used=0;
        for(int n=0;n<QuickStates.COUNT;n++)if(s.time(n)>0)used++;
        Bitmap image=recent<0?null:StatePanel.preview(s.image(recent).getPath());
        if(image==null)image=poster;
        if(image!=null){
            ImageView pic=new ImageView(a);pic.setScaleType(ImageView.ScaleType.FIT_CENTER);pic.setImageBitmap(image);
            cover.addView(pic,new FrameLayout.LayoutParams(-1,-1));
        }else cover.addView(center(g.sys,26,MINT),new FrameLayout.LayoutParams(-1,-1));
        LinearLayout meta=put(main,box(false),536,-2,30);
        TextView title=put(meta,text(g.title,29,WHITE,true),-1,-2,0);
        title.setSingleLine(false);title.setMaxLines(2);
        put(meta,text(g.tag.isEmpty()?g.sys:g.tag,20,SOFT,false),-1,34,7);
        put(meta,text("游玩时长     "+PlayTime.format(PlayTime.read(a.getFilesDir(),g.id)),22,MINT,true),-1,40,12);
        put(meta,text("即时存档     "+used+" / 4"+(recent<0?"":"       最近  "+s.stamp(recent)),20,WHITE,false),-1,37,0);
        TextView mapping=put(meta,text("",20,SOFT,false),-1,38,0);
        Runnable describe=()->mapping.setText(GameKeys.custom(GameKeys.read(prefs,g.id))?"按键布局     本游戏独立设置":"按键布局     跟随全局设置");
        describe.run();
        LinearLayout r=put(body,box(true),-1,59,22);
        initial=put(r,button(recent<0?"开始游戏":"选择进度",()->{dismiss();play.run();}),215,56,0);
        put(r,button("独立按键",()->new GameKeys(a,g,prefs,describe).show()),215,56,18);
        put(r,button("存档管理",()->{
            dismiss();new ArchivePanel(a,g,s,root,worker,refresh).show();
        }),215,56,18);
        put(r,button(star?"取消收藏":"加入收藏",()->{dismiss();toggle.run();}),215,56,18);
        LinearLayout sharing=put(body,box(true),-1,85,16);
        sharing.setBackground(pill(DEEP,15));
        toggleMenu=put(sharing,button("",()->showSharing(GameKeys.nextSharing(prefs,g.id))),240,55,14);
        LinearLayout tips=put(sharing,box(false),635,66,20);
        sharingHint=put(tips,text("",20,MINT,true),-1,33,0);
        sharingDetail=put(tips,text("",19,SOFT,false),-1,32,0);
        showSharing(GameKeys.sharing(prefs,g.id));
        note("共享设置只对本游戏生效。按 OK 或 A 切换，按返回或 B 回到列表。",14);
    }
}

final class ArchivePanel extends TVPanel {
    private final QuickStates states;
    private final File root;
    private final ExecutorService worker;
    private final Runnable refresh;
    private final TextView[] times=new TextView[4],save=new TextView[4],load=new TextView[4],del=new TextView[4];
    private final TextView status;
    private boolean busy;
    private interface Job {void run()throws IOException;}
    ArchivePanel(Main a,Main.Game game,QuickStates q,File folder,ExecutorService executor,Runnable update){
        super(a,1016,"Archives");states=q;root=folder;worker=executor;refresh=update;
        heading("存档管理",game.title);
        for(int i=0;i<4;i++){
            final int n=i;
            LinearLayout row=put(body,box(true),-1,63,i==0?23:10);
            put(row,text(QuickStates.label(i),22,WHITE,true),125,60,0);
            times[i]=put(row,text("",19,SOFT,false),170,60,7);
            save[i]=put(row,button("备份",()->job(()->states.backup(root,n),"已备份 "+QuickStates.label(n))),164,55,12);
            load[i]=put(row,button("恢复",()->pick(n)),268,55,12);
            del[i]=put(row,button("删除",()->question(owner,"删除这份存档？",QuickStates.label(n),
                "删除前将生成并校验本地备份。游戏内原生存档和其他位置不受影响。","取消","备份并删除",true,
                ()->job(()->states.remove(root,n),"已备份并删除，可选「恢复」找回")).show()),166,55,12);
        }
        status=put(body,text("每次备份生成一个 ZIP。请仅恢复自己创建的备份。",20,MINT,false),-1,37,20);
        note("备份目录  "+root.getAbsolutePath().replace("/storage/emulated/0/","")+"/"+game.id+"/\n卸载前请把备份复制到应用目录之外。",10);
        TextView close=put(body,button("返回游戏列表",this::dismiss),-1,52,21);
        sync();
        initial=close;
        for(int i=3;i>=0;i--)if(save[i].isEnabled())initial=save[i];else if(load[i].isEnabled())initial=load[i];
    }
    private void enable(TextView t,boolean on){t.setEnabled(on);t.setFocusable(on);t.setAlpha(on?1:.4f);}
    private void sync(){
        for(int n=0;n<4;n++){
            times[n].setText(states.stamp(n));boolean used=states.time(n)>0;
            int count=states.backups(root,n).length;
            enable(save[n],used);enable(del[n],used);enable(load[n],count>0);
            load[n].setText(count>0?"恢复  ·  "+count+" 份备份":"暂无备份");
        }
    }
    private void job(Job work,String message){
        if(busy)return;
        busy=true;status.setText("正在校验，请稍候…");
        worker.execute(()->{
            boolean ok=false;try{work.run();ok=true;}catch(Exception ignored){}
            final boolean done=ok;
            owner.runOnUiThread(()->{
                busy=false;if(owner.isDestroyed())return;
                refresh.run();if(!isShowing())return;
                sync();status.setText(done?message:"操作失败，请检查存储空间和备份文件。");
            });
        });
    }
    private void pick(int n){
        File[] list=states.backups(root,n);if(list.length==0)return;
        TVPanel d=new TVPanel(owner,720,"Restore");
        d.heading("恢复备份",QuickStates.label(n));
        TextView info=d.put(d.body,d.center("",23,MINT),-1,66,18);
        int[] at={0};
        Runnable display=()->info.setText(new SimpleDateFormat("yyyy/MM/dd  HH:mm:ss",Locale.ROOT).format(new Date(list[at[0]].lastModified()))+"      "+(at[0]+1)+" / "+list.length);
        display.run();
        LinearLayout row=d.put(d.body,d.box(true),-1,52,8);
        d.initial=d.put(row,d.button("较新",()->{at[0]=Math.max(0,at[0]-1);display.run();}),315,50,0);
        d.put(row,d.button("较早",()->{at[0]=Math.min(list.length-1,at[0]+1);display.run();}),315,50,16);
        d.note("恢复至原位置。若已有进度，先另存一份备份。",14);
        d.put(d.body,d.button("确认恢复",()->{d.dismiss();job(()->states.restore(root,n,list[at[0]]),"已恢复 "+QuickStates.label(n));}),-1,54,19);
        d.show();
    }
    @Override public boolean dispatchKeyEvent(KeyEvent e){return busy||super.dispatchKeyEvent(e);}
}
