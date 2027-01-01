package local.drive.player;
class SizeTest {
 public static void main(String[] args){
  for(int[] screen:new int[][]{{800,480},{1024,600},{360,800},{640,360},{1280,720}}){
   float oldPlay=0,oldFolder=0,oldStrip=0;
   for(int percent:new int[]{40,60,80,100,115,130}){
    float width=screen[0];
    float height=screen[1];
    float gap=Math.round(ControlSize.spacing(percent,4,2));
    float inner=height-Math.round(ControlSize.spacing(percent,3,1))-Math.round(ControlSize.spacing(percent,6,2));
    float rows=1+1.12f+ControlSize.progressWeight(percent)+ControlSize.transportWeight(percent)+1.42f;
    boolean split=width<Math.round(520*Math.min(100,percent)/100f);
    if(split)rows+=.82f;
    rows+=3*ControlSize.spacer(percent,split);
    float transport=inner*ControlSize.transportWeight(percent)/rows;
    float circle=(Math.min(transport,(width-2*Math.round(ControlSize.spacing(percent,10,3)))*ControlSize.diameterFraction(percent))-2*gap)*.98f*ControlSize.playFill(percent);
    float folder=inner*1.42f/rows-2*gap;
    float strip=transport-2*Math.round(ControlSize.spacing(percent,13,4));
    if(screen[0]==800)System.out.printf("%d%% play %.0f folder %.0f strip %.0f%n",percent,circle,folder,strip);
    assert circle>oldPlay&&folder>oldFolder&&strip>oldStrip:screen[0]+" at "+percent;
    oldPlay=circle;oldFolder=folder;oldStrip=strip;
   }
  }
 }
}
