// SPDX-License-Identifier: GPL-3.0-or-later
package local.brick.player;

import android.graphics.drawable.GradientDrawable;
import android.view.*;
import android.view.inputmethod.*;
import android.text.*;
import android.util.TypedValue;
import android.widget.*;
import java.util.*;

/** Full game search with D-pad input, plus an optional system IME for Chinese. */
final class SearchPanel extends TVPanel {
    private final Main main;
    private final EditText query;
    private final TextView count,all,erase,first;
    private final TextView[] entries=new TextView[5];
    private List<Main.Game> matches;
    private String key="";
    SearchPanel(Main activity){
        super(activity,1088,"Search");
        main=activity;
        heading("搜索游戏","游戏名  /  拼音首字母  /  平台");
        LinearLayout search=put(body,box(true),-1,64,19);
        query=put(search,new EditText(owner),829,62,0);
        query.setSingleLine(true);query.setTextColor(WHITE);query.setHintTextColor(SOFT);
        query.setTextSize(TypedValue.COMPLEX_UNIT_PX,px(23));query.setHint("输入名称、拼音首字母，或平台代码 FC");
        query.setPadding(px(20),0,px(20),0);
        query.setFilters(new InputFilter[]{new InputFilter.LengthFilter(40)});
        query.setImeOptions(EditorInfo.IME_ACTION_SEARCH|EditorInfo.IME_FLAG_NO_EXTRACT_UI);
        query.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        query.setShowSoftInputOnFocus(false);query.setBackground(pill(DEEP,13));
        query.setOnClickListener(v->ime());
        query.setOnFocusChangeListener((v,on)->{
            GradientDrawable bg=pill(DEEP,13);bg.setStroke(px(2),on?MINT:0xff2b526a);v.setBackground(bg);
        });
        put(search,button("系统输入法",this::ime),171,60,15);
        LinearLayout split=put(body,box(true),-1,-2,22);
        LinearLayout keyboard=put(split,box(false),467,-2,0);
        LinearLayout results=put(split,box(false),515,-2,33);
        String keys="ABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789";
        for(int y=0;y<6;y++){
            LinearLayout line=put(keyboard,box(true),-1,49,y==0?0:8);
            for(int x=0;x<6;x++){
                String ch=keys.substring(y*6+x,y*6+x+1);
                TextView v=put(line,button(ch,()->query.append(ch)),71,49,x==0?0:8);
                if(initial==null)initial=v;
            }
        }
        first=(TextView)initial;
        LinearLayout tools=put(keyboard,box(true),-1,51,10);
        erase=put(tools,button("删除",this::delete),149,51,0);
        put(tools,button("清空",()->query.setText("")),149,51,9);
        put(tools,button("返回",this::dismiss),149,51,9);
        count=put(results,text("",20,MINT,true),-1,36,0);
        for(int i=0;i<entries.length;i++){
            final int pos=i;
            TextView v=put(results,button("",()->choose(pos)),-1,51,8);
            v.setGravity(Gravity.CENTER_VERTICAL);v.setPadding(px(17),0,px(16),0);
            entries[i]=v;
        }
        all=put(results,button("查看全部",()->choose(0)),-1,51,13);
        query.addTextChangedListener(new TextWatcher(){
            public void afterTextChanged(Editable e){update();}
            public void beforeTextChanged(CharSequence s,int i,int c,int a){}
            public void onTextChanged(CharSequence s,int i,int b,int c){}
        });
        query.setOnEditorActionListener((v,a,e)->{
            if(a==EditorInfo.IME_ACTION_SEARCH||a==EditorInfo.IME_ACTION_DONE){
                if(matches.size()>0)choose(0);else first.requestFocus();return true;
            }
            return false;
        });
        getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN|WindowManager.LayoutParams.SOFT_INPUT_ADJUST_PAN);
        update();
    }
    private void ime(){
        query.requestFocus();query.setSelection(query.length());
        query.post(()->owner.getSystemService(InputMethodManager.class).showSoftInput(query,InputMethodManager.SHOW_IMPLICIT));
    }
    private void delete(){
        Editable s=query.getText();if(s.length()>0)s.delete(Character.offsetByCodePoints(s,s.length(),-1),s.length());
    }
    private void update(){
        key=query.getText().toString().trim().toLowerCase(Locale.ROOT);
        matches=main.findGames(key);
        int n=matches.size();
        count.setText(n==0?"没有匹配的游戏，试试短一点的词":(key.isEmpty()?"全部游戏":"匹配结果")+"    ·    "+n+" 款");
        for(int k=0;k<entries.length;k++){
            TextView t=entries[k];
            if(k<n){
                Main.Game g=matches.get(k);
                t.setText(g.sys.split(" ")[0]+"   /   "+g.title);t.setVisibility(View.VISIBLE);
            }else t.setVisibility(View.INVISIBLE);
        }
        all.setText("查看全部 "+n+" 款");all.setVisibility(n>5?View.VISIBLE:View.INVISIBLE);
        if(getCurrentFocus()==null&&isShowing())first.requestFocus();
    }
    private void choose(int pos){
        if(pos<0||pos>=matches.size())return;
        dismiss();
        main.showResults(key,matches,pos);
    }
    @Override public boolean dispatchKeyEvent(KeyEvent e){
        int k=e.getKeyCode();
        if(k==KeyEvent.KEYCODE_BUTTON_X||k==KeyEvent.KEYCODE_DEL||k==KeyEvent.KEYCODE_BUTTON_Y||
            k==KeyEvent.KEYCODE_BUTTON_START||k==KeyEvent.KEYCODE_ENTER&&query.hasFocus()){
            if(e.getAction()==KeyEvent.ACTION_UP&&!e.isCanceled()){
                if(k==KeyEvent.KEYCODE_BUTTON_Y)ime();
                else if(k==KeyEvent.KEYCODE_BUTTON_START||k==KeyEvent.KEYCODE_ENTER)choose(0);
                else delete();
            }
            return true;
        }
        if((k>=KeyEvent.KEYCODE_A&&k<=KeyEvent.KEYCODE_Z||k>=KeyEvent.KEYCODE_0&&k<=KeyEvent.KEYCODE_9)&&!e.isFromSource(InputDevice.SOURCE_GAMEPAD)){
            if(e.getAction()==KeyEvent.ACTION_DOWN&&e.getRepeatCount()==0)
                query.append(String.valueOf((char)(k>=KeyEvent.KEYCODE_A?'A'+k-KeyEvent.KEYCODE_A:'0'+k-KeyEvent.KEYCODE_0)));
            return true;
        }
        return super.dispatchKeyEvent(e);
    }
}
