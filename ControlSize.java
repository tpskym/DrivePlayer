package local.drive.player;

// Logical sizes used both by the visible controls and by the touch geometry.
final class ControlSize {
 static float spacer(int percent,boolean split){
  return (6.01f+(split?.82f:0f))*Math.max(0,100f/percent-1)/3;
 }
 static float extra(int percent){
  return Math.max(0,Math.min(1,(percent-100)/30f));
 }
 static float spacing(int percent,float normal,float large){
  return normal*Math.min(1f,percent/100f)+(large-normal)*extra(percent);
 }
 static float progressWeight(int percent){return .46f-.26f*extra(percent);}
 static float transportWeight(int percent){return 2.01f+.11f*extra(percent);}
 static float diameterFraction(int percent){return Math.min(1f,percent/100f)/3f+.08f*extra(percent);}
 static float playFill(int percent){return .91f+.06f*extra(percent);}
}
