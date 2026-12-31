package local.drive.player;

final class Gestures {
 static final int NONE=0,NEXT=1,PREVIOUS=2,VOLUME=3;
 static boolean moved(float x,float y,int slop){return x*x+y*y>slop*slop;}
 static int direction(float x,float y){
  float w=Math.abs(x),h=Math.abs(y);
  if(w>=64&&w>1.5f*h)return x>0?NEXT:PREVIOUS;
  if(h>=36&&h>1.5f*w)return VOLUME;
  return NONE;
 }
 static boolean right(float x,int width){return x>=width/2f;}
 static float brightness(float level,int steps){return Math.max(.01f,Math.min(1f,level+.08f*steps));}
 static int nightShade(int shade,int steps){
  return Math.max(0,Math.min(90,shade-steps*5));
 }
 static int skip(int position,int duration,int direction){
  return (int)Math.max(0L,Math.min(Math.max(0L,duration-1L),position+direction*10000L));
 }
 static int steps(float distance){
  return (int)(distance/32f);
 }
}
