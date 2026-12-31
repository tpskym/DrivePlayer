package local.drive.player;
import android.app.*;
import android.content.*;
import android.database.Cursor;
import android.graphics.drawable.GradientDrawable;
import android.media.*;
import android.net.Uri;
import android.os.*;
import android.provider.DocumentsContract;
import android.view.*;
import android.widget.*;
import java.util.*;
import java.util.concurrent.*;
import static android.provider.DocumentsContract.Document.*;

import android.media.session.*;
import static android.media.session.PlaybackState.*;

public class Playback extends Service {
 class Link extends Binder { Playback get(){return Playback.this;} }
 public IBinder onBind(Intent intent){return new Link();}
 MediaSession session;
 String name="Укажите общую папку в настройках",directory="Автоплеер";
 int duration;
 boolean foreground;
 Runnable redraw;
 void refresh(){if(redraw!=null)redraw.run();}
 public int onStartCommand(Intent intent,int flags,int id){
  String action=intent==null?null:intent.getAction();
  if("prev".equals(action))step(-1);
  if("next".equals(action))step(1);
  if("toggle".equals(action))toggle();
  return START_NOT_STICKY;
 }
 PendingIntent action(String key){
  return PendingIntent.getService(this,0,new Intent(this,Playback.class).setAction(key),PendingIntent.FLAG_IMMUTABLE);
 }
 void publish(){
  refresh();
  if(mp==null)return;
  session.setActive(true);
  session.setMetadata(new MediaMetadata.Builder().putString(MediaMetadata.METADATA_KEY_TITLE,name)
    .putString(MediaMetadata.METADATA_KEY_ARTIST,directory)
    .putLong(MediaMetadata.METADATA_KEY_DURATION,duration).build());
  session.setPlaybackState(new PlaybackState.Builder().setActions(ACTION_PLAY|ACTION_PAUSE|ACTION_PLAY_PAUSE|
    ACTION_SKIP_TO_PREVIOUS|ACTION_SKIP_TO_NEXT|ACTION_SEEK_TO|ACTION_STOP)
    .setState(!ready?STATE_BUFFERING:want?STATE_PLAYING:STATE_PAUSED,position,want&&ready?1f:0f).build());
  PendingIntent open=PendingIntent.getActivity(this,0,new Intent(this,Player.class)
    .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP),PendingIntent.FLAG_IMMUTABLE);
  session.setSessionActivity(open);
  Notification note=new Notification.Builder(this,"music").setSmallIcon(android.R.drawable.ic_media_play)
    .setContentTitle(name).setContentText(directory).setOnlyAlertOnce(true).setContentIntent(open)
    .setVisibility(Notification.VISIBILITY_PUBLIC).setOngoing(want).setShowWhen(false)
    .addAction(android.R.drawable.ic_media_previous,"Назад",action("prev"))
    .addAction(want?android.R.drawable.ic_media_pause:android.R.drawable.ic_media_play,want?"Пауза":"Играть",action("toggle"))
    .addAction(android.R.drawable.ic_media_next,"Далее",action("next"))
    .setStyle(new Notification.MediaStyle().setMediaSession(session.getSessionToken()).setShowActionsInCompactView(0,1,2)).build();
  if(!foreground&&want){
   try{
    startService(new Intent(this,Playback.class));startForeground(42,note);foreground=true;
   }catch(IllegalStateException unavailable){
    want=false;
    if(ready){mp.pause();checkpoint();}
    name="Откройте плеер и нажмите ▶";refresh();hide();return;
   }
  }
  else getSystemService(NotificationManager.class).notify(42,note);
  if(!want&&!interrupted){stopForeground(STOP_FOREGROUND_DETACH);foreground=false;stopSelf();}
 }
 void hide(){
  audio.abandonAudioFocusRequest(focus);
  session.setActive(false);stopForeground(STOP_FOREGROUND_REMOVE);
  getSystemService(NotificationManager.class).cancel(42);foreground=false;stopSelf();
 }
 void seek(int ms){
  if(ready){position=Math.max(0,Math.min(duration,ms));mp.seekTo(position,MediaPlayer.SEEK_CLOSEST);save();publish();}
 }
 static class Song {
  String folder,name; Uri uri;
  Song(String f,String n,Uri u){folder=f;name=n;uri=u;}
 }
 ArrayList<Song> songs=new ArrayList<>();
 ArrayList<Integer> folders=new ArrayList<>();
 SharedPreferences prefs;
 Handler ui=new Handler(Looper.getMainLooper());
 ExecutorService worker=Executors.newSingleThreadExecutor();
 volatile int generation; int index,group,failed,position;
 boolean ready,want,interrupted;
 MediaPlayer mp;
 AudioManager audio;
 AudioFocusRequest focus;
 Uri root;
 static final long SAVE_INTERVAL_MS=15_000L;
 final Runnable periodicSave=()->{
  if(ready&&want&&mp.isPlaying()){
   failed=0;checkpoint();
  }else if(ready&&want)scheduleSave();
 };
 void scheduleSave(){
  ui.removeCallbacks(periodicSave);
  if(ready&&want)ui.postDelayed(periodicSave,SAVE_INTERVAL_MS);
 }
 final BroadcastReceiver screenOff=new BroadcastReceiver(){
  public void onReceive(Context context,Intent intent){
   if(Intent.ACTION_SCREEN_OFF.equals(intent.getAction()))checkpoint();
  }
 };
 public void onCreate(){
  super.onCreate();
  getSystemService(NotificationManager.class).createNotificationChannel(
    new NotificationChannel("music","Плеер",NotificationManager.IMPORTANCE_LOW));
  session=new MediaSession(this,"DrivePlayer");
  session.setCallback(new MediaSession.Callback(){
   public void onPlay(){if(!want)toggle();}
   public void onPause(){if(want)toggle();}
   public void onSkipToPrevious(){step(-1);}
   public void onSkipToNext(){step(1);}
   public void onSeekTo(long n){seek((int)n);}
   public void onStop(){if(want)toggle();hide();}
  });
  prefs=getSharedPreferences("resume",0);
  audio=getSystemService(AudioManager.class);
  focus=new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN).setOnAudioFocusChangeListener(change->{
   if(change<0){boolean resume=want||interrupted;interrupted=change!=-1&&resume;pause();}
   else if(interrupted){interrupted=false;start();}
  }).build();
  registerReceiver(screenOff,new IntentFilter(Intent.ACTION_SCREEN_OFF));
  String saved=prefs.getString("root",null);
  if(saved!=null)scan(Uri.parse(saved),true);
 }
 boolean single;
 void external(Uri uri){
  if("local.drive.player.update".equals(uri.getAuthority()))return;
  for(int i=0;i<songs.size();i++){
   if(uri.equals(songs.get(i).uri)){load(i,0);return;}
  }
  checkpoint();generation++;release();songs.clear();folders.clear();single=true;
  String display=uri.getLastPathSegment();
  try(Cursor c=getContentResolver().query(uri,new String[]{"_display_name"},null,null,null)){
   if(c!=null&&c.moveToFirst()&&!c.isNull(0))display=c.getString(0);
  }catch(Exception ignored){}
  songs.add(new Song("/Открытый файл",display==null?"Аудио":display,uri));folders.add(0);load(0,0);
 }
 String rootName="Основная папка";
 String readRootName(Uri u,String id){
  try(Cursor c=getContentResolver().query(DocumentsContract.buildDocumentUriUsingTree(u,id),
     new String[]{COLUMN_DISPLAY_NAME},null,null,null)){
   if(c!=null&&c.moveToFirst()&&!c.isNull(0)&&!c.getString(0).isEmpty())return c.getString(0);
  }catch(RuntimeException ignored){}
  String leaf=id.substring(Math.max(id.lastIndexOf('/'),id.lastIndexOf(':'))+1);
  return leaf.isEmpty()?"Основная папка":leaf;
 }
 void scan(Uri u,boolean restore){scan(u,restore,restore?4:0);}
 void scan(Uri u,boolean restore,int retries){
  int token=++generation;
  checkpoint();single=false;release();songs.clear();folders.clear();root=u;failed=0;interrupted=false;
  name="Поиск музыки…";directory="Автоплеер";position=duration=0;refresh();
  if(session.isActive())hide();
  worker.execute(()->{
   ArrayList<Song> list=new ArrayList<>();
   ArrayDeque<String[]> todo=new ArrayDeque<>();HashSet<String> seen=new HashSet<>();
   String id=DocumentsContract.getTreeDocumentId(u);
   String rootLabel=readRootName(u,id);
   todo.add(new String[]{id,""});
   while(token==generation&&!todo.isEmpty()&&!Thread.currentThread().isInterrupted()){
    String[] dir=todo.remove();if(!seen.add(dir[0]))continue;
    try(Cursor c=getContentResolver().query(DocumentsContract.buildChildDocumentsUriUsingTree(u,dir[0]),
      new String[]{COLUMN_DOCUMENT_ID,COLUMN_DISPLAY_NAME,COLUMN_MIME_TYPE},null,null,null)){
     while(token==generation&&c!=null&&c.moveToNext()){
      String key=c.getString(0),name=c.getString(1),type=c.getString(2);
      if(name==null||key==null)continue;
      if(MIME_TYPE_DIR.equals(type)){
       if(!Library.systemFolder(name))todo.add(new String[]{key,dir[1]+"/"+name});
      }else if(Library.audio(name))
       list.add(new Song(dir[1],name,DocumentsContract.buildDocumentUriUsingTree(u,key)));
     }
    }catch(RuntimeException ignored){}
   }
   list.sort((a,b)->{int n=a.folder.compareTo(b.folder);return n==0?a.name.compareToIgnoreCase(b.name):n;});
   ui.post(()->{
    if(token!=generation)return;
    if(list.isEmpty()&&retries>0){
     name="Ожидание накопителя…";refresh();
     ui.postDelayed(()->{if(token==generation)scan(u,true,retries-1);},3000);
     return;
    }
    if(list.isEmpty()){name="Нет музыки или нет доступа";refresh();hide();return;}
    rootName=rootLabel;songs=list;int selected=0,offset=0;
    String last=restore?prefs.getString("song",""):"";
    for(int i=0;i<list.size();i++){
     Song s=list.get(i);
     if(i==0||!s.folder.equals(list.get(i-1).folder))folders.add(i);
     if(last.equals(s.uri.toString())){selected=i;offset=prefs.getInt("ms",0);}
    }
    load(selected,offset);
   });
  });
 }
 void step(int d){if(!songs.isEmpty()){failed=0;load(index+d,0);}}
 void jump(int d){if(!folders.isEmpty()){failed=0;load(folders.get(FolderTree.neighbor(group,d,folders.size())),0);}}
 void release(){
  ui.removeCallbacks(periodicSave);ready=want=false;if(mp!=null){mp.release();mp=null;}
 }
 void load(int i,int offset){
  failed=0;attempt(i,offset);
 }
 int attemptId;
 void attempt(int i,int offset){
  attemptId++;
  release();interrupted=false;want=true;position=offset;
  index=Math.floorMod(i,songs.size());Song s=songs.get(index);
  int g=Collections.binarySearch(folders,index);group=g>=0?g:-g-2;
  String path=s.folder;
  directory=(group+1)+" / "+folders.size()+"   "+FolderTree.caption(path,rootName);
  name=s.name;duration=0;
  MediaPlayer p=mp=new MediaPlayer();
  p.setWakeMode(this,PowerManager.PARTIAL_WAKE_LOCK);
  if(failed==0||!foreground)publish();
  p.setOnErrorListener((m,a,b)->{error(m,"Ошибка аудио "+a+"/"+b);return true;});
  p.setOnCompletionListener(m->{if(mp==m&&ready)step(1);});
  p.setOnPreparedListener(m->{
   if(mp!=m)return;
   duration=Math.max(1,m.getDuration());
   if(position>=duration)position=0;
   if(position>0){
    m.setOnSeekCompleteListener(q->{if(mp==q){q.setOnSeekCompleteListener(null);prepared();}});
    m.seekTo(position,MediaPlayer.SEEK_CLOSEST);
   }else prepared();
  });
  try{
   try(ParcelFileDescriptor fd=getContentResolver().openFileDescriptor(s.uri,"r")){
    if(fd==null)throw new java.io.FileNotFoundException();
    p.setDataSource(fd.getFileDescriptor());
   }
   p.prepareAsync();
  }catch(SecurityException denied){error(p,"Нет доступа к файлу");}
   catch(Exception e){
    try{p.reset();p.setDataSource(this,s.uri);p.prepareAsync();}
    catch(Exception second){error(p,"Не удалось открыть файл");}
   }
 }
 void prepared(){ready=true;save();if(want)start();else publish();}
 void error(MediaPlayer p,String reason){
  if(mp!=p)return;
  release();
  int next=Library.next(index,++failed,songs.size());
  if(next<0){
   name=reason+" · "+songs.get(index).name;
   directory="Не удалось проиграть "+failed+" файлов";
   refresh();hide();return;
  }
  if(failed==1||failed%20==0){name="Поиск доступного трека… "+failed+" / "+songs.size();refresh();}
  int token=generation,id=attemptId;
  ui.postDelayed(()->{if(token==generation&&id==attemptId&&mp==null)attempt(next,0);},35);
 }
 void start(){
  want=true;
  if(ready){
   if(audio.requestAudioFocus(focus)!=AudioManager.AUDIOFOCUS_REQUEST_GRANTED){pause();return;}
   mp.start();scheduleSave();
  }
  publish();
 }
 void pause(){want=false;if(ready){mp.pause();checkpoint();}publish();}
 void toggle(){
  interrupted=false;
  if(songs.isEmpty()){if(root!=null)scan(root,true);}
  else if(mp==null){if(single)load(0,0);else scan(root,true);}
  else if(want){pause();audio.abandonAudioFocusRequest(focus);}else start();
 }
 void save(){
  scheduleSave();
  if(ready&&!single&&root!=null)prefs.edit().putString("root",root.toString()).putString("song",songs.get(index).uri.toString()).putInt("ms",position).apply();
 }
 void checkpoint(){if(ready){position=mp.getCurrentPosition();save();}}
 public void onDestroy(){
  unregisterReceiver(screenOff);generation++;worker.shutdownNow();redraw=null;
  checkpoint();release();ui.removeCallbacksAndMessages(null);audio.abandonAudioFocusRequest(focus);
  session.release();getSystemService(NotificationManager.class).cancel(42);super.onDestroy();
 }
}
