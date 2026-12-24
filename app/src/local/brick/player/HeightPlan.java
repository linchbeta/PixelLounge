package local.brick.player;

import java.io.File;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Locale;

/** Proportional, gently widened and fully stretched layouts share one edge filter. */
public final class HeightPlan {
    private HeightPlan() {}
    static int opening(String code){
        if(code==null)return 0;
        switch(code){
          case "fc":case "md":return 1516;
          case "sfc":case "fbneo":case "gg":return 1546;
          case "gba":return 1740;
          case "gb":case "gbc":return 1288;
          case "pce":return 1238;
          case "ms":return 1768;
          default:return 0;
        }
    }
    static Map<String,String> config(int choice,String code,int w,int h,File engine){
        int base=choice==2?1:0;
        Map<String,String> c=new LinkedHashMap<>(DisplayPlan.config(base,code,w,h,new File(engine,"bezel").getAbsolutePath()));
        int size=opening(code);
        if(choice!=1||size==0||w<=0||h<=0||w*9L!=h*16L)return c;
        File folder=new File(engine,"wideframe");
        File path=new File(folder,code+".cfg");
        if(!path.isFile()||!new File(folder,code+".png").isFile())return c;
        int width=(int)((h*(long)size+540L)/1080L);
        c.put("aspect_ratio_index","20");
        c.put("video_aspect_ratio",String.format(Locale.ROOT,"%.9f",size/1080.0));
        c.put("video_aspect_ratio_auto","false");
        c.put("custom_viewport_width",Integer.toString(width));
        c.put("custom_viewport_x",Integer.toString((w-width)/2));
        c.put("custom_viewport_height",Integer.toString(h));
        c.put("custom_viewport_y","0");
        c.put("input_overlay",path.getAbsolutePath());
        return c;
    }
}
