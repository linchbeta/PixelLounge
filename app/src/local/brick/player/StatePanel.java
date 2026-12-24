// SPDX-License-Identifier: GPL-3.0-or-later
package local.brick.player;

import android.app.Activity;
import android.graphics.*;
import android.view.*;
import android.widget.*;

public final class StatePanel extends TVPanel {
    public interface Action {void choose(int slot,boolean save);}
    private final Action action;
    private final QuickStates data;
    private TVPanel confirm;
    public StatePanel(Activity context,String title,QuickStates states,boolean running,Action callback){
        super(context,1088,"Progress");
        action=callback;data=states;
        heading(running?"即时存档":"继续游戏",title);
        int latest=data.latest();
        LinearLayout cards=put(body,box(true),-1,-2,23);
        View firstEmpty=null,mostRecent=null;
        for(int i=0;i<QuickStates.COUNT;i++){
            final int n=i;
            boolean used=data.time(n)>0;
            LinearLayout col=put(cards,box(false),241,-2,n==0?0:16);
            LinearLayout card=put(col,box(false),-1,-2,0);
            card.setBackground(pill(0xff102e43,14));
            card.setPadding(px(10),px(10),px(10),px(12));
            FrameLayout frame=put(card,new FrameLayout(owner),-1,154,0);
            frame.setBackground(pill(DEEP,8));
            Bitmap image=used?preview(data.image(n).getAbsolutePath()):null;
            if(image!=null){
                ImageView picture=new ImageView(context);picture.setScaleType(ImageView.ScaleType.FIT_CENTER);
                picture.setImageBitmap(image);frame.addView(picture,new FrameLayout.LayoutParams(-1,-1));
            }else frame.addView(center(used?"已保存":n==QuickStates.EXIT?"退出时可保存":"空位",20,used?SOFT:MUTED),new FrameLayout.LayoutParams(-1,-1));
            if(n==latest){
                TextView badge=center("最新",16,INK);badge.setBackground(pill(MINT,6));
                FrameLayout.LayoutParams b=new FrameLayout.LayoutParams(px(56),px(27),Gravity.RIGHT|Gravity.TOP);
                b.setMargins(0,px(6),px(6),0);frame.addView(badge,b);
            }
            put(card,center(QuickStates.label(n),22,WHITE),-1,32,10);
            put(card,center(used?data.stamp(n):"—",18,SOFT),-1,27,2);
            if(running){
                if(n!=QuickStates.EXIT){
                    TextView save=put(col,button(used?"覆盖存档":"保存到这里",()->select(n,true)), -1,52,14);
                    if(firstEmpty==null&&!used)firstEmpty=save;
                    if(initial==null)initial=save;
                    save.setContentDescription(QuickStates.label(n)+"，"+save.getText());
                }else put(col,center("保存并退出时更新",17,SOFT),-1,52,14);
            }
            if(used){
                TextView read=put(col,button(running?"读取存档":"继续游戏",()->select(n,false)),-1,52,10);
                read.setContentDescription(QuickStates.label(n)+"，"+read.getText()+"，"+data.stamp(n));
                if(n==latest)mostRecent=read;
            }else put(col,center("暂无记录",19,MUTED),-1,52,10);
        }
        LinearLayout footer=put(body,box(true),-1,56,23);
        put(footer,text(running?"选空位保存当前画面，读取前会再次确认。":"选择进度继续，或从标题画面重新开始。",19,SOFT,false),755,56,0);
        TextView other=put(footer,button(running?"返回菜单":"从头开始",()->{if(running)cancel();else finishPick(-1,false);}),241,53,16);
        if(running){if(firstEmpty!=null)initial=firstEmpty;else if(mostRecent!=null)initial=mostRecent;}
        else initial=mostRecent==null?other:mostRecent;
        inGame=running;
    }
    private final boolean inGame;
    static Bitmap preview(String path){
        BitmapFactory.Options opts=new BitmapFactory.Options();opts.inJustDecodeBounds=true;
        BitmapFactory.decodeFile(path,opts);
        if(opts.outWidth<1||opts.outHeight<1)return null;
        opts.inSampleSize=1;
        while(opts.outWidth/opts.inSampleSize>600||opts.outHeight/opts.inSampleSize>480)opts.inSampleSize*=2;
        opts.inJustDecodeBounds=false;return BitmapFactory.decodeFile(path,opts);
    }
    private void select(int n,boolean save){
        if(!inGame||(save&&data.time(n)==0)){finishPick(n,save);return;}
        confirm=question(owner,save?"覆盖这份存档？":"读取这份存档？",QuickStates.label(n)+"    "+data.stamp(n),
                save?"这个位置的旧进度将被替换，其他位置不受影响。":"当前未保存的进度会丢失。需要保留时，请先另存到空位。",
                "返回",save?"确认覆盖":"确认读取",true,()->finishPick(n,save));
        confirm.show();
    }
    private void finishPick(int n,boolean save){dismiss();action.choose(n,save);}
    @Override protected void onStop(){if(confirm!=null)confirm.dismiss();super.onStop();}
}
