package local.brick.player;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.ColorDrawable;
import android.os.*;
import android.view.*;
import android.view.inputmethod.*;
import android.widget.*;
import android.util.LruCache;
import android.util.Log;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;
import java.text.SimpleDateFormat;

public final class Main extends Activity {
    private Engine engine;
    private Library library;
    private boolean loaded, importing;
    private int done,total;
    private Dialog importer;
    private Dialog overlay;
    private final Map<String,Long> saved=new HashMap<>();
    private final List<String> progressIds=new ArrayList<>();
    private QuickStates states(Game g){return new QuickStates(getFilesDir(),g.id,g.rom);}
    private void refreshProgress(){
        if(worker.isShutdown())return;
        worker.execute(()->{
            HashMap<String,Long> found=new HashMap<>();
            File[] folders=new File(getFilesDir(),"quick-v1").listFiles();
            if(folders!=null)for(File dir:folders){
                Game g=index.get(dir.getName());if(g==null)continue;
                QuickStates s=states(g);int n=s.latest();
                if(n>=0)found.put(g.id,s.time(n));
            }
            ArrayList<String> order=new ArrayList<>(found.keySet());
            Collections.sort(order,(a,b)->Long.compare(found.get(b),found.get(a)));
            ui.post(()->{
                if(isDestroyed())return;
                saved.clear();saved.putAll(found);progressIds.clear();progressIds.addAll(order);
                Page p=cur();
                if(p.kind==LIST&&p.title.equals("我的存档")){
                    Game selected=p.items.isEmpty()?null:p.items.get(p.pos);
                    p.items.clear();for(String id:order)p.items.add(index.get(id));
                    p.pos=Math.max(0,p.items.indexOf(selected));
                }
                redraw();
            });
        });
    }
    private android.net.Uri pendingZip;
    private static final int PICK=402;
    private void openZip(Intent intent){
        if(intent!=null&&Intent.ACTION_VIEW.equals(intent.getAction())&&"content".equals(intent.getScheme())){
            pendingZip=intent.getData();
            if(ready)askImport("");
        }
    }
    private void askImport(String failure){
        if(!ready||isFinishing()||isDestroyed())return;
        if(importer!=null&&importer.isShowing())importer.dismiss();
        final android.net.Uri selected=pendingZip;
        pendingZip=null;
        boolean staged=selected==null&&library.archive.isFile();
        String path=library.root.getAbsolutePath().replace("/storage/emulated/0/","");
        String hint=selected!=null?"是否从所选文件导入 自己的游戏库？":staged?
            "已找到 PixelLounge.zip，按确定导入游戏库。":
            "选择 PixelLounge.zip，或将它复制到以下目录后重新打开应用。\n\n"+path+"/";
        boolean found=staged||selected!=null;
        importer=TVPanel.question(this,loaded?"游戏资源管理":"导入游戏库","Pixel Lounge",
            (failure.isEmpty()?"":failure+"\n\n")+hint+"\n\n导入会替换当前目录，原存档保留。请只导入可信资源。",
            loaded?"返回":"稍后",found?"开始导入":"选择文件",loaded&&found,()->{
                if(found)startImport(selected);else chooseZip();
            });
        importer.show();
    }
    private void chooseZip(){
        for(String action:new String[]{Intent.ACTION_OPEN_DOCUMENT,Intent.ACTION_GET_CONTENT}){
            Intent p=new Intent(action).setType("*/*").addCategory(Intent.CATEGORY_OPENABLE);
            ComponentName target=p.resolveActivity(getPackageManager());
            if(target==null||target.getPackageName().contains("frameworkpackagestubs"))continue;
            try{startActivityForResult(p,PICK);return;}catch(RuntimeException ignored){}
        }
        notice("系统缺少文件选择器，请复制到指定目录");
    }
    private static final int PLAY_GAME=7051;
    @Override protected void onActivityResult(int req,int status,Intent data){
        super.onActivityResult(req,status,data);
        if(req==PLAY_GAME&&status==RESULT_OK&&data!=null){
            String id=data.getStringExtra("REASSIGN_GAME");
            if(id!=null){
                long deadline=SystemClock.elapsedRealtime()+5500;
                ui.postDelayed(()->resumeWithPads(id,deadline),220);
            }
        }
        if(req==PICK&&status==RESULT_OK&&data!=null&&"content".equals(data.getScheme()))startImport(data.getData());
    }
    private boolean gameRunning(){
        List<ActivityManager.RunningAppProcessInfo> processes=getSystemService(ActivityManager.class).getRunningAppProcesses();
        if(processes!=null)for(ActivityManager.RunningAppProcessInfo p:processes)
            if((getPackageName()+":game").equals(p.processName))return true;
        return false;
    }
    private void resumeWithPads(String id,long deadline){
        // A new Activity alone may reuse native driver globals. Wait for the
        // finished :game process, but never pull the user back from Home.
        if(!visible||leaving||isFinishing()||isDestroyed()||importing)return;
        if(SystemClock.elapsedRealtime()>=deadline){
            notice("手柄暂存已保留，请重新打开游戏继续");
            return;
        }
        if(!ready||!hasWindowFocus()||gameRunning()){
            ui.postDelayed(()->resumeWithPads(id,deadline),160);
            return;
        }
        Game g=index.get(id);
        if(g!=null&&loaded&&states(g).pendingPads())play(g,QuickStates.REASSIGN);
    }
    private void startImport(final android.net.Uri uri){
        if(!ready||importing)return;
        importing=true;ready=false;done=0;total=1;
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        problem="正在校验游戏文件…";redraw();
        worker.execute(()->{
            String failure="";
            try{
                InputStream input=uri==null?new FileInputStream(library.archive):getContentResolver().openInputStream(uri);
                library.unpack(input,(n,t)->{
                    if(n%3==0||n==1||n==t)ui.post(()->{done=n;total=t;redraw();});
                });
            }catch(Exception e){
                Log.e(TAG,"Import failed",e);
                failure=e.getMessage()==null?"资源包读取失败，请检查文件和空间":e.getMessage();
                if(failure.length()>70)failure="请检查文件是否完整和剩余空间";
            }
            final String error=failure;
            final boolean ok=library.complete();
            ui.post(()->{
                if(isDestroyed()||isFinishing())return;
                getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
                // Keep showing the progress view until a new activity has loaded the new index.
                if(error.isEmpty()&&ok){setIntent(new Intent(this,Main.class));recreate();return;}
                loaded=ok&&!systems.isEmpty();ready=true;importing=false;problem="";redraw();
                askImport(error.isEmpty()?"无法读取新目录":error);
            });
        });
    }
    static final int HOME=0,SYSTEM=1,LIST=2,SETTINGS=3,FOLDERS=4;
    static final int WHITE=0xfff8fdff,SOFT=0xffa6c6d5,AQUA=0xff43f5de,INK=0xff082840;
    static final String[] NAV={"收藏","平台","精选","最近","存档","设置","搜索"};
    static final String[] ART={"favorites","games","best","recent","settings"};
    static class Game {
        String id,title,sys,tag,rom,core,artCode,keywords;
        int offset,length;
    }
    static class Shelf {
        String name,icon,poster;
        List<Game> items=new ArrayList<>();
        Shelf(String n,String i){name=n;icon=i;}
    }
    static class Page {
        int kind,pos; String title;
        List<Game> items;
        List<Shelf> folders;
        Page(int k,String n,int i){kind=k;title=n;pos=i;}
    }
    private final ArrayList<Game> all=new ArrayList<>();
    private final HashMap<String,Game> index=new HashMap<>();
    private final ArrayList<Shelf> systems=new ArrayList<>(),sets=new ArrayList<>();
    private final ArrayList<String> stars=new ArrayList<>(),history=new ArrayList<>();
    private final ArrayDeque<Page> stack=new ArrayDeque<>();
    private final LruCache<String,Bitmap> icons=new LruCache<String,Bitmap>(12*1024*1024){
        protected int sizeOf(String k,Bitmap b){return b.getAllocationByteCount();}
    };
    private final Set<String> loadingArt=new HashSet<>(), badArt=new HashSet<>();
    private boolean visible;
    private volatile int artEpoch;
    private final LruCache<Integer,Bitmap> covers=new LruCache<Integer,Bitmap>(4*1024*1024) {
        protected int sizeOf(Integer k,Bitmap b){return b.getByteCount();}
    };
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private final Handler ui=new Handler(Looper.getMainLooper());
    private static final String TAG="BrickTV";
    private SharedPreferences pref;
    boolean toolbar=false;
    int lane=2,platformIndex=0,collectionIndex=0;
    List<Shelf> currentLane(){return lane==2?sets:systems;}
    int position(){return lane==2?collectionIndex:platformIndex;}
    Shelf selected(){return currentLane().get(position());}
    void resetHome(){
        stack.clear();toolbar=false;lane=2;platformIndex=0;collectionIndex=0;
        stack.push(new Page(HOME,"",2));redraw();
    }
    private Stage stage;
    private boolean ready;
    private int screenMode,fill,previewFill;
    private static final int MAX_HEIGHT=7;
    private static final String[] WIDTH_NAME={"原比例","微加宽","全屏"};
    private static final String[] WIDTH_HELP={
        "保留游戏比例，GBA 画面占屏约 84%。",
        "GBA 画面占屏约 91%，人物加宽 7.4%。竖屏街机保持原比例。",
        "不裁边，铺满屏幕。GBA 人物加宽约 19%。"
    };
    private boolean remoteLaunch;
    private boolean xboxLetters,previewLetters;
    private static boolean isXiaomi(KeyEvent e){
        InputDevice d=e.getDevice();
        if(d!=null && d.getVendorId()==10007 && d.getProductId()==12985)return true;
        if(d!=null && !d.isVirtual())return false;
        for(int id:InputDevice.getDeviceIds()){
            InputDevice p=InputDevice.getDevice(id);
            if(p!=null&&p.getVendorId()==10007&&p.getProductId()==12985)return true;
        }
        return false;
    }
    static final String[] MODE_NAME={"智能模式","全屏模式","原始模式","怀旧模式","像素模式","清晰模式","Scale2x","满高锐利"};
    static final String[] MODE_BRIEF={"按平台配边框","16:9 拉伸","保留原比例","CRT 扫描线","整数倍放大","整数倍 + 边框","平滑像素轮廓","左右调宽度"};
    static final String[] MODE_TEXT={
        "按平台和街机方向匹配主题，保留完整画面。",
        "拉伸至 16:9，画面铺满屏幕，人物会变宽。",
        "按模拟器核心的建议比例显示，屏幕两侧可能留黑。",
        "主题边框配合轻微扫描线和暗角，模拟老电视。",
        "按整倍数放大像素，画面清晰，四周可能留黑。",
        "FC、GBA、GB、GBC 和 GG 采用整数倍显示，其余沿用智能。",
        "修整像素轮廓，减少斜线锯齿，适合动作游戏。",
        "填满高度，在像素交界处修整边缘。"
    };
    private String profile(Game g){
        final String code=g.artCode;
        switch(screenMode){
            case 1:return "full";
            case 2:return "original";
            case 3:return "crt-"+code;
            case 4:return "pixel";
            case 5:return "clear-"+code;
            case 6:return "scale2x-"+code;
            case MAX_HEIGHT:return "height-"+fill+"-"+code;
            default:return "smart-"+code;
        }
    }
    private String problem="",message="";
    private long messageEnd,axisTime,launchAt;
    private volatile int pending=-1;
    private final Set<Integer> unavailable=new HashSet<>();
    private final SimpleDateFormat clock=new SimpleDateFormat("HH:mm",Locale.ROOT);
    private Page cur(){return stack.peek();}
    private void enter(Page p){stack.push(p);redraw();}
    private void redraw(){if(stage!=null)stage.postInvalidateOnAnimation();}
    private void notice(String s){message=s;messageEnd=SystemClock.elapsedRealtime()+2050;redraw();ui.postDelayed(this::redraw,2100);}
    private void fullscreen(){
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN|View.SYSTEM_UI_FLAG_HIDE_NAVIGATION|View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY|View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN|View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION|View.SYSTEM_UI_FLAG_LAYOUT_STABLE);
    }
    @Override public void onCreate(Bundle state){
        super.onCreate(state);
        getWindow().setBackgroundDrawable(new ColorDrawable(INK));
        fullscreen();
        pref=getSharedPreferences("shelf",MODE_PRIVATE);
        xboxLetters=previewLetters=pref.getBoolean(PadLayout.PREFERENCE,false);
        if(state==null)openZip(getIntent());
        engine=new Engine(this);
        if(!pref.getBoolean("height42",false)){
            SharedPreferences.Editor upgrade=pref.edit().putBoolean("height42",true);
            upgrade.putInt("screenMode",MAX_HEIGHT).putInt("widthChoice",0);
            upgrade.apply();
        }
        screenMode=pref.getInt("screenMode",MAX_HEIGHT);
        if(screenMode<0||screenMode>=MODE_NAME.length)screenMode=MAX_HEIGHT;
        previewFill=fill=Math.max(0,Math.min(2,pref.getInt("widthChoice",0)));
        resetHome();
        stage=new Stage(this);setContentView(stage);stage.requestFocus();
        worker.execute(()->{
            try {
                engine.prepare();
                library=new Library(this);
                boolean complete=library.complete();
                Map<String,Shelf> groups=new LinkedHashMap<>();
                if(complete)for(Game g:library.games()){
                    g.keywords=(g.title+"\n"+g.sys+"\n"+g.tag+"\n"+abbr(g.title)).toLowerCase(Locale.ROOT);
                    index.put(g.id,g);all.add(g);
                    Shelf s=groups.get(g.sys);
                    if(s==null){
                        s=new Shelf(g.sys,"ic-"+g.artCode);s.poster=g.artCode;
                        groups.put(g.sys,s);systems.add(s);
                    }
                    s.items.add(g);
                }
                if(complete){
                    hydrate(stars,"star",new TreeMap<>());
                    hydrate(history,"history",new TreeMap<>());
                    Shelf full=new Shelf("全部游戏","ic-all");full.poster="all";full.items.addAll(all);sets.add(full);
                    for(Shelf s:systems)sets.add(s);
                }
                ui.post(()->{loaded=complete;ready=true;if(state!=null&&complete)restore();refreshProgress();redraw();
                    if(pendingZip!=null||!loaded)askImport("");
                });
            }catch(Exception e){ Log.e(TAG,"Catalog",e);ui.post(()->{problem="未读到游戏库，请检查本机目录";redraw();});}
        });
    }
    void hydrate(ArrayList<String> target,String k,TreeMap<Integer,String> map){
        if(pref.contains(k)){
            for(String id:pref.getString(k,"").split(","))if(index.containsKey(id)&&!target.contains(id))target.add(id);
        }else target.addAll(map.values());
    }
    // Keep only visible or recently used artwork. Decode off the UI thread.
    Bitmap picture(String name){
        if(name==null||!visible||worker.isShutdown())return null;
        Bitmap cached=icons.get(name);
        if(cached!=null||badArt.contains(name)||!loadingArt.add(name))return cached;
        final int epoch=artEpoch;
        worker.execute(()->{
            if(epoch!=artEpoch)return;
            String ext=name.startsWith("wide-")?".jpg":name.startsWith("poster-")?".webp":".png";
            Bitmap decoded=null;
            try(InputStream in=getAssets().open(name+ext)){
                decoded=BitmapFactory.decodeStream(in);
            }catch(IOException ex){Log.w(TAG,"Art "+name,ex);}
            final Bitmap bmp=decoded;
            ui.post(()->{
                if(epoch!=artEpoch||!visible||isDestroyed())return;
                loadingArt.remove(name);
                if(bmp==null)badArt.add(name);
                else icons.put(name,bmp);
                redraw();
            });
        });
        return null;
    }
    private void clearArtwork(){
        artEpoch++;
        loadingArt.clear();
        pending=-1;
        icons.evictAll();
        covers.evictAll();
    }
    private static int menuSerial;
    private final int menuInstance=++menuSerial;
    private boolean leaving, idleExit;
    private final Runnable dismissIdleMenu=()->{
        if(menuInstance!=menuSerial||visible||!ready||importing||isFinishing()||isDestroyed()
            ||pref.contains("playing")||isChangingConfigurations()||isInMultiWindowMode())return;
        // Never finish the task under a running game or over an open file chooser.
        ActivityManager manager=getSystemService(ActivityManager.class);
        try {
            for(ActivityManager.RunningAppProcessInfo proc:manager.getRunningAppProcesses())
                if((getPackageName()+":game").equals(proc.processName))return;
            for(ActivityManager.AppTask task:manager.getAppTasks()){
                ActivityManager.RecentTaskInfo info=task.getTaskInfo();
                if(info.topActivity==null||!getComponentName().equals(info.topActivity))return;
            }
        }catch(RuntimeException unsupported){return;}
        idleExit=true;
        Log.i(TAG,"Idle library closed after 60s");
        finish();
    };
    @Override protected void onUserLeaveHint(){leaving=true;super.onUserLeaveHint();}
    @Override protected void onStart(){super.onStart();visible=true;leaving=false;ui.removeCallbacks(dismissIdleMenu);}

    @Override protected void onStop(){
        visible=false;
        clearArtwork();
        ui.removeCallbacks(dismissIdleMenu);
        if(leaving && ready && !importing && !pref.contains("playing") && !isFinishing() &&
            (importer==null||!importer.isShowing()) && true)
            ui.postDelayed(dismissIdleMenu,60000);
        leaving=false;
        super.onStop();
    }
    @Override public void onTrimMemory(int level){
        super.onTrimMemory(level);
        if(!visible)clearArtwork();
        else if(level>=TRIM_MEMORY_RUNNING_LOW&&level<TRIM_MEMORY_UI_HIDDEN){
            icons.trimToSize(6*1024*1024);
            covers.trimToSize(2*1024*1024);
        }
    }
    void save(String k,List<String> list){pref.edit().putString(k,android.text.TextUtils.join(",",list)).apply();}
    void restore(){
        String saved=pref.getString("playing","");
        if(saved.length()==0)return;
        pref.edit().remove("playing").apply();
        Game g=index.get(saved);
        if(g==null)return;
        for(int i=0;i<systems.size();i++){
            Shelf shelf=systems.get(i);
            if(!shelf.name.equals(g.sys))continue;
            lane=1;platformIndex=i;cur().pos=1;
            Page list=new Page(LIST,g.sys,Math.max(0,shelf.items.indexOf(g)));list.items=shelf.items;stack.push(list);
            break;
        }
    }
    @Override protected void onNewIntent(Intent intent){
        super.onNewIntent(intent);openZip(intent);
        if(Intent.ACTION_MAIN.equals(intent.getAction())){
            resetHome();
        }
    }
    @Override protected void onResume(){super.onResume();leaving=false;ui.removeCallbacks(dismissIdleMenu);fullscreen(); if(ready){pref.edit().remove("playing").apply();refreshProgress();}redraw();}
    @Override protected void onDestroy(){if(overlay!=null)overlay.dismiss();if(importer!=null)importer.dismiss();visible=false;clearArtwork();worker.shutdownNow();ui.removeCallbacksAndMessages(null);super.onDestroy();
        if(idleExit&&isFinishing()&&menuInstance==menuSerial){
            Looper.myQueue().addIdleHandler(()->{
                if(menuInstance==menuSerial&&!visible)android.os.Process.killProcess(android.os.Process.myPid());
                return false;
            });
        }
    }
    @Override public void onWindowFocusChanged(boolean focus){super.onWindowFocusChanged(focus);if(focus)fullscreen();}
    void back(){ if(importing)return;if(stack.size()>1){stack.pop();redraw();}else if(toolbar){toolbar=false;cur().pos=lane;redraw();}else finish();}
    @Override public void onBackPressed(){back();}
    private void details(Game g){
        if(!loaded){askImport("");return;}
        Bitmap cover=art(g);
        if(cover==null)for(Shelf s:systems)if(s.name.equals(g.sys)){cover=picture(s.icon);break;}
        popup(new GameDetails(this,g,cover,pref,states(g),new File(library.root,"Backups"),stars.contains(g.id),
                this::favorite,()->launch(g),worker,this::refreshProgress));
    }
    private void launch(Game g){
        QuickStates data=states(g);
        if(data.pendingPads()){
            TVPanel recover=TVPanel.question(this,"恢复手柄暂存？",g.title,"上次重新分配手柄时留下了临时进度。常规存档没有变化。",
                    "正常启动","恢复暂存",false,()->play(g,QuickStates.REASSIGN),
                    ()->{data.clearPads();normalLaunch(g,data);});
            popup(recover);
            return;
        }
        normalLaunch(g,data);
    }
    private void normalLaunch(Game g,QuickStates data){
        if(data.latest()<0){play(g,-1);return;}
        popup(new StatePanel(this,g.title,data,false,(slot,ignored)->play(g,slot)));
    }
    private void popup(Dialog dialog){
        overlay=dialog;
        dialog.setOnDismissListener(d->{if(overlay==dialog)overlay=null;});
        dialog.show();
    }
    private void play(Game g,int resume){
        if(resume!=QuickStates.REASSIGN&&SystemClock.elapsedRealtime()-launchAt<1000)return;
        try{
            if(!loaded){askImport("");return;}
            File rom=library.game(g.rom), core=engine.core(g.core);
            int[] padIds=PadSettings.order(this);
            int pads=padIds.length;
            PadLayout layout=new PadLayout(g.core,Engine.hasXbox(),xboxLetters);
            String[] bindings=GameKeys.read(pref,g.id);
            File cfg=engine.config(profile(g),screenMode,g.artCode,stage.getWidth(),stage.getHeight(),remoteLaunch,fill,pads,layout,states(g),resume,g.id,bindings);
            Intent i=new Intent(this,com.retroarch.browser.retroactivity.RetroActivityFuture.class);
            i.putExtra("GAME_ID",g.id);
            
            i.putExtra("PAD_COUNT",pads);
            i.putExtra("PAD_IDS",padIds);
            i.putExtra("PIXEL_CORE",g.core);
            int sharing=GameKeys.sharing(pref,g.id);
            i.putExtra("SHARE_MENU",sharing>0);
            i.putExtra("SHARE_SHOULDERS",sharing==2);
            i.putExtra("PAD_RESUME",resume==QuickStates.REASSIGN);
            i.putExtra("GAME_TITLE",g.title);
            if(GameKeys.custom(bindings))i.putExtra("XBOX_HINT","本游戏独立按键");
            else if(layout.menuHint!=null)i.putExtra("XBOX_HINT",layout.menuHint);
            i.putExtra("ROM",rom.getAbsolutePath());
            i.putExtra("LIBRETRO",core.getAbsolutePath());
            i.putExtra("CONFIGFILE",cfg.getAbsolutePath());
            
            launchAt=SystemClock.elapsedRealtime();
            startActivityForResult(i,PLAY_GAME);
            pref.edit().putString("playing",g.id).apply();
            history.remove(g.id);history.add(0,g.id);if(history.size()>60)history.remove(history.size()-1);save("history",history);
        }catch(Exception e){Log.e(TAG,"Launch",e);if(!library.complete()){loaded=false;askImport("请检查游戏库是否完整");}else notice(resume>=0?"进度读取失败，原存档已保留":"游戏启动失败，请检查安装包");}
    }
    void lookup(){
        if(!ready)return;
        popup(new SearchPanel(this));
    }
    List<Game> findGames(String q){
        ArrayList<Game> out=new ArrayList<>();
        for(Game g:all)if(g.keywords.contains(q))out.add(g);
        return out;
    }
    void showResults(String q,List<Game> games,int pos){
        Page page=new Page(LIST,q.isEmpty()?"全部游戏":"搜索  /  "+q,pos);
        page.items=games;enter(page);
    }
    private final HashMap<Character,Character> initials=new HashMap<>();
    String abbr(String s){
        StringBuilder b=new StringBuilder();
        final int[] ranges={1601,1637,1833,2078,2274,2302,2433,2594,2787,3106,3212,3472,3635,3722,3730,3858,4027,4086,4390,4558,4684,4925,5249};
        for(int j=0;j<s.length();j++){
            char c=s.charAt(j);
            if(c<128){if(Character.isLetterOrDigit(c))b.append(Character.toLowerCase(c));continue;}
            Character val=initials.get(c);
            if(val==null){
                val=' ';
                try{byte[] bytes=String.valueOf(c).getBytes("GB2312");
                    if(bytes.length==2){int m=((bytes[0]&255)-160)*100+(bytes[1]&255)-160;
                        if(m<5590)for(int k=ranges.length-1;k>=0;k--)if(m>=ranges[k]){val="abcdefghjklmnopqrstwxyz".charAt(k);break;}}}catch(Exception ignored){}
                initials.put(c,val);
            }
            if(val!=' ')b.append(val);
        }return b.toString();
    }
    void show(String title,List<Game> items){Page p=new Page(LIST,title,0);p.items=items;enter(p);}
    void showIds(String title,List<String> ids){ArrayList<Game> items=new ArrayList<>();for(String id:ids)if(index.containsKey(id))items.add(index.get(id));show(title,items);}
    void favorite(){
        Page p=cur();if(p.kind!=LIST||p.items.isEmpty())return;
        Game g=p.items.get(p.pos);boolean on=!stars.remove(g.id);
        if(on)stars.add(0,g.id);save("star",stars);
        if(p.title.equals("收藏")&&!on){p.items.remove(p.pos);p.pos=Math.max(0,Math.min(p.pos,p.items.size()-1));}
        notice(on?"已收藏  ·  "+g.title:"已取消收藏");redraw();
    }
    void open(Shelf s){
        LinkedHashMap<String,Shelf> folders=new LinkedHashMap<>();
        for(Game g:s.items)if(!g.tag.isEmpty()){
            if(!folders.containsKey(g.tag))folders.put(g.tag,new Shelf(g.tag,s.icon));
            folders.get(g.tag).items.add(g);
        }
        if(lane==1 && s.items.size()>12 && folders.size()>=2){
            Page p=new Page(FOLDERS,s.name,0);p.folders=new ArrayList<>();
            Shelf every=new Shelf("全部游戏",s.icon);every.items=s.items;p.folders.add(every);p.folders.addAll(folders.values());enter(p);
        }else show(s.name,s.items);
    }
    void activate(){
        Page p=cur();
        switch(p.kind){
        case HOME:
            if(!toolbar){open(selected());break;}
            if(p.pos==6)lookup();
            else if(p.pos==0)showIds("收藏",stars);
            else if(p.pos==1||p.pos==2){lane=p.pos;toolbar=false;redraw();}
            else if(p.pos==3)showIds("最近游玩",history);
            else if(p.pos==4)showIds("我的存档",progressIds);
            else {previewFill=fill;previewLetters=xboxLetters;enter(new Page(SETTINGS,"设置  /  画面与手柄",screenMode));}
            break;
        case SYSTEM:if(!p.folders.isEmpty())open(p.folders.get(p.pos));break;
        case FOLDERS:Shelf f=p.folders.get(p.pos);show(p.title+"  /  "+f.name,f.items);break;
        case LIST:if(!p.items.isEmpty())details(p.items.get(p.pos));break;
        case SETTINGS:
            if(p.pos<MODE_NAME.length){
                screenMode=p.pos;
                if(screenMode==MAX_HEIGHT)fill=previewFill;
                pref.edit().putInt("screenMode",screenMode).putInt("widthChoice",fill).apply();
                notice("已选"+MODE_NAME[screenMode]+(screenMode==MAX_HEIGHT?" · "+WIDTH_NAME[fill]:"")+"，下次启动游戏时生效");
            }
            if(p.pos==MODE_NAME.length){
                xboxLetters=previewLetters;
                pref.edit().putBoolean(PadLayout.PREFERENCE,xboxLetters).apply();
                notice(xboxLetters?"已选 Xbox 字母对应，下次进入游戏时生效":"已选 RetroArch 标准位置，下次进入游戏时生效");
            }
            if(p.pos==MODE_NAME.length+1)popup(new PadPanel(this));
            if(p.pos==MODE_NAME.length+2)askImport("");
            if(p.pos==MODE_NAME.length+3)resetHome();
        }
    }
    void navigate(int direction){
        Page p=cur();
        if(p.kind==HOME){
            if(direction==19){if(!toolbar)p.pos=lane;toolbar=true;}
            else if(direction==20){
                if(toolbar&&p.pos!=1&&p.pos!=2){activate();return;}
                toolbar=false;p.pos=lane;
            }else if(direction==102||direction==103||direction==92||direction==93){
                toolbar=true;
                p.pos=(p.pos+(direction==102||direction==92?-1:1)+NAV.length)%NAV.length;
                if(p.pos==1||p.pos==2)lane=p.pos;
            }else if(direction==21||direction==22){
                int step=direction==21?-1:1;
                if(toolbar){
                    p.pos=(p.pos+step+NAV.length)%NAV.length;
                    if(p.pos==1||p.pos==2)lane=p.pos;
                }else{
                    int n=currentLane().size(),k=(position()+step+n)%n;
                    if(lane==2)collectionIndex=k;else platformIndex=k;
                }
            }
        }else{
            int n=p.kind==SETTINGS?MODE_NAME.length+4:p.kind==LIST?p.items.size():p.folders.size();
            if(n==0)return;
            int step=(direction==19||direction==21||direction==102||direction==92)?-1:1;
            boolean bumper=direction==102||direction==103||direction==92||direction==93;
            if(p.kind==SYSTEM){
                int delta=bumper?10:(direction==19||direction==20)?5:1;
                if(delta==1)p.pos=(p.pos+n+step)%n;
                else p.pos=Math.max(0,Math.min(n-1,p.pos+delta*step));
            }else{
                boolean vert=direction==19||direction==20;
                if(p.kind==SETTINGS&&p.pos==MODE_NAME.length){
                    if(direction==21||direction==22){previewLetters=!previewLetters;redraw();return;}
                    previewLetters=xboxLetters;
                }
                int delta=vert?1:(bumper?72:9);
                if(p.kind==SETTINGS&&p.pos==MAX_HEIGHT&&(direction==21||direction==22)){
                    previewFill=(previewFill+WIDTH_NAME.length+step)%WIDTH_NAME.length;redraw();return;
                }
                if(p.kind==SETTINGS&&!vert){if(p.pos<MODE_NAME.length)p.pos=(p.pos+MODE_NAME.length+step)%MODE_NAME.length;redraw();return;}
                if(vert)p.pos=(p.pos+n+step)%n;
                else p.pos=Math.max(0,Math.min(n-1,p.pos+step*delta));
            }
        }
        redraw();
    }
    private int pendingLaunch=-1;
    @Override public boolean onKeyUp(int k,KeyEvent e){
        if(pendingLaunch==k){
            pendingLaunch=-1;
            if(!e.isCanceled()&&ready&&hasWindowFocus()&&cur().kind==LIST){
                if(k==108&&!cur().items.isEmpty())launch(cur().items.get(cur().pos));else activate();
            }
            return true;
        }
        return super.onKeyUp(k,e);
    }
    @Override public boolean onKeyDown(int k,KeyEvent e){
        if(e.getRepeatCount()==0)pendingLaunch=-1;
        if(k==4||k==97||k==111){if(e.getRepeatCount()==0)back();return true;}
        if(!ready)return true;
        if(!loaded){if(e.getRepeatCount()==0&&(k==23||k==66||k==96||k==160))askImport("");return true;}
        if(k==20&&!toolbar&&cur().kind==HOME&&!history.isEmpty()){if(e.getRepeatCount()==0)showIds("最近游玩",history);return true;}
        if((k>=19&&k<=22)||k==102||k==103||k==92||k==93){
            if(e.getRepeatCount()==0||e.getRepeatCount()%2==1)navigate(k);return true;
        }
        if(e.getRepeatCount()>0)return true;
        if(k==23||k==66||k==96||k==160||k==108){
            boolean pad=e.isFromSource(InputDevice.SOURCE_GAMEPAD)||e.isFromSource(InputDevice.SOURCE_JOYSTICK);
            remoteLaunch=!pad && (k==23||k==66||k==160) && isXiaomi(e);
            // Finish the selection in this window so the release cannot
            // register a phantom first controller in the native activity.
            if(cur().kind==LIST){pendingLaunch=k;return true;}
            activate();return true;
        }
        if(k==99||k==82||k==109||k==183){if(cur().kind==HOME)showIds("收藏",stars);else favorite();return true;}
        if(k==100||k==84||k==184){lookup();return true;}
        return super.onKeyDown(k,e);
    }
    @Override public boolean onGenericMotionEvent(MotionEvent e){
        if(ready&&loaded&&e.isFromSource(InputDevice.SOURCE_JOYSTICK)&&e.getAction()==MotionEvent.ACTION_MOVE){
            float x=e.getAxisValue(MotionEvent.AXIS_HAT_X),y=e.getAxisValue(MotionEvent.AXIS_HAT_Y);
            if(x==0&&y==0){x=e.getAxisValue(MotionEvent.AXIS_X);y=e.getAxisValue(MotionEvent.AXIS_Y);}
            if(Math.max(Math.abs(x),Math.abs(y))<.58){axisTime=0;return true;}
            long t=SystemClock.elapsedRealtime();
            if(t>axisTime){navigate(Math.abs(x)>Math.abs(y)?(x<0?21:22):(y<0?19:20));axisTime=t+(axisTime==0?330:145);}
            return true;
        }return super.onGenericMotionEvent(e);
    }
    Bitmap art(Game g){return picture("ic-"+g.artCode);}
    private Bitmap lastFrame(Game game){
        Long stamp=saved.get(game.id);
        if(stamp==null||!visible||worker.isShutdown())return null;
        String key="frame-"+game.id+"-"+stamp;
        Bitmap cached=icons.get(key);
        if(cached!=null||badArt.contains(key)||!loadingArt.add(key))return cached;
        int epoch=artEpoch;
        worker.execute(()->{
            if(epoch!=artEpoch)return;
            QuickStates states=states(game);int n=states.latest();
            Bitmap frame=n<0?null:StatePanel.preview(states.image(n).getAbsolutePath());
            ui.post(()->{
                if(epoch!=artEpoch||!visible||isDestroyed())return;
                loadingArt.remove(key);
                if(frame!=null)icons.put(key,frame);else badArt.add(key);
                redraw();
            });
        });
        return null;
    }
    final class Stage extends View{
        final Paint ink=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG|Paint.SUBPIXEL_TEXT_FLAG);
        final Typeface normal=Typeface.create("sans-serif",0),bold=Typeface.create("sans-serif-medium",0);
        final Typeface logo=Typeface.create("sans-serif-black",Typeface.ITALIC);
        final Shader bg=new RadialGradient(626,306,737,new int[]{0xff167971,0xff10535e,0xff102f47,0xff101e39},new float[]{0,.40f,.77f,1},Shader.TileMode.CLAMP);
        Canvas c;
        Stage(Context context){super(context);setFocusable(true);setFocusableInTouchMode(true);}
        void paint(int color){ink.setColor(color);ink.setStyle(Paint.Style.FILL);ink.setShader(null);}
        void rect(float x,float y,float w,float h,float r,int color){
            paint(color);c.drawRoundRect(x,y,x+w,y+h,r,r,ink);
        }
        void edge(float x,float y,float w,float h,float r,int color,float line){
            paint(color);ink.setStrokeWidth(line);ink.setStyle(Paint.Style.STROKE);c.drawRoundRect(x,y,x+w,y+h,r,r,ink);
        }
        void line(float x,float y,float end,float bottom,int color,float thickness){
            paint(color);ink.setStrokeWidth(thickness);ink.setStrokeCap(Paint.Cap.ROUND);c.drawLine(x,y,end,bottom,ink);
        }
        void label(String value,float x,float y,float size,int color,int align,float max){
            paint(color);ink.setTextSize(size);ink.setTypeface(size>=22?bold:normal);
            ink.setTextAlign(align==1?Paint.Align.CENTER:align==2?Paint.Align.RIGHT:Paint.Align.LEFT);
            if(max>0&&ink.measureText(value)>max){
                int n=ink.breakText(value,true,Math.max(1,max-ink.measureText("…")),null);value=value.substring(0,n)+"…";
            }
            c.drawText(value,x,y,ink);
        }
        void text(String value,float x,float y,float size,int color){label(value,x,y,size,color,0,0);}
        void mid(String value,float x,float y,float size,int color,float max){label(value,x,y,size,color,1,max);}
        void drawImage(Bitmap src,float x,float y,float w,float h,int alpha){
            if(src==null)return;
            float k=Math.min(w/src.getWidth(),h/src.getHeight());
            float a=src.getWidth()*k/2,b=src.getHeight()*k/2;
            paint(WHITE);ink.setAlpha(alpha);c.drawBitmap(src,null,new RectF(x-a,y-b,x+a,y+b),ink);
        }
        void panel(float x,float y,float w,float h,float r,boolean focus){
            if(focus)rect(x-5,y-5,w+10,h+10,r+4,0x1631ffeb);
            paint(WHITE);ink.setShader(new LinearGradient(x,y,x,y+h,focus?0xc910b6ae:0x28d3fafa,focus?0x9907818a:0x18c7f1f6,Shader.TileMode.CLAMP));
            c.drawRoundRect(x,y,x+w,y+h,r,r,ink);
            edge(x,y,w,h,r,focus?AQUA:0x32d8f9ff,focus?3:1);
        }
        void header(Page p){
            {
                rect(55,38,36,25,5,AQUA);rect(59,42,28,17,3,INK);
                rect(65,46,4,5,0,0xffffd271);rect(77,46,4,5,0,0xffffd271);
                rect(70,53,6,2,0,WHITE);rect(64,65,18,3,1,AQUA);
                label("像素客厅",101,64,29,WHITE,0,130);
            }
            if(p.kind!=HOME){
                line(236,40,236,65,0x66c9ecf3,1.3f);
                label(p.title,261,63,24,WHITE,0,651);
            }
            if(ready){
                String count=p.kind==HOME?(loaded?String.format(Locale.US,"%,d",all.size())+" 款经典":"待导入"):p.kind==SETTINGS?"像素客厅  5.4":p.kind==SYSTEM?"第 "+(1+p.pos/10)+" / "+(1+(Math.max(0,p.folders.size()-1))/10)+" 页":p.kind==LIST&&!p.items.isEmpty()?(p.pos+1)+" / "+p.items.size():p.kind==FOLDERS?(p.pos+1)+" / "+p.folders.size():"";
                label(count,1100,61,20,0xffc5e1e9,2,193);
            }
            line(1126,40,1126,63,0x55c9ecf3,1.3f);
            label(clock.format(new Date()),1224,62,25,WHITE,2,95);
        }
        final Shader shade=new LinearGradient(0,0,0,720,new int[]{0xe608152a,0x610b2742,0x81102e45,0xf3061427},new float[]{0,.40f,.61f,1},Shader.TileMode.CLAMP);
        void backdrop(){
            Bitmap image=picture("wide-"+selected().poster);
            drawImage(image,640,360,1280,720,214);
            paint(WHITE);ink.setShader(shade);c.drawRect(0,0,1280,720,ink);
        }
        void cover(Shelf shelf,float x,float y,float size,boolean active,int alpha){
            Bitmap image=picture("poster-"+shelf.poster);
            float left=x-size/2,top=y-size/2,r=16;
            rect(left-4,top+6,size+8,size+8,20,0x45000611);
            if(active){
                rect(left-9,top-9,size+18,size+18,23,0x4243f5de);
                edge(left-5,top-5,size+10,size+10,20,AQUA,4);
            }
            rect(left,top,size,size,r,0xff0e1b2b);
            c.save();
            android.graphics.Path clip=new android.graphics.Path();
            clip.addRoundRect(left,top,left+size,top+size,r,r,android.graphics.Path.Direction.CW);
            c.clipPath(clip);
            drawImage(image,x,y,size,size,alpha);
            c.restore();
            edge(left,top,size,size,r,active?0x68ffffff:0x44c5ddec,1.2f);
        }
        void disk(float x,float y,int color){
            edge(x,y,24,24,3,color,2.4f);rect(x+6,y,12,9,1,color);
            edge(x+5,y+14,14,10,1,color,2);
        }
        void tabPreview(int tab){
            List<String> ids=tab==0?stars:tab==3?history:tab==4?progressIds:null;
            String title=tab==0?"我的收藏":tab==3?"最近游玩":tab==4?"我的存档":tab==5?"画面与手柄":"搜索游戏";
            String detail=tab==5?MODE_NAME[screenMode]+(screenMode==MAX_HEIGHT?"  ·  "+WIDTH_NAME[fill]:"")
                :tab==6?"用游戏名、拼音首字母或平台查找":"";
            rect(185,204,910,362,27,0xe107192f);edge(185,204,910,362,27,0x523c9aae,1.5f);
            rect(215,234,330,302,18,0x9213304b);
            Game game=null;
            if(ids!=null){
                if(!ids.isEmpty()){
                    game=index.get(ids.get(0));
                    Bitmap frame=tab==4?lastFrame(game):null;
                    if(frame!=null)drawImage(frame,380,385,306,274,255);
                    else preview(game,380,385,306,274);
                    detail=tab==4?"最近保存    "+new SimpleDateFormat("MM/dd  HH:mm",Locale.ROOT).format(new Date(saved.get(game.id))):
                        tab==3?"上次游玩":"最近收藏";
                }else detail=tab==4?"长按返回或 ≡，选择即时存档":tab==3?"玩过的游戏会显示在这里":"在列表中按 X 或菜单键收藏";
            }
            if(game==null){
                c.save();c.translate(380,385);c.scale(3.8f,3.8f);
                if(tab==6){edge(-19,-19,30,30,15,AQUA,3);line(7,7,21,21,AQUA,3.6f);}
                else if(tab==4)disk(-12,-12,AQUA);
                else drawImage(picture("nav-"+ART[tab==5?4:tab]),0,0,57,57,245);
                c.restore();
            }
            label(title,593,301,37,WHITE,0,305);
            if(ids!=null)label(ids.size()+" 款",1042,298,22,AQUA,2,127);
            label(detail,594,366,21,SOFT,0,466);
            label(game!=null?game.title:ids!=null?"还没有记录":tab==5?
                (xboxLetters?"Xbox 字母对应":"RetroArch 标准位置"):"支持中文名称、首字母和平台代码",594,410,24,WHITE,0,464);
            rect(593,458,204,49,13,0x283ff3d9);
            mid(tab==5?"打开设置   ›":tab==6?"开始搜索   ›":"查看列表   ›",695,490,21,AQUA,188);
        }
        void home(Page p){
            float w=134;
            rect(154,83,972,62,31,0x9205192e);
            edge(154,83,972,62,31,0x33d5f9ff,1);
            for(int i=0;i<NAV.length;i++){
                float x=238+i*w;
                boolean on=p.pos==i,focusing=toolbar&&on;
                if(on){
                    rect(x-64,89,128,50,25,focusing?AQUA:0x3555f7d8);
                    if(!focusing)edge(x-64,89,128,50,25,0xb843f5de,1.6f);
                }
                int color=focusing?INK:on?AQUA:0xffd2e3f1;
                if(i==4)disk(x-40,102,color);
                else if(i<6){
                    Bitmap icon=picture("nav-"+ART[i==5?4:i]);
                    paint(WHITE);
                    if(focusing)ink.setColorFilter(new PorterDuffColorFilter(INK,PorterDuff.Mode.SRC_IN));
                    if(icon!=null)c.drawBitmap(icon,null,new RectF(x-48,94,x-8,134),ink);
                    ink.setColorFilter(null);
                }else{
                    edge(x-39,102,18,18,9,color,2.4f);line(x-24,117,x-17,124,color,2.4f);
                }
                mid(NAV[i],x+21,122,21,color,80);
            }
            if(toolbar&&p.pos!=1&&p.pos!=2){tabPreview(p.pos);return;}
            List<Shelf> shelves=currentLane();int n=shelves.size(),at=position();
            for(int offset=-2;offset<=2;offset++){
                if(offset < -(n/2)||offset>(n-1)/2)continue;
                int i=(at+offset+n)%n,d=Math.abs(offset);
                float size=d==0?330:d==1?244:168;
                float x=640+Math.signum(offset)*(d==1?321:d==2?551:0),y=345;
                Shelf shelf=shelves.get(i);
                cover(shelf,x,y,size,offset==0&&!toolbar,toolbar?(d==0?218:148):d==0?255:d==1?216:144);
                if(d>0)mid(shelf.name,x,y+size/2+40,d==1?23:19,d==1?0xffe2edf4:0xffc2d3dd,size);
            }
            Shelf s=shelves.get(at);
            mid(s.name,640,566,32,WHITE,525);
            mid((lane==2?"系列精选":"游戏平台")+"   ·   "+s.items.size()+" 款游戏",640,599,18,0xffbcd5e5,450);
            for(int i=0;i<n;i++){
                float x=640+17*(i-(n-1)/2f);
                rect(x-(i==at?6:3),615,i==at?12:6,5,2.5f,i==at?AQUA:0x66c2d5e6);
            }
        }
        void grid(Page p){
            int base=p.pos/10*10;
            for(int i=0;i<10&&i+base<p.folders.size();i++){
                Shelf shelf=p.folders.get(i+base);
                float x=68+(i%5)*232,y=111+(i/5)*261;
                boolean selected=i+base==p.pos;
                panel(x,y,216,237,17,selected);
                Game first=shelf.items.get(0);
                Bitmap pic=picture(shelf.icon);
                if(p.folders==sets&&first.length>0){
                    Bitmap cover=covers.get(first.offset);if(cover==null&&pending==-1)cover=art(first);
                    if(cover!=null)pic=cover;
                }
                drawImage(pic,x+108,y+86,169,132,selected?255:224);
                mid(shelf.name,x+108,y+184,23,WHITE,202);
                mid(shelf.items.size()+" 款",x+108,y+214,17,selected?WHITE:SOFT,200);
            }
        }
        void preview(Game g,float x,float y,float w,float h){
            Bitmap pic=art(g);
            if(pic!=null){ drawImage(pic,x,y,w,h,255);return;}
            for(Shelf s:systems)if(s.name.equals(g.sys)){drawImage(picture(s.icon),x,y,240,158,225);return;}
        }
        void list(Page p){
            boolean folders=p.kind==FOLDERS;
            int n=folders?p.folders.size():p.items.size();
            if(n==0&&p.title.equals("我的存档")){
                disk(628,249,AQUA);mid("还没有即时存档",640,340,34,WHITE,880);
                mid("游戏中长按返回或手柄 ≡，选择「即时存档 / 读档」或「保存并退出」。",640,399,22,SOFT,990);
                return;
            }
            if(n==0){mid("这里还没有游戏",640,335,34,WHITE,960);mid("在游戏列表中按 X 或遥控器菜单键即可收藏",640,394,22,SOFT,990);return;}
            int start=p.pos/9*9;
            rect(54,106,655,510,17,0x30031c2b);
            for(int i=start;i<Math.min(n,start+9);i++){
                boolean selected=i==p.pos;
                float y=115+(i-start)*55;
                if(selected)panel(64,y,635,51,10,true);
                String title=folders?p.folders.get(i).name:p.items.get(i).title;
                boolean progress=!folders&&saved.containsKey(p.items.get(i).id);
                label(title,85,y+34,23,selected?WHITE:0xffd2e6ee,0,folders?494:progress?505:544);
                if(progress)disk(606,y+13,selected?WHITE:AQUA);
                if(folders)label(p.folders.get(i).items.size()+"  ›",672,y+34,21,selected?WHITE:SOFT,2,88);
                else if(stars.contains(p.items.get(i).id))mid("★",665,y+34,23,0xffffdb69,44);
            }
            if(n>9){float h=Math.max(17,490f*9/n);rect(717,116,4,490,2,0x28ffffff);rect(717,116+(490-h)*p.pos/(n-1),4,h,2,AQUA);}
            rect(740,106,486,510,17,0x45041a2e);edge(740,106,486,510,17,0x28b7f9ff,1);
            Game g=folders?p.folders.get(p.pos).items.get(0):p.items.get(p.pos);
            Bitmap progressFrame=p.title.equals("我的存档")?lastFrame(g):null;
            if(progressFrame!=null)drawImage(progressFrame,983,306,452,376,255);
            else preview(g,983,306,452,376);
            String title=folders?p.folders.get(p.pos).name:g.title;
            ink.setTextSize(26);ink.setTypeface(bold);
            if(ink.measureText(title)>446){
                ink.setTextSize(20);ink.setTypeface(normal);
                int end=ink.breakText(title,true,447,null);
                mid(title.substring(0,end),983,517,20,WHITE,450);
                mid(title.substring(end),983,545,20,WHITE,450);
            }else mid(title,983,541,26,WHITE,451);
            String desc=folders?p.folders.get(p.pos).items.size()+" 款游戏":g.core.equals("fbneo")?"街机    ·    Select 投币    /    Start 开始":g.sys+(g.tag.isEmpty()?"":"   ·   "+g.tag);
            if(!folders&&saved.containsKey(g.id)){
                String when=new SimpleDateFormat("MM/dd  HH:mm",Locale.ROOT).format(new Date(saved.get(g.id)));
                mid(g.sys+"   ·   可继续    "+when,983,582,19,AQUA,447);
            }else mid(desc,983,582,19,SOFT,447);
        }


        void faceKeys(float x,float y,String letters,boolean physical){
            int[] colors={0xff85e084,0xffff897f,0xff74baff,0xffffcf66};
            for(int i=0;i<4;i++){
                float cx=x+(i==1?62:i==2?-62:0),cy=y+(i==0?62:i==3?-62:0);
                int color=physical?colors[i]:AQUA;
                rect(cx-29,cy-29,58,58,29,physical?0xff192f46:0xff143847);
                edge(cx-29,cy-29,58,58,29,color,2.3f);
                mid(letters.substring(i,i+1),cx,cy+10,28,color,40);
            }
        }
        void layoutPreview(){
            text(previewLetters?"按手柄字母":"RetroArch 标准位置",590,151,25,WHITE);
            label(previewLetters==xboxLetters?"当前使用":"按 OK / A 应用",1194,149,18,AQUA,2,210);
            line(590,174,1195,174,0x3bbcdce6,1);
            mid("Xbox 手柄",735,217,21,SOFT,275);
            mid("游戏按键",1051,217,21,SOFT,275);
            faceKeys(735,333,"ABXY",true);
            faceKeys(1051,333,previewLetters?"ABXY":"BAYX",false);
            line(867,333,912,333,AQUA,3);
            line(900,321,912,333,AQUA,3);line(900,345,912,333,AQUA,3);
            mid(previewLetters?"游戏提示 A，按 Xbox A":"游戏提示 A，按 Xbox B",893,473,24,WHITE,605);
            line(590,497,1195,497,0x3bbcdce6,1);
            label("字母模式适用于已适配的 Xbox 蓝牙手柄和任天堂游戏。",590,539,20,SOFT,0,608);
            label("菜单始终用 A 确认、B 返回。改动在下次启动游戏时生效。",590,579,19,SOFT,0,611);
        }
        void settings(Page p){
            int at=p.pos<MODE_NAME.length?p.pos:screenMode;
            for(int i=0;i<MODE_NAME.length;i++){
                float y=100+i*43;
                boolean focus=p.pos==i,chosen=screenMode==i;
                panel(55,y,474,40,11,focus);
                edge(78,y+12,19,19,10,chosen?AQUA:0x7999bdc9,2);
                if(chosen)rect(82.5f,y+16.5f,10,10,5,AQUA);
                text(MODE_NAME[i],118,y+30,22,focus||chosen?WHITE:0xffc5dce5);
                label(i==MAX_HEIGHT?"‹   "+WIDTH_NAME[previewFill]+"   ›":MODE_BRIEF[i],506,y+29,18,focus?WHITE:SOFT,2,212);
            }
            line(57,446,526,446,0x3bbcdce6,1);
            for(int i=MODE_NAME.length;i<MODE_NAME.length+4;i++){
                int action=i-MODE_NAME.length;
                float y=452+43*action;
                if(p.pos==i)panel(55,y,474,40,11,true);
                text(action==0?"Xbox 按键":action==1?"手柄管理":action==2?"导入游戏资源":"回到海报页",81,y+28,21,p.pos==i?WHITE:0xffcce1ea);
                if(action==0)label(previewLetters?"‹   字母对应   ›":"‹   标准位置   ›",506,y+27,19,p.pos==i?WHITE:AQUA,2,235);
                else label("›",506,y+29,26,p.pos==i?WHITE:SOFT,2,40);
            }
            rect(560,106,665,506,20,0x5203192c);
            edge(560,106,665,506,20,0x37b1e1ef,1);
            if(p.pos==MODE_NAME.length){layoutPreview();return;}
            if(p.pos==MODE_NAME.length+1){
                text("手柄管理",590,151,26,WHITE);
                label("OK / A  打开",1194,149,18,AQUA,2,210);
                line(590,174,1195,174,0x3bbcdce6,1);
                String[] names={"连接与玩家顺序","摇杆校准与按键映射","游戏内输入诊断"};
                String[] hints={"自动识别手柄，或选定优先控制玩家一的型号。",
                    "测试摇杆和按键，调整死区、方向与按键位置。",
                    "游戏中长按返回或 ≡，松开后选择「输入诊断」。"};
                for(int i=0;i<3;i++){
                    float y=201+113*i;
                    rect(589,y,607,99,13,0x7f14374e);
                    text(names[i],610,y+36,22,WHITE);
                    label(hints[i],610,y+73,19,SOFT,0,565);
                }
                label("设置保存在盒子本地，重新进入游戏后生效。",590,583,19,AQUA,0,609);
                return;
            }
            boolean enhanced=at==MAX_HEIGHT;
            text(MODE_NAME[at]+(enhanced?"  ·  "+WIDTH_NAME[previewFill]:""),590,150,25,WHITE);
            label(at==screenMode&&(!enhanced||previewFill==fill)?"当前使用":"按 OK / A 应用",1194,149,18,AQUA,2,215);
            rect(589,170,607,341,7,0xff000000);
            drawImage(picture(enhanced?"height-"+previewFill:"view-"+at),892.5f,340.5f,606,341,255);
            label(enhanced?WIDTH_HELP[previewFill]:MODE_TEXT[at],590,551,enhanced?19:21,WHITE,0,609);
            label(enhanced?"左右调整宽度，按 OK 保存，重新启动游戏后生效。":"先在快捷菜单关闭游戏，重新打开后生效。",590,585,18,SOFT,0,608);
        }
        float key(String name,String act,float x){
            float w=Math.max(30,12+name.length()*12);
            rect(x,651,w,30,15,0xc8062035);
            edge(x,651,w,30,15,0x55c2f8ff,1);
            mid(name,x+w/2,673,19,AQUA,w-3);
            text(act,x+w+10,673,19,WHITE);
            return x+w+10+ink.measureText(act)+31;
        }
        void footer(Page p){
            line(55,632,1224,632,0x27bcdce6,1);
            float x=key("OK / A",p.kind==LIST?"游戏详情":p.kind==SETTINGS&&p.pos<=MODE_NAME.length?"应用":"确定",55);
            x=key("返回 / B",p.kind==HOME&&!toolbar?"退出":"返回",x);
            if(p.kind==LIST||p.kind==HOME)x=key("X","收藏",x);
            key("Y","搜索",x);
            String help=p.kind==HOME?(toolbar?"LB / RB  切换栏目     ↓  进入栏目":"↑  菜单     ↓  最近     LB / RB  切换栏目"):p.kind==SYSTEM?"方向键选择     LB / RB  翻页":p.kind==FOLDERS?"← →  翻页":"方向键预览    OK / A  选择模式";
            if(p.kind==LIST)help="≡  快速启动      ← →  翻页      LB / RB  快翻";
            if(p.kind==SETTINGS&&p.pos==MODE_NAME.length)help="← →  预览布局     OK / A  保存";
            if(p.kind==SETTINGS&&p.pos==MODE_NAME.length+1)help="OK / A  打开手柄管理";
            label(help,1223,673,19,SOFT,2,518);
        }
        @Override protected void onDraw(Canvas canvas){
            c=canvas;
            c.save();float fit=Math.min(getWidth()/1280f,getHeight()/720f);
            c.translate((getWidth()-1280*fit)/2,(getHeight()-720*fit)/2);c.scale(fit,fit);
            paint(WHITE);ink.setShader(bg);c.drawRect(0,0,1280,720,ink);
            Page p=cur();if(ready&&loaded&&p.kind==HOME)backdrop();header(p);
            if(importing){
                mid("正在导入游戏库",640,293,34,WHITE,900);
                mid("校验文件   "+done+"  /  "+total,640,346,22,SOFT,900);
                rect(340,386,600,12,6,0x553c7188);
                if(done>0)rect(340,386,600f*done/total,12,6,AQUA);
                mid("请稍候，完成后将自动进入首页",640,458,19,SOFT,950);
            }else if(ready&&!loaded){mid("Pixel Lounge",640,286,50,AQUA,800);mid("从本地 ZIP 导入你自己的游戏",640,369,27,WHITE,880);mid("按 OK / A 导入     ·     返回退出",640,440,21,SOFT,900);}else if(!ready)mid(problem.isEmpty()?"正在准备游戏引擎…":problem,640,369,26,WHITE,1100);
            else {
                switch(p.kind){
                    case HOME:home(p);break;
                    case SYSTEM:grid(p);break;
                    case LIST:case FOLDERS:list(p);break;
                    case SETTINGS:settings(p);break;
                }
                footer(p);
                if(messageEnd>SystemClock.elapsedRealtime()){
                    rect(368,628,544,62,31,0xfa091c33);edge(368,628,544,62,31,0xaa3ce1d0,1);
                    mid(message,640,667,22,WHITE,495);
                }
            }
            c.restore();c=null;
        }
        final Runnable ticker=new Runnable(){public void run(){invalidate();postDelayed(this,30000);}};
        @Override protected void onAttachedToWindow(){super.onAttachedToWindow();postDelayed(ticker,30000);}
        @Override protected void onDetachedFromWindow(){removeCallbacks(ticker);super.onDetachedFromWindow();}
    }
}

