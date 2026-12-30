/*
 * SPDX-License-Identifier: GPL-3.0-or-later
 * Based on the RetroArch team's v1.22.2 RetroActivityFuture.java and
 * MainMenuActivity.java in pkg/android/phoenix/src/com/retroarch/browser/.
 * Embedded player changes are described in README.md.
 */
package com.retroarch.browser.retroactivity;

import android.content.Intent;
import android.hardware.input.InputManager;
import android.media.AudioManager;
import android.os.Bundle;
import android.util.Log;
import android.view.InputDevice;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;

import java.io.File;
import java.util.Arrays;
import local.brick.player.Engine;
import local.brick.player.PadSettings;
import local.brick.player.PadDiagnostics;
import local.brick.player.QuickStates;
import local.brick.player.StatePanel;

/** Private, same-task game activity in a separate :game process. */
@SuppressWarnings("deprecation")
public final class RetroActivityFuture extends RetroActivityCommon {
    private static volatile int generation;
    private int current;
    private View exitKeys;
    private GameMenuDialog exitDialog;
    private StatePanel progressPanel;
    private PadDiagnostics diagnostics;
    private static native int[] pixelInputSnapshot();
    private QuickStates progress;
    private local.brick.player.PlayTime timer;
    private boolean resumed;
    private boolean processing,saveOnExit;
    private int pendingSlot=-1;
    private boolean pendingSave;
    private int heldKey=-1,heldDevice=-1;
    private long heldSince;
    private final Runnable showGameMenu=this::showGameMenu;
    private boolean closing;
    private final java.util.concurrent.ExecutorService keyboard=
            java.util.concurrent.Executors.newSingleThreadExecutor(r->new Thread(r,"GameKeyboard"));
    private volatile boolean active;
    private int padCount;
    private int[] padIds;
    private volatile int[] plan;
    private String padHint;
    // Called on the native input thread. No Android input enumeration or
    // UI work in the frame loop. The main thread publishes a fresh array.
    public int[] pixelPadPlan(){return plan;}
    private final Runnable checkPads=this::refreshPads;
    private final InputManager.InputDeviceListener pads=new InputManager.InputDeviceListener(){
        @Override public void onInputDeviceAdded(int id){schedulePads();}
        @Override public void onInputDeviceChanged(int id){schedulePads();}
        @Override public void onInputDeviceRemoved(int id){schedulePads();}
    };

