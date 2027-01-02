package local.drive.player;

import android.app.*;
import android.app.job.*;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.NetworkRequest;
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
   Download manual=new Download(this,null,false);
   try{ready=manual.fetch();result=ready?"Обновление готово. Нажмите для установки":"Установлена последняя версия";}
   catch(Exception e){error=true;result=manual.stage+" · "+reason(e);}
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
    manager.notify(ID+1,done.build());
    if(ok)queuePrompt(this,manual.version,true);
    else toast(getApplicationContext(),msg);
    running=false;stopSelf();
   });
  }).start();
  return START_NOT_STICKY;
 }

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
 static final int WIFI_JOB=1917;
 static final long INTERVAL=6*60*60*1000L;
 static boolean autoEnabled(Context c){
  return c.getSharedPreferences("controls",0).getBoolean("wifiUpdates",true);
 }
 static boolean schedule(Context c){
  JobScheduler scheduler=c.getSystemService(JobScheduler.class);
  try{
   if(!autoEnabled(c)){scheduler.cancel(WIFI_JOB);return true;}
   if(scheduler.getPendingJob(WIFI_JOB)!=null)return true;
   NetworkRequest wifi=new NetworkRequest.Builder().addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
     .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET).build();
   JobInfo job=new JobInfo.Builder(WIFI_JOB,new ComponentName(c,WifiJob.class))
     .setRequiredNetwork(wifi).setPersisted(true).setPeriodic(INTERVAL)
     .setBackoffCriteria(15*60*1000L,JobInfo.BACKOFF_POLICY_LINEAR).build();
   return scheduler.schedule(job)==JobScheduler.RESULT_SUCCESS;
  }catch(RuntimeException e){return false;}
 }
 // Only a resumed, focused player can launch the installer. Keep the request
 // across process death and consume it before leaving for Android settings.
 static java.lang.ref.WeakReference<Activity> player=new java.lang.ref.WeakReference<>(null);
 static SharedPreferences prompts(Context c){return c.getSharedPreferences("installPrompt",0);}
 static void resumed(Activity a){
  player=new java.lang.ref.WeakReference<>(a);
  showPending();
 }
 static void paused(Activity a){if(player.get()==a)player.clear();}
 static void queuePrompt(Context c,long version,boolean manual){
  SharedPreferences p=prompts(c);
  if(!InstallPrompt.queue(version,p.getLong("shown",0),manual))return;
  p.edit().putLong("pending",version).apply();
  showPending();
 }
 static void consumed(Context c,long version){
  SharedPreferences p=prompts(c);
  p.edit().remove("pending").putLong("shown",Math.max(version,p.getLong("shown",0))).apply();
 }
 static void showPending(){
  Activity a=player.get();
  if(a==null||a.isFinishing()||a.isDestroyed()||!a.hasWindowFocus())return;
  SharedPreferences p=prompts(a);
  long version=p.getLong("pending",0);
  if(version==0)return;
  try{
   if(!InstallPrompt.available(version,current(a).getLongVersionCode(),file(a).isFile())){
    p.edit().remove("pending").apply();return;
   }
   a.startActivity(new Intent(a,Install.class));
   consumed(a,version);
  }catch(Exception e){
   p.edit().remove("pending").apply();
   explain(a,"Установка · "+reason(e));
  }
 }
 static void readyNotice(Context c,long version){
  queuePrompt(c,version,false);
  NotificationManager n=c.getSystemService(NotificationManager.class);
  PendingIntent open=PendingIntent.getActivity(c,1,new Intent(c,Install.class),PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
  n.notify(ID+1,new Notification.Builder(c,CHANNEL).setSmallIcon(android.R.drawable.stat_sys_download_done)
    .setContentTitle("Автоплеер · обновление загружено").setContentText("Нажмите для установки")
    .setAutoCancel(true).setContentIntent(open)
    .addAction(new Notification.Action.Builder(null,"Установить",open).build()).build());
 }
 public static class WifiJob extends JobService {
  volatile Download active;
  @Override public boolean onStartJob(JobParameters params){
   if(!autoEnabled(this))return false;
   NotificationManager n=getSystemService(NotificationManager.class);
   n.createNotificationChannel(new NotificationChannel(CHANNEL,"Обновления",NotificationManager.IMPORTANCE_LOW));
   Download download=new Download(this,params.getNetwork(),true);
   active=download;
   new Thread(()->{
    boolean retry=false;
    try{
     if(download.fetch()&&!download.cancelled&&autoEnabled(this)){
      if(!tryInstall(this,download.version))new Handler(getMainLooper()).post(()->{
       if(!download.cancelled&&autoEnabled(this))readyNotice(this,download.version);
      });
     }
    }catch(Exception e){retry=true;}
    final boolean later=retry;
    new Handler(getMainLooper()).post(()->{
     if(active!=download)return;
     active=null;n.cancel(ID+2);jobFinished(params,later);
    });
   },"WiFiUpdate").start();
   return true;
  }
  @Override public boolean onStopJob(JobParameters params){
   Download job=active;active=null;
   if(job!=null)job.cancelled=true;
   getSystemService(NotificationManager.class).cancel(ID+2);
   return autoEnabled(this);
  }
 }
 static boolean tryInstall(Context c,long version){
  if(Build.VERSION.SDK_INT<31||!c.getPackageManager().canRequestPackageInstalls())return false;
  PackageInstaller installer=c.getPackageManager().getPackageInstaller();
  int sessionId=-1;
  try{
   File apk=file(c);verify(c,apk,version);
   PackageInstaller.SessionParams options=new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL);
   options.setAppPackageName(c.getPackageName());
   options.setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED);
   sessionId=installer.createSession(options);
   try(PackageInstaller.Session session=installer.openSession(sessionId)){
    try(InputStream input=new FileInputStream(apk);OutputStream out=session.openWrite("base.apk",0,apk.length())){
     byte[] bytes=new byte[8192];int count;
     while((count=input.read(bytes))!=-1)out.write(bytes,0,count);
     session.fsync(out);
    }
    PendingIntent callback=PendingIntent.getBroadcast(c,sessionId,new Intent(c,Result.class).putExtra("releaseCode",version),
      PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_MUTABLE);
    session.commit(callback.getIntentSender());
   }
   return true;
  }catch(Exception e){
   if(sessionId>=0)try{installer.abandonSession(sessionId);}catch(RuntimeException ignored){}
   return false;
  }
 }
 public static class Result extends BroadcastReceiver {
  @Override public void onReceive(Context c,Intent intent){
   int status=intent.getIntExtra(PackageInstaller.EXTRA_STATUS,PackageInstaller.STATUS_FAILURE);
   NotificationManager n=c.getSystemService(NotificationManager.class);
   if(status==PackageInstaller.STATUS_SUCCESS){n.cancel(ID+1);return;}
   if(status==PackageInstaller.STATUS_PENDING_USER_ACTION){
    int id=intent.getIntExtra(PackageInstaller.EXTRA_SESSION_ID,-1);
    if(id>=0)try{c.getPackageManager().getPackageInstaller().abandonSession(id);}catch(RuntimeException ignored){}
   }
   readyNotice(c,intent.getLongExtra("releaseCode",0));
  }
 }
 static class Download {
 final Context context;
 final Network network;
 final boolean automatic;
 volatile boolean cancelled;
 long version;
 String stage="Проверка";
 Download(Context context,Network network,boolean automatic){
  this.context=context;this.network=network;this.automatic=automatic;
 }
 String digest(MessageDigest sha){
  StringBuilder value=new StringBuilder("sha256:");
  for(byte b:sha.digest())value.append(String.format("%02x",b&255));
  return value.toString();
 }
 void checkNetwork()throws IOException{
  if(!automatic)return;
  if(cancelled||network==null||!autoEnabled(context))throw new IOException();
  NetworkCapabilities caps=context.getSystemService(ConnectivityManager.class).getNetworkCapabilities(network);
  if(caps==null||!caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
     ||!caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET))throw new IOException();
 }
 InputStream open(String url)throws Exception{
  checkNetwork();
  URL target=new URL(url);
  HttpURLConnection h=(HttpURLConnection)(automatic?network.openConnection(target):target.openConnection());
  h.setRequestProperty("User-Agent","DrivePlayer-Android");
  h.setConnectTimeout(12000);h.setReadTimeout(20000);h.setUseCaches(false);
  int code=h.getResponseCode();
  if(code!=200)throw new Failure("GitHub HTTP "+code);
  if(!"https".equals(h.getURL().getProtocol()))throw new Failure("Требуется HTTPS");
  return h.getInputStream();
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
  synchronized(Download.class){return fetchLocked();}
 }
 boolean fetchLocked()throws Exception{
  checkNetwork();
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
   version=Long.parseLong(name.substring(12,name.length()-4));
   if(version<=current(context).getLongVersionCode())return false;
   int size=a.getInt("size");
   String url=a.getString("browser_download_url");
   if(size<=0||size>16000000||!url.startsWith("https://github.com/"+REPO+"/releases/download/"))throw new IOException();
   if(file(context).length()==size){
    try{
     verify(context,file(context),version);
     MessageDigest cached=MessageDigest.getInstance("SHA-256");
     try(InputStream stream=new FileInputStream(file(context))){
      byte[] bytes=new byte[8192];int count;
      while((count=stream.read(bytes))!=-1)cached.update(bytes,0,count);
     }
     if(digest(cached).equals(a.getString("digest")))return true;
    }catch(Exception ignored){}
   }
   File temp=new File(context.getFilesDir(),"pending.apk");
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

    stage="Проверка APK";
    if(total!=size||!digest(sha).equals(a.getString("digest")))throw new Failure("Не совпадает SHA-256 или размер");
    checkNetwork();verify(context,temp,version);
    if(!temp.renameTo(file(context)))throw new Failure("Не удалось сохранить APK");
    return true;
   }finally{temp.delete();}
  }
  throw new IOException();
 }
 void progress(int percent){
  if(cancelled)return;
  context.getSystemService(NotificationManager.class).notify(automatic?ID+2:ID,
    new Notification.Builder(context,CHANNEL).setContentTitle("Автоплеер").setOnlyAlertOnce(true)
    .setSmallIcon(android.R.drawable.stat_sys_download).setContentText("Загрузка обновления · "+percent+"%").setOngoing(true).setProgress(100,percent,false).build());
 }
 }
 public static class Install extends Activity {
  boolean asked;
  @Override protected void onCreate(Bundle state){
   super.onCreate(state);
   long pending=prompts(this).getLong("pending",0);
   if(pending>0)consumed(this,pending);
  }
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
