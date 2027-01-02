package local.drive.player;
class SizeTest {
 public static void main(String[] args){
  int[][] screens={{800,480,160},{1024,600,160},{1280,720,240},{720,1600,320},{1080,2400,420},{1440,3200,560},{3200,1440,560},{1920,1200,240},{1600,2560,320},{800,480,240},{640,360,160},{1080,1920,540},{2560,1600,320}};
  for(int[] s:screens){
   float d=s[2]/160f;
   int w=Math.round(s[0]/d),h=Math.round(s[1]/d);
   float last=0;
   for(int percent:ControlSize.levels){
    ControlSize f=new ControlSize(w,h,percent);
    int m=f.margin(),width=w-2*Math.round(f.spacing(10,3));
    float inner=h-Math.round(f.spacing(3,1))-Math.round(f.spacing(6,2));
    float row=inner/(3.54f+f.progressWeight()+f.transportWeight()+3*f.spacer()+(f.split?.82f:0));
    float bar=row*f.transportWeight();
    float play=(Math.min(bar,width*f.diameterFraction())-2*m)*.98f*f.playFill();
    float moon=Math.min(f.moon,row*1.42f-2*m);
    float title=width-2*f.seek-6*m;
    float dest=(width-moon-6*m)/2;
    int shuffle=Math.min(f.button,Math.max(48,f.px(58)));
    float room=width-2*f.button-shuffle-(f.split?8:12)*m-(f.split?0:f.clock);
    float pick=f.split?room:room*1.12f/2.6f;
    assert f.clock>=80&&(f.split?width-f.clock-4*m:room-pick)>=105:w+" "+percent;
    assert play>last&&title>110&&dest>=85&&pick>=42&&row-2*m>34:s[0]+" "+percent+" "+play+" "+dest+" "+pick;
    last=play;
    System.out.println(s[0]+","+s[1]+","+s[2]+","+percent+","+w+","+h+","+width+","+m+","+row+","+bar+","+play+","+moon+","+title+","+dest+","+shuffle+","+pick+","+f.button+","+f.seek+","+f.font(34)+","+f.minFont(34)+","+f.font(23)+","+f.minFont(23)+","+f.lines+","+f.spacer()+","+f.progressWeight()+","+f.spacing(13,4)+","+f.compact+","+f.split+","+f.unit);
   }
  }
 }
}
