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
 static void open(Context c){
  if(!enabled(c)||!selected(c)||!c.getSystemService(PowerManager.class).isInteractive())return;
  Intent home=new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
   .setClass(c,Player.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
  try{c.startActivity(home);}catch(IllegalStateException|SecurityException ignored){}
 }
 @Override public void onReceive(Context c,Intent intent){
  if(Intent.ACTION_BOOT_COMPLETED.equals(intent.getAction()))open(c);
 }
}
