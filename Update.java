package local.drive.player;

import android.app.*;
import android.content.*;
import android.content.pm.*;
import android.database.*;
import android.net.Uri;
import android.os.*;
import android.provider.Settings;
import android.widget.Toast;
import java.io.*;
import java.net.*;
import java.security.MessageDigest;
import java.util.Arrays;
import org.json.*;

public class Update extends Service {
 static final String CHANNEL="updates", REPO="tpskym/DrivePlayer";
 static final Uri URI=Uri.parse("content://local.drive.player.update/DrivePlayer.apk");
 static final String MIME="application/vnd.android.package-archive";
 static final int ID=51;
 static File file(Context c){return new File(c.getFilesDir(),"update.apk");}
 static void toast(Context c,String text){Toast.makeText(c,text,Toast.LENGTH_LONG).show();}
 static final String LINK="https://github.com/"+REPO+"/releases/latest/download/DrivePlayer.apk";
 static java.lang.ref.WeakReference<Activity> screen=new java.lang.ref.WeakReference<>(null);
 static void copy(Activity a){
  a.getSystemService(ClipboardManager.class).setPrimaryClip(ClipData.newPlainText("APK",LINK));
  toast(a,"Ссылка скопирована");
 }
 static void explain(Activity a,String message){
  new AlertDialog.Builder(a).setTitle("Не удалось обновить")
   .setMessage(message+"\n\n"+LINK)
   .setPositiveButton("Скачать",(d,i)->{
    try{a.startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(LINK)));}
    catch(Exception e){copy(a);}
   }).setNeutralButton("Копировать ссылку",(d,i)->copy(a))
   .setNegativeButton("Закрыть",null).setOnDismissListener(d->{if(a instanceof Install)a.finish();}).show();
 }
 static void begin(Activity a){
  screen=new java.lang.ref.WeakReference<>(a);
  NotificationManager n=a.getSystemService(NotificationManager.class);
  n.createNotificationChannel(new NotificationChannel(CHANNEL,"Обновления",NotificationManager.IMPORTANCE_LOW));
  if(!n.areNotificationsEnabled()||n.getNotificationChannel(CHANNEL).getImportance()==0){
   explain(a,"Уведомления отключены. Разрешите их в настройках Android или скачайте APK вручную.");
   return;
  }
  try{a.startForegroundService(new Intent(a,Update.class));}catch(Exception e){explain(a,reason(e));return;}
  toast(a,"Проверяю обновления…");
 }
 NotificationManager manager;
 boolean running;
 public IBinder onBind(Intent intent){return null;}
 Notification.Builder note(String text){
  return new Notification.Builder(this,CHANNEL).setSmallIcon(android.R.drawable.stat_sys_download)
    .setContentTitle("Автоплеер").setContentText(text).setOnlyAlertOnce(true);
 }
 public int onStartCommand(Intent intent,int flags,int id){
  if(running)return START_NOT_STICKY;
  running=true;manager=getSystemService(NotificationManager.class);
  manager.cancel(ID+1);
  startForeground(ID,note("Проверка обновлений").setProgress(0,0,true).build());
  new Thread(()->{
   String result;boolean ready=false,error=false;
   try{ready=fetch();result=ready?"Обновление готово. Нажмите для установки":"Установлена последняя версия";}
   catch(Exception e){error=true;result=stage+" · "+reason(e);}
   final boolean ok=ready,failed=error;final String msg=result;
   new Handler(getMainLooper()).post(()->{
    stopForeground(STOP_FOREGROUND_REMOVE);
    Notification.Builder done=note(msg).setStyle(new Notification.BigTextStyle().bigText(msg)).setSmallIcon(android.R.drawable.stat_sys_download_done).setAutoCancel(true);
    if(ok){
     PendingIntent open=PendingIntent.getActivity(this,1,new Intent(this,Install.class),PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
     done.setContentIntent(open).addAction(new Notification.Action.Builder(null,"Установить",open).build());
    }else if(failed){
     Activity a=screen.get();
     if(a!=null&&!a.isFinishing()&&!a.isDestroyed()&&a.hasWindowFocus())explain(a,msg);
     PendingIntent download=PendingIntent.getActivity(this,2,new Intent(Intent.ACTION_VIEW,Uri.parse(LINK)),PendingIntent.FLAG_IMMUTABLE);
     done.setContentIntent(download).setStyle(new Notification.BigTextStyle().bigText(msg+"\n"+LINK))
      .addAction(new Notification.Action.Builder(null,"Скачать APK",download).build());
    }else done.setTimeoutAfter(15000);
    manager.notify(ID+1,done.build());toast(getApplicationContext(),msg);
    running=false;stopSelf();
   });
  }).start();
  return START_NOT_STICKY;
 }
 String stage="Проверка";
 static String reason(Exception e){
  if(e instanceof javax.net.ssl.SSLException)return "Ошибка TLS. Проверьте дату и время";
  if(e instanceof UnknownHostException)return "Нет связи с GitHub (DNS)";
  if(e instanceof SocketTimeoutException)return "Истекло время ожидания GitHub";
  if(e instanceof ConnectException)return "Нет подключения к GitHub";
  if(e instanceof JSONException)return "Неверный ответ GitHub";
  if(e instanceof Failure)return e.getMessage();
  if(e instanceof SecurityException)return "Android запретил доступ";
  if(e instanceof java.net.NoRouteToHostException)return "Нет маршрута до GitHub";
  if(e instanceof IOException)return "Ошибка чтения или сети ("+e.getClass().getSimpleName()+")";
  return e.getClass().getSimpleName();
 }
 static class Failure extends IOException{Failure(String msg){super(msg);}}
 static InputStream open(String url)throws Exception{
  HttpURLConnection h=(HttpURLConnection)new URL(url).openConnection();
  h.setRequestProperty("User-Agent","DrivePlayer-Android");
  h.setConnectTimeout(12000);h.setReadTimeout(20000);h.setUseCaches(false);
  int code=h.getResponseCode();
  if(code!=200)throw new Failure("GitHub HTTP "+code);
  if(!"https".equals(h.getURL().getProtocol()))throw new Failure("Требуется HTTPS");
  return h.getInputStream();
 }
 static PackageInfo current(Context c)throws Exception{
  return c.getPackageManager().getPackageInfo(c.getPackageName(),0);
 }
 static android.content.pm.Signature[] signers(PackageInfo p,boolean legacy){
  if(p==null)return null;
  if(legacy)return p.signatures;
  return p.signingInfo==null?null:p.signingInfo.getApkContentsSigners();
 }
 static void verify(Context c,File f,long expected)throws Exception{
  PackageManager pm=c.getPackageManager();
  if(!f.isFile()||!f.canRead())throw new Failure("Не удалось прочитать APK");
  for(int mode=0;mode<2;mode++){
   boolean legacy=mode==1;
   int flags=legacy?PackageManager.GET_SIGNATURES:PackageManager.GET_SIGNING_CERTIFICATES;
   PackageInfo old,next;
   try{
    old=pm.getPackageInfo(c.getPackageName(),flags);
    next=pm.getPackageArchiveInfo(f.getAbsolutePath(),flags);
   }catch(RuntimeException e){if(!legacy)continue;throw new Failure("Android не смог разобрать APK");}
   if(next==null){if(!legacy)continue;throw new Failure("Android не распознал APK");}
   if(!old.packageName.equals(next.packageName))throw new Failure("Другое имя пакета");
   long version=next.getLongVersionCode();
   if(version<=old.getLongVersionCode())throw new Failure("Код версии "+version+" не новее установленного "+old.getLongVersionCode());
   if(expected>0&&expected!=version)throw new Failure("Код версии APK не совпадает с выпуском");
   android.content.pm.Signature[] before=signers(old,legacy),after=signers(next,legacy);
   if(before==null||after==null||before.length==0||after.length==0){
    if(!legacy)continue;
    throw new Failure("Android не вернул сертификат подписи");
   }
   if(!Arrays.equals(before,after))throw new Failure("Сертификаты APK и установленного плеера различаются");
   return;
  }
  throw new Failure("Подпись не проверена");
 }
 JSONArray assets(String url)throws Exception{
  ByteArrayOutputStream data=new ByteArrayOutputStream();
  byte[] buffer=new byte[8192];int n;
  try(InputStream in=open(url)){
   while((n=in.read(buffer))!=-1){if(data.size()+n>1000000)throw new IOException();data.write(buffer,0,n);}
  }
  return new JSONObject(data.toString("UTF-8")).getJSONArray("assets");
 }
 boolean fetch()throws Exception{
  JSONArray assets;
  try{assets=assets("https://api.github.com/repos/"+REPO+"/releases/latest");}
  catch(Exception primary){
   stage="API — "+reason(primary)+" · Резерв";
   assets=assets("https://github.com/"+REPO+"/releases/latest/download/update.json?v="+System.currentTimeMillis());
  }
  stage="Данные выпуска";
  for(int i=0;i<assets.length();i++){
   JSONObject a=assets.getJSONObject(i);
   String name=a.getString("name");
   if(!name.matches("DrivePlayer-[0-9]+[.]apk"))continue;
   long version=Long.parseLong(name.substring(12,name.length()-4));
   if(version<=current(this).getLongVersionCode())return false;
   int size=a.getInt("size");
   String url=a.getString("browser_download_url");
   if(size<=0||size>16000000||!url.startsWith("https://github.com/"+REPO+"/releases/download/"))throw new IOException();
   File temp=new File(getFilesDir(),"pending.apk");
   MessageDigest sha=MessageDigest.getInstance("SHA-256");
   try{
    int total=0,n;byte[] buffer=new byte[8192];
    stage="Загрузка APK";progress(0);
    try(InputStream in=open(url);FileOutputStream out=new FileOutputStream(temp)){
     while((n=in.read(buffer))!=-1){
      total+=n;if(total>size)throw new IOException();
      out.write(buffer,0,n);sha.update(buffer,0,n);progress(total*100/size);
     }
    }
    StringBuilder digest=new StringBuilder("sha256:");
    for(byte b:sha.digest())digest.append(String.format("%02x",b&255));
    stage="Проверка APK";
    if(total!=size||!digest.toString().equals(a.getString("digest")))throw new Failure("Не совпадает SHA-256 или размер");
    verify(this,temp,version);
    if(!temp.renameTo(file(this)))throw new Failure("Не удалось сохранить APK");
    return true;
   }finally{temp.delete();}
  }
  throw new IOException();
 }
 void progress(int percent){
  manager.notify(ID,note("Загрузка обновления · "+percent+"%").setOngoing(true).setProgress(100,percent,false).build());
 }
 public static class Install extends Activity {
  boolean asked;
  protected void onResume(){
   super.onResume();
   try{
    if(!getPackageManager().canRequestPackageInstalls()){
     if(!asked){asked=true;startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,Uri.parse("package:"+getPackageName())));return;}
     explain(this,"Android запретил установку из этого источника");return;
    }else{
     verify(this,file(this),0);
     startActivity(new Intent(Intent.ACTION_VIEW).setDataAndType(URI,MIME).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION));
    }
   }catch(Exception e){explain(this,"Установка · "+reason(e));return;}
   finish();
  }
 }
 public static class Apk extends ContentProvider {
  public boolean onCreate(){return true;}
  public String getType(Uri u){return URI.equals(u)?MIME:null;}
  public ParcelFileDescriptor openFile(Uri u,String mode)throws FileNotFoundException{
   if(!URI.equals(u)||!"r".equals(mode))throw new FileNotFoundException();
   return ParcelFileDescriptor.open(file(getContext()),ParcelFileDescriptor.MODE_READ_ONLY);
  }
  public Cursor query(Uri u,String[] p,String w,String[] args,String order){
   if(!URI.equals(u))return null;
   MatrixCursor c=new MatrixCursor(new String[]{"_display_name","_size"});
   c.addRow(new Object[]{"DrivePlayer.apk",file(getContext()).length()});return c;
  }
  public Uri insert(Uri u,ContentValues v){throw new UnsupportedOperationException();}
  public int delete(Uri u,String w,String[] a){throw new UnsupportedOperationException();}
  public int update(Uri u,ContentValues v,String w,String[] a){throw new UnsupportedOperationException();}
 }
}
