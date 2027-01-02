package local.drive.player;

import android.content.*;
import android.content.pm.*;
import android.os.PowerManager;

public final class HomeReturn extends BroadcastReceiver {
 static boolean selected(Context c){
  Intent home=new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME);
  ResolveInfo info=c.getPackageManager().resolveActivity(home,PackageManager.MATCH_DEFAULT_ONLY);
  return info!=null&&info.activityInfo!=null&&c.getPackageName().equals(info.activityInfo.packageName);
 }
 static boolean enabled(Context c){
  return c.getSharedPreferences("controls",0).getBoolean("wakeHome",true);
 }
 private static final android.os.Handler handler=new android.os.Handler(android.os.Looper.getMainLooper());
 private static boolean visible;
 private static Runnable pending;
 static void cancel(){
  if(pending!=null)handler.removeCallbacks(pending);
  pending=null;
 }
 static void setVisible(boolean value){
  visible=value;
  if(value)cancel();
 }
 static void schedule(Context context){
  cancel();
  Context c=context.getApplicationContext();
  if(visible||!enabled(c))return;
  pending=new Runnable(){
   boolean retry;
   public void run(){
    if(pending!=this)return;
    if(!visible)open(c);
    if(!retry&&!visible&&pending==this){
     retry=true;handler.postDelayed(this,3500);
    }else if(pending==this)pending=null;
   }
  };
  handler.postDelayed(pending,1800);
 }
 static void open(Context c){
  if(visible)return;
  if(!enabled(c)||!selected(c)||!c.getSystemService(PowerManager.class).isInteractive())return;
  Intent home=new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
   .setClass(c,Player.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
  try{c.startActivity(home);}catch(IllegalStateException|SecurityException ignored){}
 }
 @Override public void onReceive(Context c,Intent intent){
  if(Intent.ACTION_BOOT_COMPLETED.equals(intent.getAction()))open(c);
 }
}
