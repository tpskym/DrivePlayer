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
 boolean foreground,restorePaused;
 Runnable redraw;
 void refresh(){if(redraw!=null)redraw.run();}
 public int onStartCommand(Intent intent,int flags,int id){
  String action=intent==null?null:intent.getAction();
  if(intent==null)checkWake(true);
  if(intent==null&&mp==null){
   if(root==null){stopSelf();return START_NOT_STICKY;}
   restorePaused=redraw==null&&prefs.getBoolean("paused",false);
   Notification restoring=new Notification.Builder(this,"music")
    .setSmallIcon(android.R.drawable.ic_media_play).setContentTitle("Автоплеер")
    .setContentText("Восстановление очереди…").setOnlyAlertOnce(true).build();
   startForeground(42,restoring);foreground=true;
  }
  if("stop".equals(action)){if(want)pause();interrupted=false;hide();return START_NOT_STICKY;}
  if("prev".equals(action))step(-1);
  if("next".equals(action))step(1);
  if("toggle".equals(action))toggle();
  return START_STICKY;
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
    .addAction(android.R.drawable.ic_menu_close_clear_cancel,"Остановить",action("stop"))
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
  // Keep the session available on pause. MediaPlayer releases its wake lock when paused.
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
 boolean waitingForWake;
 void checkWake(boolean restarted){
  if(!getSystemService(PowerManager.class).isInteractive()){
   waitingForWake|=restarted;
   return;
  }
  long off=prefs.getLong("screenOffAt",-1);
  prefs.edit().remove("screenOffAt").apply();
  if(WakePolicy.shouldReturn(off,SystemClock.elapsedRealtime(),restarted||waitingForWake))
   HomeReturn.schedule(this);
  waitingForWake=false;
 }
 final BroadcastReceiver screenOff=new BroadcastReceiver(){
  public void onReceive(Context context,Intent intent){
   String action=intent.getAction();
   if(Intent.ACTION_SCREEN_OFF.equals(action)||Intent.ACTION_SHUTDOWN.equals(action)){
    HomeReturn.cancel();waitingForWake=false;checkpoint();
    prefs.edit().putLong("screenOffAt",SystemClock.elapsedRealtime()).apply();
   }else if(Intent.ACTION_SCREEN_ON.equals(action)){
    checkWake(false);
   }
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
   public void onStop(){if(want)toggle();interrupted=false;hide();}
  });
  prefs=getSharedPreferences("resume",0);
  shuffled=prefs.getBoolean("shuffle",false);
  audio=getSystemService(AudioManager.class);
  focus=new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN).setOnAudioFocusChangeListener(change->{
   if(change<0){boolean resume=want||interrupted;interrupted=change!=-1&&resume;pause();}
   else if(interrupted){interrupted=false;start();}
  }).build();
  IntentFilter screens=new IntentFilter(Intent.ACTION_SCREEN_OFF);
  screens.addAction(Intent.ACTION_SCREEN_ON);screens.addAction(Intent.ACTION_SHUTDOWN);
  registerReceiver(screenOff,screens);
  String saved=prefs.getString("root",null);
  if(saved!=null)scan(Uri.parse(saved),true);
 }
 boolean single;
 void external(Uri uri){
  if("local.drive.player.update".equals(uri.getAuthority()))return;
  clearHistory();selectScope(null);
  for(int i=0;i<songs.size();i++){
   if(uri.equals(songs.get(i).uri)){order=shuffled&&!single?newOrder(i,true):null;load(i,0);return;}
  }
  checkpoint();generation++;release();songs.clear();folders.clear();single=true;order=null;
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
  clearHistory();lastFirst.clear();
  int token=++generation;
  if(!restore)restorePaused=false;
  checkpoint();single=false;release();songs.clear();folders.clear();order=null;root=u;failed=0;interrupted=false;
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
   list.sort((a,b)->{int n=FolderTree.comparePaths(a.folder,b.folder);return n==0?a.name.compareToIgnoreCase(b.name):n;});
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
    boolean found=last.equals(songs.get(selected).uri.toString());
    selectScope(restore?prefs.getString("mixFolder",null):"");
    if(!found&&scope.path!=null)selected=folders.get(scope.start);
    restoreOrder(selected,found);
    load(order==null?selected:order.current(),offset);
   });
  });
 }
 FolderTree.Scope scope=new FolderTree.Scope(null,0,0);
 void selectScope(String path){
  scope=FolderTree.scope(path,folders.size(),i->songs.get(folders.get(i)).folder);
 }
 int mixEnd(int g){return endOf(scope.limit(g)-1);}
 void playSelection(FolderTree node){
  int first=node.startTrack();
  boolean same=node.path.equals(scope.path);
  selectScope(node.path);
  if(mp!=null&&(same||!shuffled||node.children.isEmpty())&&group>=scope.start&&group<scope.end){
   if(!same){
    clearHistory();
    order=shuffled?newOrder(index,true):null;
    if(ready)checkpoint();
   }
   if(!want)toggle();
   refresh();return;
  }
  chooseFolder(first);
 }
 boolean shuffled;
 final Random random=new Random();
 FolderOrder order,previousOrder,forwardOrder;
 final Map<Integer,Integer> lastFirst=new HashMap<>();
 void clearHistory(){previousOrder=null;forwardOrder=null;}
 FolderOrder fresh(int g){
  g=scope.first(g);
  int first=folders.get(g),end=mixEnd(g),n=end-first;
  Integer old=lastFirst.get(g);
  int anchor=-1;
  if(n>1&&old!=null)anchor=first+Math.floorMod(old-first+1+random.nextInt(n-1),n);
  FolderOrder result=new FolderOrder(first,end,random.nextLong(),anchor);
  lastFirst.put(g,result.current());
  return result;
 }
 int groupOf(int track){
  int i=Collections.binarySearch(folders,track);
  return i>=0?i:-i-2;
 }
 int endOf(int g){return g+1<folders.size()?folders.get(g+1):songs.size();}
 FolderOrder newOrder(int track,boolean keep){
  int g=groupOf(track);
  return new FolderOrder(folders.get(scope.first(g)),mixEnd(g),random.nextLong(),keep?track:-1);
 }
 void toggleShuffle(){
  clearHistory();shuffled=!shuffled;
  order=shuffled&&!single&&mp!=null?newOrder(index,true):null;
  prefs.edit().putBoolean("shuffle",shuffled).remove("orderSong").apply();
  if(order!=null)lastFirst.put(scope.first(group),order.tracks[0]);
  if(ready)checkpoint();
  refresh();
 }
 void restoreOrder(int track,boolean restored){
  order=null;
  if(!shuffled||single)return;
  String key=songs.get(track).uri.toString();
  if(restored&&key.equals(prefs.getString("orderSong",""))){
   int g=groupOf(track),start=folders.get(scope.first(g)),end=mixEnd(g);
   if(prefs.getInt("orderCount",0)==end-start){
    int anchor=prefs.getInt("orderAnchor",-1);
    order=new FolderOrder(start,end,prefs.getLong("orderSeed",0),anchor<0?-1:start+anchor);
    order.cursor=order.find(track);
   }
  }
  if(order==null)order=newOrder(track,restored);
  lastFirst.put(scope.first(groupOf(track)),order.tracks[0]);
 }
 void chooseFolder(int first){
  clearHistory();order=shuffled&&!single?fresh(groupOf(first)):null;
  load(order==null?first:order.current(),0);
 }
 int advance(int direction){
  if(!shuffled||single)return Math.floorMod(index+direction,songs.size());
  if(order==null||order.current()!=index)order=newOrder(index,true);
  if(direction>0&&order.last()){
   previousOrder=order;
   int target=scope.limit(group)%folders.size();
   if(forwardOrder!=null&&forwardOrder.first==folders.get(target))order=forwardOrder;
   else order=order.tracks.length==songs.size()?order.newRound(random):fresh(target);
   forwardOrder=null;order.cursor=0;
   return order.current();
  }
  if(direction<0&&order.cursor==0){
   forwardOrder=order;
   int target=scope.first(FolderTree.neighbor(scope.first(group),-1,folders.size()));
   if(previousOrder!=null&&previousOrder.first==folders.get(target))order=previousOrder;
   else order=fresh(target);
   previousOrder=null;order.cursor=order.tracks.length-1;
   return order.current();
  }
  return order.advance(direction);
 }
 void step(int d){if(!songs.isEmpty())load(advance(d),0);}
 void jump(int d){
  if(!folders.isEmpty()){
   selectScope(null);
   chooseFolder(folders.get(FolderTree.neighbor(group,d,folders.size())));
  }
 }
 void release(){
  ui.removeCallbacks(periodicSave);ready=want=false;if(mp!=null){mp.release();mp=null;}
 }
 void load(int i,int offset){
  failed=0;attempt(i,offset);
 }
 int attemptId;
 void attempt(int i,int offset){
  attemptId++;
  release();interrupted=false;want=!restorePaused;restorePaused=false;position=offset;
  index=Math.floorMod(i,songs.size());Song s=songs.get(index);
  group=groupOf(index);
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
  int next;
  if(shuffled&&!single){
   if(order==null)order=newOrder(index,true);
   failed++;
   next=failed>=songs.size()?-1:advance(1);
  }else next=Library.next(index,++failed,songs.size());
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
  if(!ready||single||root==null)return;
  String key=songs.get(index).uri.toString();
  SharedPreferences.Editor state=prefs.edit().putString("root",root.toString()).putString("song",key).putInt("ms",position);
  state.putBoolean("paused",!want).putString("mixFolder",scope.path);
  if(shuffled&&order!=null){
   state.putString("orderSong",key).putLong("orderSeed",order.seed)
    .putInt("orderCount",order.tracks.length)
    .putInt("orderAnchor",order.anchor<0?-1:order.anchor-order.first);
  }else state.remove("orderSong");
  state.apply();
 }
 void checkpoint(){if(ready){position=mp.getCurrentPosition();save();}}
 @Override public void onTaskRemoved(Intent intent){
  checkpoint();
  super.onTaskRemoved(intent);
 }
 public void onDestroy(){
  unregisterReceiver(screenOff);generation++;worker.shutdownNow();redraw=null;
  checkpoint();release();ui.removeCallbacksAndMessages(null);audio.abandonAudioFocusRequest(focus);
  session.release();getSystemService(NotificationManager.class).cancel(42);super.onDestroy();
 }
}
