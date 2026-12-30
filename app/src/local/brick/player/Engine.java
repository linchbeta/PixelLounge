package local.brick.player;

import android.content.Context;
import android.view.InputDevice;
import java.io.*;
import java.util.*;
import java.util.zip.*;

public final class Engine {
    private final Context app;
    private final File files, engine, lib;
    Engine(Context c) {
        app=c.getApplicationContext();
        files=app.getFilesDir();
        engine=new File(files,"engine41");
        lib=new File(app.getApplicationInfo().nativeLibraryDir);
    }
    static File mkdir(File f) throws IOException {
        if(!f.isDirectory()&&!f.mkdirs()&&!f.isDirectory())throw new IOException("无法创建目录 "+f.getName());
        return f;
    }
    void prepare() throws IOException {
        File tag=new File(engine,".complete-54-"+app.getApplicationInfo().sourceDir.hashCode());
        if(tag.isFile())return;
        mkdir(engine);
        byte[] buf=new byte[65536];
        try(ZipInputStream z=new ZipInputStream(new BufferedInputStream(app.getAssets().open("runtime.zip"),131072))){
            ZipEntry e;
            while((e=z.getNextEntry())!=null) {
                File file=new File(engine,e.getName());
                if(!file.getCanonicalPath().startsWith(engine.getCanonicalPath()+"/"))throw new IOException();
                if(e.isDirectory()){mkdir(file);continue;}
                mkdir(file.getParentFile());
                try(OutputStream o=new FileOutputStream(file)){
                    int n;while((n=z.read(buf))!=-1)o.write(buf,0,n);
                }
            }
        }
        for(String dir:new String[]{"integer","scale2x","wideframe","sharp"}){
            File folder=mkdir(new File(engine,dir));
            for(String n:app.getAssets().list(dir)){
                if(!(n.endsWith(".png")||n.endsWith(".cfg")||n.endsWith(".glslp")||n.endsWith(".glsl")))continue;
                String dst=n.endsWith(".glslp")?"global.glslp":n;
                try(InputStream in=app.getAssets().open(dir+"/"+n);OutputStream o=new FileOutputStream(new File(folder,dst))){
                    int count;while((count=in.read(buf))!=-1)o.write(buf,0,count);
                }
            }
        }
        tag.createNewFile();
    }
    File core(String name) throws IOException {
        if(!name.matches("[a-z0-9_]+"))throw new IOException("无效的游戏核心");
        File file=new File(lib,"lib"+name+"_libretro_android.so");
        if(!file.isFile())throw new IOException("未找到 "+name+" 核心");
        return file;
    }
    String dir(String name)throws IOException{return mkdir(new File(files,name)).getAbsolutePath();}
    static int countPads(){
        return padIds().length;
    }
    // Android controller numbers also include virtual-search. Track the actual
    // devices, including multiple pads with the same Bluetooth name.
    public static int[] padIds(){
        int[] ids=InputDevice.getDeviceIds();
        int physicalPads=0;
        for(int id:ids){
            InputDevice d=InputDevice.getDevice(id);
            if(d==null||d.isVirtual()||"virtual-search".equalsIgnoreCase(d.getName()))continue;
            if(d.getVendorId()==10007 && d.getProductId()==12985)continue;
            if(!d.supportsSource(InputDevice.SOURCE_JOYSTICK)&&!d.supportsSource(InputDevice.SOURCE_GAMEPAD))continue;
            boolean[] face=d.hasKeys(96,97,99,100,108);
            if((face[0]||face[1])&&(face[2]||face[3]||face[4]||
                    d.supportsSource(InputDevice.SOURCE_JOYSTICK)))ids[physicalPads++]=id;
        }
        Arrays.sort(ids,0,physicalPads);
        return Arrays.copyOf(ids,physicalPads);
    }
    static boolean hasXbox(){
        for(int id:InputDevice.getDeviceIds()){
            InputDevice d=InputDevice.getDevice(id);
            if(d!=null && !d.isVirtual() && PadLayout.isXbox(d.getVendorId(),d.getProductId()))return true;
        }
        return false;
    }
    private void controls(Map<String,String> cfg,boolean remoteLaunch,PadLayout layout,int physicalPads)throws IOException{
        // Only RetroArch's native menu. TV menus handle physical Android A/B.
        cfg.put("menu_swap_ok_cancel_buttons",Boolean.toString(!remoteLaunch&&!layout.byLetter));
        cfg.put("all_users_control_menu","true");
        // 1.22.2 matches reconnects by name only. Two Xbox pads can have the
        // same name even with different PIDs. Never merge their device IDs.
        cfg.put("android_input_disconnect_workaround","false");
        // Android supports a keyboard and a joypad for the same player.
        // Bind the real remote by USB ID; the framework keyboard uses
        // SOURCE_KEYBOARD and is handled by the same native keyboard path.
        cfg.put("input_android_physical_keyboard","2717:32b9 Xiaomi RC");
        cfg.put("input_exit_emulator","f12");
        cfg.put("input_screenshot","nul");
        cfg.put("quit_press_twice","false");
        cfg.put("input_player1_analog_dpad_mode","1");
        cfg.put("input_player2_analog_dpad_mode","1");
        // Two gamepads keep independent native ports. Suppress only the
        // remote's gameplay bindings, leaving game/exit menus available.
        boolean allowRemote=physicalPads<2;
        cfg.put("input_player1_a",allowRemote?"enter":"nul");
        cfg.put("input_player1_b",allowRemote?"z":"nul");
        for(String key:new String[]{"up","down","left","right"})cfg.put("input_player1_"+key,allowRemote?key:"nul");
        cfg.put("input_player1_start","s");
        cfg.put("input_player1_select","rshift");
        android.util.Log.i("BrickTV","Controls: physicalPads="+physicalPads+" keyboardRC="+allowRemote+" profile="+layout.directory());
        cfg.put("input_remap_binds_enable","true");
        cfg.put("auto_remaps_enable","true");
        cfg.put("notification_show_remap_load","false");
    }
    File config(String profile,int mode,String code,int width,int height,boolean remote,int fill,int pads,PadLayout layout, QuickStates progress,int resume,String id,String[] bindings) throws IOException {
        Map<String,String> cfg=new LinkedHashMap<>();
        for(String key:("video_vsync video_force_aspect video_allow_rotate video_threaded audio_enable audio_sync "+
                "input_autodetect_enable menu_swap_ok_cancel_buttons input_overlay_hide_in_menu").split(" "))cfg.put(key,"true");
        for(String key:("config_save_on_exit bundle_assets_extract_enable auto_shaders_enable video_shader_enable "+
                "auto_overrides_enable video_smooth menu_show_start_screen input_overlay_enable_autopreferred "+
                "input_overlay_auto_scale input_overlay_auto_rotate input_overlay_hide_when_gamepad_connected "+
                "input_overlay_pointer_enable menu_enable_widgets log_to_file content_history_write input_auto_mouse_grab").split(" "))cfg.put(key,"false");
        cfg.put("video_driver","gl");cfg.put("video_filter","");cfg.put("audio_driver","opensl");
        cfg.put("audio_volume","3.000000");cfg.put("audio_latency","128");cfg.put("audio_out_rate","48000");
        cfg.put("input_joypad_driver","android");cfg.put("input_driver","android");
        cfg.put("menu_driver","ozone");cfg.put("user_language","12");cfg.put("quit_on_close_content","1");
        cfg.put("input_menu_toggle_gamepad_combo","2");cfg.put("input_menu_toggle_btn","82");cfg.put("input_menu_toggle","m");
        cfg.put("input_overlay_opacity","1.000000");cfg.put("input_overlay_show_inputs","0");
        cfg.put("assets_directory",new File(engine,"assets").getAbsolutePath());
        cfg.put("joypad_autoconfig_dir",new File(engine,layout.directory()).getAbsolutePath());
        cfg.put("libretro_directory",lib.getAbsolutePath());cfg.put("libretro_info_path",new File(engine,"info").getAbsolutePath());
        cfg.put("savefile_directory",dir("saves"));cfg.put("savestate_directory",progress.prepare(resume));
        cfg.put("sort_savestates_enable","false");cfg.put("sort_savestates_by_content_enable","false");
        cfg.put("savestate_auto_index","false");cfg.put("state_slot","0");
        cfg.put("savestate_auto_save","false");cfg.put("savestate_auto_load",Boolean.toString(resume>=0));
        cfg.put("savestate_thumbnail_enable","true");cfg.put("savestate_file_compression","false");
        cfg.put("video_gpu_screenshot","false");
        cfg.put("input_save_state","f2");cfg.put("input_load_state","f4");
        cfg.put("system_directory",dir("system"));cfg.put("screenshot_directory",dir("screenshots"));
        cfg.put("cache_directory",app.getCacheDir().getAbsolutePath());
        cfg.put("rgui_config_directory",dir("config"));cfg.put("playlist_directory",dir("playlists"));
        cfg.put("input_remapping_directory",dir("remaps"));cfg.put("core_options_path",dir("config")+"/options.cfg");
        cfg.put("overlay_directory",new File(engine,"bezel").getAbsolutePath());
        controls(cfg,remote,layout,pads);
        GameKeys.apply(files,cfg,id,bindings);
        cfg.put("log_verbosity","false");
        boolean framed=mode==5 && IntegerFrame.supports(code) && width*9L==height*16L;
        int plan=framed?4:mode>=5?0:mode;
        cfg.putAll(DisplayPlan.config(plan,code,width,height,cfg.get("overlay_directory")));
        if(framed)cfg.putAll(IntegerFrame.config(code,width,height,engine));
        if(mode==7)cfg.putAll(HeightPlan.config(fill,code,width,height,engine));
        if(mode==6||mode==7){
            String path=new File(engine,mode==7?"sharp":"scale2x").getAbsolutePath();
            cfg.put("video_shader_enable","true");
            cfg.put("video_shader_delay","0");
            cfg.put("auto_shaders_enable","true");
            cfg.put("rgui_config_directory",path);
            cfg.put("video_shader_dir",path);
        }
        File target=new File(dir("profiles"),profile+".cfg");
        try(Writer out=new BufferedWriter(new OutputStreamWriter(new FileOutputStream(target),"UTF-8"))){
            for(Map.Entry<String,String> e:cfg.entrySet())out.write(e.getKey()+" = \""+e.getValue()+"\"\n");
        }
        return target;
    }
}

