package local.brick.player;

/** The same physical RetroPad layout is the default for all cores. */
final class PadLayout {
    static final String PREFERENCE="xboxNintendoLetters";
    static final String STANDARD="autoconfig";
    static final String LETTERS="autoconfig-xbox-labels";
    final boolean byLetter;
    final String menuHint;

    static boolean isXbox(int vendor,int product){
        return vendor==0x045e && (product==0x0b20 || product==0x0b13);
    }
    PadLayout(String core,boolean supportedXbox,boolean optIn){
        boolean four="snes9x".equals(core);
        boolean nintendo=four||"fceumm".equals(core)||"mgba".equals(core)||"gambatte".equals(core);
        byLetter=optIn && supportedXbox && nintendo;
        if(!supportedXbox||!nintendo)menuHint=null;
        else if(byLetter)menuHint=four?"Xbox 字母对应 ABXY":"Xbox 字母对应 A / B";
        else menuHint=four?"游戏 ABXY → Xbox BAYX":"游戏 A / B → Xbox B / A";
    }
    String directory(){return byLetter?LETTERS:STANDARD;}
}