    private void schedulePads(){
        exitKeys.removeCallbacks(checkPads);
        exitKeys.postDelayed(checkPads,75);
    }
    private void refreshPads(){
        if(isFinishing()||isDestroyed()||closing)return;
        int[] now=PadSettings.order(this);
        boolean changed=!Arrays.equals(now,padIds);
        padIds=now;
        publishPads();
        if(changed){
            if(active&&resumed&&padIds.length>0)
                android.widget.Toast.makeText(this,padHint,android.widget.Toast.LENGTH_SHORT).show();
        }
    }
    private void publishPads(){
        int[] snapshot=PadSettings.snapshot(this,padIds,getIntent().getBooleanExtra("SHARE_MENU",false),
                getIntent().getBooleanExtra("SHARE_SHOULDERS",false),getIntent().getStringExtra("PIXEL_CORE"));
        if(Arrays.equals(plan,snapshot))return;
        InputDevice one=InputDevice.getDevice(snapshot[0]),two=InputDevice.getDevice(snapshot[1]);
        String p1=padName(one),p2=padName(two);
        padHint=p1!=null&&p2!=null?"玩家一  "+p1+"    ·    玩家二  "+p2:
                padIds.length>1?"已自动分配两只手柄":"已连接的手柄为玩家一";
        if((snapshot[2]&1)!=0)padHint+="    ·    共享菜单键";
        plan=snapshot;
    }
    private String padName(InputDevice d){
        if(d==null||d.getVendorId()!=0x045e)return null;
        return d.getProductId()==0x0b20?"Xbox One":d.getProductId()==0x0b13?"Xbox Series":null;
    }
    private int pendingKey=-1;
    @Override
    public void onCreate(Bundle savedInstanceState) {
        // NativeActivity starts the native thread inside super.onCreate(). Its
        // first getIntent() must see the entire launch request, not just ROM.
        current=++generation;
        Intent launch = getIntent();
        padCount=launch.getIntExtra("PAD_COUNT",0);
        padIds=launch.getIntArrayExtra("PAD_IDS");
        if(padIds==null)padIds=PadSettings.order(this);
        publishPads();
        progress=new QuickStates(getFilesDir(),launch.getStringExtra("GAME_ID"),launch.getStringExtra("ROM"));
        timer=new local.brick.player.PlayTime(getFilesDir(),launch.getStringExtra("GAME_ID"));
        File storage = getExternalFilesDir(null);
        if (storage == null) storage = getFilesDir();
        String appStorage = storage.getAbsolutePath();
        supply(launch, "DATADIR", getApplicationInfo().dataDir);
        supply(launch, "EXTERNAL", appStorage);
        supply(launch, "SDCARD", appStorage);
        // APK is logged by the native frontend. It is NOT an asset extraction
        // request. We never call MainMenuActivity/UserPreferences.updateConfigFile.
        supply(launch, "APK", getApplicationInfo().sourceDir);
        super.onCreate(savedInstanceState);
        setVolumeControlStream(AudioManager.STREAM_MUSIC);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
                | WindowManager.LayoutParams.FLAG_FULLSCREEN);
        // NativeActivity consumes ordinary key events. Observe the pre-IME
        // pass and let both edges go to the core, including short Back = B.
        exitKeys=new View(this){
            @Override public boolean dispatchKeyEventPreIme(KeyEvent e){
                observeExit(e);
                return super.dispatchKeyEventPreIme(e);
            }
        };
        exitKeys.setFocusableInTouchMode(true);
        addContentView(exitKeys,new ViewGroup.LayoutParams(1,1));
        exitKeys.requestFocus();
        getSystemService(InputManager.class).registerInputDeviceListener(pads,null);
        schedulePads();
        if(padCount>1||launch.getBooleanExtra("PAD_RESUME",false)){
            exitKeys.postDelayed(()->{
                if(active&&!isFinishing()&&!isDestroyed())
                    android.widget.Toast.makeText(this,padIds.length>0?padHint:"已重新检测手柄",
                        android.widget.Toast.LENGTH_SHORT).show();
            },850);
        }
        if(launch.getBooleanExtra("PAD_RESUME",false))exitKeys.postDelayed(()->{
            if(resumed&&!isFinishing()&&!isDestroyed()&&!processing&&!closing)progress.clearPads();
        },3500);
        immersive();
    }

    private void observeExit(KeyEvent e){
        int k=e.getKeyCode();
        InputDevice device=e.getDevice();
        boolean remote=device!=null && device.getVendorId()==10007 && device.getProductId()==12985;
        // Native keyboard input already handles arrows and DPAD_CENTER/Enter.
        // Android Back and media keys have no corresponding RetroKey in 1.22.2.
        if(remote&&e.getAction()==KeyEvent.ACTION_UP&&!e.isCanceled()){
            if(k==KeyEvent.KEYCODE_MENU)tap(KeyEvent.KEYCODE_M);
            if(k==KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)tap(KeyEvent.KEYCODE_S);
            if(k==KeyEvent.KEYCODE_MEDIA_REWIND)tap(KeyEvent.KEYCODE_SHIFT_RIGHT);
        }
        if(k!=KeyEvent.KEYCODE_BACK && k!=KeyEvent.KEYCODE_BUTTON_START)return;
        if(k==KeyEvent.KEYCODE_BACK && ((device!=null&&device.supportsSource(InputDevice.SOURCE_JOYSTICK))
                || e.isFromSource(InputDevice.SOURCE_GAMEPAD)
                || e.isFromSource(InputDevice.SOURCE_JOYSTICK)))return;
        if(e.getAction()==KeyEvent.ACTION_DOWN && e.getRepeatCount()==0){
            heldKey=k;heldDevice=e.getDeviceId();heldSince=e.getEventTime();
        }else if(e.getAction()==KeyEvent.ACTION_UP && k==heldKey && heldDevice==e.getDeviceId()){
            heldKey=-1;
            if(!e.isCanceled() && e.getEventTime()-heldSince>=850){
                // Wait for release so that the button cannot stay down or
                // immediately dismiss the new dialog with its trailing UP.
                exitKeys.removeCallbacks(showGameMenu);
                exitKeys.postDelayed(showGameMenu,100);
            }else if(!e.isCanceled() && remote && padCount<2 && k==KeyEvent.KEYCODE_BACK)tap(KeyEvent.KEYCODE_Z);
        }
    }

    private void showGameMenu(){
        if(closing||processing||isFinishing()||isDestroyed()||!hasWindowFocus()||exitDialog!=null)return;
        exitDialog=new GameMenuDialog(this,getIntent().getStringExtra("GAME_TITLE"),Engine.padIds().length,choice->{
            if(choice==GameMenuDialog.EXIT)closing=true;
            else if(choice==GameMenuDialog.SAVE_EXIT){
                saveOnExit=true;pendingSave=true;pendingSlot=QuickStates.EXIT;
            }else if(choice==GameMenuDialog.REASSIGN){
                saveOnExit=true;pendingSave=true;pendingSlot=QuickStates.REASSIGN;
            }else if(choice==GameMenuDialog.DIAGNOSTICS){
                int[] snapshot;
                try{snapshot=pixelInputSnapshot();}
                catch(UnsatisfiedLinkError unsupported){snapshot=null;}
                if(snapshot==null||snapshot.length!=20){snapshot=new int[20];snapshot[0]=snapshot[10]=-1;}
                diagnostics=new PadDiagnostics(this,snapshot);
                diagnostics.setOnDismissListener(dialog->diagnostics=null);
                diagnostics.show();
            }else if(choice==GameMenuDialog.STATES){
                progressPanel=new StatePanel(this,getIntent().getStringExtra("GAME_TITLE"),progress,true,(slot,save)->{
                    pendingSlot=slot;pendingSave=save;
                    if(exitDialog!=null)exitDialog.dismiss();
                });
                progressPanel.setOnDismissListener(dialog->progressPanel=null);
                progressPanel.show();
            }
            else if(choice==GameMenuDialog.START)pendingKey=KeyEvent.KEYCODE_S;
            else if(choice==GameMenuDialog.SELECT)pendingKey=KeyEvent.KEYCODE_SHIFT_RIGHT;
        });
        exitDialog.setOnDismissListener(d->{
            exitDialog=null;
            int key=pendingKey;
            pendingKey=-1;
            if(isDestroyed()||isFinishing())return;
            if(pendingSlot>=0){
                int slot=pendingSlot;pendingSlot=-1;
                boolean exit=saveOnExit,save=pendingSave;saveOnExit=false;
                processing=true;
                exitKeys.postDelayed(()->operate(slot,save,exit),200);
            }else if(closing)exitKeys.postDelayed(this::requestShutdown,220);
            else if(key>=0)exitKeys.postDelayed(()->tap(key),230);
        });
        exitDialog.show();
    }

    private void operate(int slot,boolean save,boolean quit){
        if(!active||isDestroyed()||isFinishing()||keyboard.isShutdown()){processing=false;return;}
        keyboard.execute(()->{
            String problem=null;
            try{
                if(save)progress.beforeSave();else progress.forLoad(slot);
                if(!active)throw new java.io.IOException("游戏已切到后台");
                sendKey(save?KeyEvent.KEYCODE_F2:KeyEvent.KEYCODE_F4);
                boolean image=save&&progress.publish(slot);
                Log.i("PixelLounge","Snapshot "+(save?"saved":"load requested")+" slot="+slot+" thumbnail="+image);
            }catch(Exception error){
                Log.e("PixelLounge","Snapshot failed",error);
                problem=save?"保存失败，当前游戏已保留":"无法读取存档，已保留当前游戏";
            }
            final String message=problem;
            runOnUiThread(()->{
                processing=false;
                if(isDestroyed()||isFinishing())return;
                if(message==null&&quit&&active&&hasWindowFocus()){
                    if(slot==QuickStates.REASSIGN)
                        setResult(RESULT_OK,new Intent().putExtra("REASSIGN_GAME",getIntent().getStringExtra("GAME_ID")));
                    closing=true;requestShutdown();return;
                }
                if(active&&(message!=null||save))android.widget.Toast.makeText(this,
                    message!=null?message:"已保存到"+QuickStates.label(slot),android.widget.Toast.LENGTH_SHORT).show();
            });
        });
    }

    private void requestShutdown(){
        if(isFinishing()||isDestroyed())return;
        if(!hasWindowFocus()){closing=false;return;}
        // Give the core its normal quit hotkey first so it can flush SRAM.
        // Only the foreground game window in our own UID may receive it.
        tap(KeyEvent.KEYCODE_F12);
        exitKeys.postDelayed(()->{
            if(!isFinishing()&&!isDestroyed()){
                Log.w(TAG,"Game quit timed out, finishing activity");
                finish();
            }
        },2200);
    }

    private void sendKey(int keyCode){
        android.app.Instrumentation keys=new android.app.Instrumentation();
        long t=android.os.SystemClock.uptimeMillis();
        keys.sendKeySync(keyEvent(t,KeyEvent.ACTION_DOWN,keyCode));
        android.os.SystemClock.sleep(keyCode==KeyEvent.KEYCODE_F12?140:95);
        keys.sendKeySync(keyEvent(t,KeyEvent.ACTION_UP,keyCode));
    }
    private void tap(int keyCode){
        if(!active||isFinishing()||isDestroyed()||keyboard.isShutdown())return;
        keyboard.execute(()->{
            if(!active)return;
            try {
                sendKey(keyCode);
            } catch(RuntimeException denied){
                Log.w(TAG,"Game keyboard unavailable",denied);
            }
        });
    }
    private static KeyEvent keyEvent(long down,int action,int code){
        return new KeyEvent(down,android.os.SystemClock.uptimeMillis(),action,code,0,0,
            android.view.KeyCharacterMap.VIRTUAL_KEYBOARD,0,0,InputDevice.SOURCE_KEYBOARD);
    }

    @Override public void onPause(){
        resumed=false;
        if(timer!=null)timer.focus(false);
        active=false;
        heldKey=-1;
        if(exitKeys!=null)exitKeys.removeCallbacks(showGameMenu);
        super.onPause();
    }

    @Override
    public void onDestroy() {
        // Only an explicitly finished game may release the private native runtime.
        // Home, sleep and configuration changes keep the session intact.
        final boolean closed = isFinishing() && !isChangingConfigurations();
        getSystemService(InputManager.class).unregisterInputDeviceListener(pads);
        if(exitKeys!=null)exitKeys.removeCallbacks(checkPads);
        active=false;
        keyboard.shutdown();
        if(diagnostics!=null)diagnostics.dismiss();
        if(progressPanel!=null)progressPanel.dismiss();
        if(exitDialog!=null)exitDialog.dismiss();
        boolean gameOnly=closed && android.os.Build.VERSION.SDK_INT >= 28 &&
                (getPackageName()+":game").equals(android.app.Application.getProcessName());
        if(gameOnly){
            // NativeActivity may block joining a paused core on destruction.
            // Never apply this timeout to Home, an unfinished game, or the UI process.
            final int id=current;
            new Thread(()->{
                android.os.SystemClock.sleep(1800);
                if(id==generation)android.os.Process.killProcess(android.os.Process.myPid());
            },"FinishedGameTimeout").start();
        }
        super.onDestroy();
        if (gameOnly) {
            final int id=current;
            android.os.Looper.myQueue().addIdleHandler(()->{
                if (id==generation) android.os.Process.killProcess(android.os.Process.myPid());
                return false;
            });
        }
    }

    private static void supply(Intent intent, String name, String value) {
        if (!intent.hasExtra(name)) intent.putExtra(name, value);
    }

    @Override
    public void onResume() {
        super.onResume();
        resumed=true;
        if(timer!=null)timer.focus(hasWindowFocus());
        setSustainedPerformanceMode(sustainedPerformanceMode);
        immersive();
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        active=hasFocus;
        if(timer!=null)timer.focus(resumed&&hasFocus);
        if (hasFocus) {
            immersive();
            if(exitKeys!=null){exitKeys.requestFocus();schedulePads();}
        } else heldKey=-1;
    }

    private void immersive() {
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_FULLSCREEN
                | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
    }

    public void inputGrabMouse(boolean grab) {
        runOnUiThread(() -> {
            if (isDestroyed() || isFinishing()) return;
            View decor = getWindow().getDecorView();
            try {
                if (grab && decor.hasWindowFocus()) decor.requestPointerCapture();
                else if (decor.hasPointerCapture()) decor.releasePointerCapture();
            } catch (RuntimeException unsupported) {
                Log.w(TAG, "Pointer capture unavailable", unsupported);
            }
        });
    }
}
