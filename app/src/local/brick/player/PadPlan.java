// SPDX-License-Identifier: GPL-3.0-or-later
package local.brick.player;

/** Routes a fresh snapshot of physical pads to {P1 device id, P2 device id, flags}. */
public final class PadPlan {
    private PadPlan(){}

    public static int[] route(int[] ids,int[] vendor,int[] product,boolean shared,boolean shortcuts){
        if(ids.length==0)return new int[]{-1,-1,0};
        // Bit 0 shares controls, bit 1 enables optional shoulder shortcuts.
        int flags=shared?((ids.length>=2?1:0)|(shortcuts?2:0)):0;
        if(ids.length==1)return new int[]{ids[0],-1,flags};

        int p1=-1,p2=-1;
        for(int i=0;i<ids.length;i++){
            if(vendor[i]!=0x045e)continue;
            if(product[i]==0x0b20&&p1<0)p1=i;
            if(product[i]==0x0b13&&p2<0)p2=i;
        }
        // Preserve enumeration order for two identical models. Device ids
        // can change on reconnect, so never cache a previous assignment.
        if(p1<0&&p2==0&&vendor[1]==vendor[0]&&product[1]==product[0])p2=1;
        if(p1<0)p1=p2==0?1:0;
        if(p2<0)p2=p1==0?1:0;
        return new int[]{ids[p1],ids[p2],flags};
    }
}
