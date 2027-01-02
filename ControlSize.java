package local.drive.player;

// Dimensions in dp, text in sp. Android handles conversion to physical pixels.
final class ControlSize {
 static final int[] levels={80,90,100,110,120};
 static final String[] names={"Компактный","Уменьшенный","Стандартный","Увеличенный","Крупный"};
 static int migrate(int saved){
  return saved<=60?80:saved<100?90:saved<=100?100:saved<=115?110:120;
 }
 final int level,button,seek,moon,lines,clock;
 final boolean split,compact,showFolderIcon;
 final float unit,text;
 ControlSize(int width,int height,int percent){
  level=(percent-80)/10;
  split=width<520;
  float shortSide=Math.min(width,height);
  float base=split?clamp(.94f,width/375f,1.22f):clamp(.82f,shortSide/480f,1.55f);
  unit=base*(.84f+.08f*level);
  // Keep the text readable even when controls are compact.
  float type=split?clamp(.97f,width/360f,1.22f):clamp(.88f,shortSide/460f,1.6f);
  text=type*(.90f+.065f*level);
  int maxButton=(int)(width/(split?5.4f:7.8f));
  button=Math.min(maxButton,Math.max(48,px(64)));
  seek=Math.min(Math.round(width*(split?.15f:.123f)),Math.max(48,px(76)));
  moon=Math.min(Math.round(width*.21f),px(76));
  clock=Math.min(Math.round(width*(split?.34f:.19f)),Math.round(111*text));
  int free=width-2*Math.round(spacing(10,3))-2*button-Math.min(button,Math.max(48,px(58)))
    -(split?8:12)*margin()-(split?0:clock);
  float pick=split?free:free*1.12f/2.6f;
  compact=pick<82*text;
  showFolderIcon=pick>=215*text;
  lines=height>width*1.18f?4:2;
 }
 static float clamp(float min,float n,float max){return Math.max(min,Math.min(n,max));}
 int px(int dp){return Math.round(unit*dp);}
 int margin(){return Math.round(spacing(4,2));}
 float spacing(int normal,int big){return unit*(normal+(big-normal)*Math.max(0,level-2)/2f);}
 int font(int nominal){return Math.round(nominal*text);}
 int minFont(int nominal){return Math.max(nominal>=30?19:15,Math.round(nominal*text*(lines==4?.61f:.67f)));}
 float spacer(){return (6.01f+(split?.82f:0f))*Math.max(0,2-level)*.028f;}
 float progressWeight(){return .46f-.12f*Math.max(0,level-2);}
 float transportWeight(){return 2.01f+.055f*Math.max(0,level-2);}
 float diameterFraction(){return .33333f+.033f*(level-2);}
 float playFill(){return .91f+.027f*(level-2);}
}
