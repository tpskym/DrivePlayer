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

public class Player extends Activity {
 static final int BG=0xff0c151f, PANEL=0xff203345, GREEN=0xff62e3bc;
 static class Song {
  String folder,name; Uri uri;
  Song(String f,String n,Uri u){folder=f;name=n;uri=u;}
 }
 ArrayList<Song> songs=new ArrayList<>();
 ArrayList<Integer> folders=new ArrayList<>();
 SharedPreferences prefs;
 Handler ui=new Handler(Looper.getMainLooper());
 ExecutorService worker=Executors.newSingleThreadExecutor();
 TextView title,folder,time,play,choose;
 SeekBar bar;
 volatile int generation; int index,group,failed,position;
 boolean ready,want,drag,interrupted;
 MediaPlayer mp;
 AudioManager audio;
 AudioFocusRequest focus;
 Uri root;
 int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
 LinearLayout row(LinearLayout parent,float weight){
  LinearLayout r=new LinearLayout(this);
  parent.addView(r,new LinearLayout.LayoutParams(-1,0,weight));return r;
 }
 TextView label(LinearLayout r,String s,float w,int size,View.OnClickListener action){
  TextView v=new TextView(this);
  v.setSingleLine();v.setEllipsize(android.text.TextUtils.TruncateAt.END);
  v.setGravity(Gravity.CENTER);v.setTextColor(0xfff3f8ff);v.setText(s);
  v.setAutoSizeTextTypeUniformWithConfiguration(16,size,1,2);
  LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,-1,w);
  p.setMargins(dp(4),dp(4),dp(4),dp(4));r.addView(v,p);
  if(action!=null){
   GradientDrawable d=new GradientDrawable();d.setColor(PANEL);d.setCornerRadius(dp(14));
   v.setBackground(new android.graphics.drawable.RippleDrawable(android.content.res.ColorStateList.valueOf(0x55ffffff),d,null));
   v.setOnClickListener(action);v.setFocusable(true);
  }
  return v;
 }
 static final long SAVE_INTERVAL_MS=15_000L;
 final Runnable periodicSave=()->{
  if(ready&&want&&mp.isPlaying()){
   if(!drag)checkpoint();
   else scheduleSave();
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
 protected void onCreate(Bundle b){
  super.onCreate(b);
  prefs=getSharedPreferences("resume",0);
  audio=getSystemService(AudioManager.class);
  focus=new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN).setOnAudioFocusChangeListener(change->{
   if(change<0){boolean resume=want||interrupted;pause();interrupted=change!=-1&&resume;}
   else if(interrupted){interrupted=false;start();}
  }).build();
  getWindow().setStatusBarColor(BG);getWindow().setNavigationBarColor(BG);
  LinearLayout main=new LinearLayout(this);main.setOrientation(1);main.setBackgroundColor(BG);
  main.setPadding(dp(6),0,dp(6),dp(4));setContentView(main);
  LinearLayout r=row(main,1);
  folder=label(r,"Автоплеер",1.55f,26,null);folder.setTextColor(GREEN);
  choose=label(r,"Выбрать папку",1,24,v->showFolders());
  label(r,"Настройки",.86f,22,v->settings());
  title=label(row(main,1.15f),"Укажите общую папку в настройках",1,36,null);
  r=row(main,.83f);
  bar=new SeekBar(this);bar.setProgressTintList(android.content.res.ColorStateList.valueOf(GREEN));
  bar.setThumbTintList(android.content.res.ColorStateList.valueOf(GREEN));
  r.addView(bar,new LinearLayout.LayoutParams(0,-1,2.4f));
  time=label(r,"0:00 / 0:00",1,22,null);
  bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
   public void onStartTrackingTouch(SeekBar s){drag=true;}
   public void onStopTrackingTouch(SeekBar s){drag=false;if(ready){position=s.getProgress();mp.seekTo(position,MediaPlayer.SEEK_CLOSEST);save();}}
   public void onProgressChanged(SeekBar s,int n,boolean user){if(user)clock(n);}
  });
  r=row(main,1.65f);
  label(r,"│◀",1,42,v->step(-1)).setContentDescription("Предыдущий трек");
  play=label(r,"▶",1.35f,52,v->toggle());play.setBackgroundTintList(android.content.res.ColorStateList.valueOf(GREEN));play.setTextColor(BG);
  label(r,"▶│",1,42,v->step(1)).setContentDescription("Следующий трек");
  r=row(main,1.15f);
  label(r,"‹  Папка",1,29,v->jump(-1));label(r,"Папка  ›",1,29,v->jump(1));
  String saved=prefs.getString("root",null);
  if(saved!=null)scan(Uri.parse(saved),true);
  registerReceiver(screenOff,new IntentFilter(Intent.ACTION_SCREEN_OFF));
  ui.post(tick);
 }
 void settings(){
  LinearLayout box=new LinearLayout(this);box.setOrientation(1);box.setBackgroundColor(BG);
  AlertDialog d=new AlertDialog.Builder(this).setTitle("Настройки")
    .setNegativeButton("Закрыть",null).create();
  TextView info=new TextView(this);info.setTextSize(19);info.setTextColor(GREEN);
  info.setPadding(dp(16),dp(10),dp(16),dp(10));
  info.setText("Общая папка — "+(root==null?"не выбрана":DocumentsContract.getTreeDocumentId(root)));
  box.addView(info);
  for(int i=0;i<2;i++){
   LinearLayout line=new LinearLayout(this);box.addView(line,new LinearLayout.LayoutParams(-1,dp(66)));
   if(i==0)label(line,"Выбрать общую папку",1,22,v->{d.dismiss();pick();});
   else label(line,"Обновить · v1.2",1,22,v->{d.dismiss();update();});
  }
  ScrollView scroll=new ScrollView(this);scroll.addView(box);d.setView(scroll);d.show();
 }
 void showFolders(){
  if(folders.isEmpty()){settings();return;}
  ListView list=new ListView(this);
  list.setBackgroundColor(BG);
  list.setAdapter(new BaseAdapter(){
   public int getCount(){return folders.size();}
   public Object getItem(int i){return songs.get(folders.get(i)).folder;}
   public long getItemId(int i){return i;}
   public View getView(int i,View recycled,ViewGroup parent){
    TextView t=recycled==null?new TextView(Player.this):(TextView)recycled;
    String path=(String)getItem(i);
    t.setText((i+1)+"   "+(path.isEmpty()?"Основная папка":path.substring(1).replace("/","  ›  ")));
    t.setTextSize(23);t.setGravity(Gravity.CENTER_VERTICAL);
    t.setPadding(dp(18),dp(10),dp(18),dp(10));t.setMinHeight(dp(64));
    t.setTextColor(i==group?GREEN:0xffffffff);
    return t;
   }
  });
  AlertDialog dialog=new AlertDialog.Builder(this).setTitle("Папки с музыкой")
   .setView(list).setNegativeButton("Закрыть",null).create();
  list.setOnItemClickListener((parent,v,i,id)->{
   dialog.dismiss();if(i!=group||mp==null)load(folders.get(i),0);
  });
  dialog.show();list.setSelection(group);
 }
 void update(){
  if(Build.VERSION.SDK_INT>=33&&checkSelfPermission("android.permission.POST_NOTIFICATIONS")!=0){
   requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"},7);return;
  }
  Update.begin(this);
 }
 public void onRequestPermissionsResult(int code,String[] names,int[] results){
  super.onRequestPermissionsResult(code,names,results);
  if(code==7)Update.begin(this);
 }
 void pick(){
  try{startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION),1);}
  catch(ActivityNotFoundException e){title.setText("Нет системного выбора папок");}
 }
 protected void onActivityResult(int request,int result,Intent data){
  super.onActivityResult(request,result,data);
  if(result!=RESULT_OK||data==null||data.getData()==null)return;
  Uri u=data.getData();
  try{getContentResolver().takePersistableUriPermission(u,Intent.FLAG_GRANT_READ_URI_PERMISSION);}
  catch(Exception e){Toast.makeText(this,"После перезапуска выберите папку снова",1).show();}
  scan(u,u.toString().equals(prefs.getString("root","")));
 }
 void scan(Uri u,boolean restore){scan(u,restore,restore?4:0);}
 void scan(Uri u,boolean restore,int retries){
  int token=++generation;
  checkpoint();release();songs.clear();folders.clear();root=u;failed=0;interrupted=false;
  title.setText("Поиск музыки…");folder.setText("Автоплеер");time.setText("");bar.setProgress(0);
  worker.execute(()->{
   ArrayList<Song> list=new ArrayList<>();
   ArrayDeque<String[]> todo=new ArrayDeque<>();HashSet<String> seen=new HashSet<>();
   String id=DocumentsContract.getTreeDocumentId(u);
   todo.add(new String[]{id,""});
   while(token==generation&&!todo.isEmpty()&&!Thread.currentThread().isInterrupted()){
    String[] dir=todo.remove();if(!seen.add(dir[0]))continue;
    try(Cursor c=getContentResolver().query(DocumentsContract.buildChildDocumentsUriUsingTree(u,dir[0]),
      new String[]{COLUMN_DOCUMENT_ID,COLUMN_DISPLAY_NAME,COLUMN_MIME_TYPE},null,null,null)){
     while(token==generation&&c!=null&&c.moveToNext()){
      String key=c.getString(0),name=c.getString(1),type=c.getString(2);
      if(name==null||key==null)continue;
      if(MIME_TYPE_DIR.equals(type))todo.add(new String[]{key,dir[1]+"/"+name});
      else if(formats.contains(name.substring(name.lastIndexOf('.')+1).toLowerCase(Locale.ROOT)))
       list.add(new Song(dir[1],name,DocumentsContract.buildDocumentUriUsingTree(u,key)));
     }
    }catch(RuntimeException ignored){}
   }
   list.sort((a,b)->{int n=a.folder.compareTo(b.folder);return n==0?a.name.compareToIgnoreCase(b.name):n;});
   ui.post(()->{
    if(token!=generation)return;
    if(list.isEmpty()&&retries>0){
     title.setText("Ожидание накопителя…");
     ui.postDelayed(()->{if(token==generation)scan(u,true,retries-1);},3000);
     return;
    }
    if(list.isEmpty()){title.setText("Нет музыки или нет доступа");play.setText("▶");return;}
    songs=list;int selected=0,offset=0;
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
 static final Set<String> formats=new HashSet<>(Arrays.asList("mp3","wav","flac","m4a","aac","ogg","opus","amr","mp4a","oga"));
 void step(int d){if(!songs.isEmpty()){failed=0;load(index+d,0);}}
 void jump(int d){if(!folders.isEmpty()){failed=0;load(folders.get(Math.floorMod(group+d,folders.size())),0);}}
 void release(){
  ui.removeCallbacks(periodicSave);ready=want=false;if(mp!=null){mp.release();mp=null;}play.setText("▶");
 }
 void load(int i,int offset){
  release();interrupted=false;want=true;position=offset;
  index=Math.floorMod(i,songs.size());Song s=songs.get(index);
  int g=Collections.binarySearch(folders,index);group=g>=0?g:-g-2;
  String path=s.folder;
  folder.setText((group+1)+" / "+folders.size()+"   "+(path.isEmpty()?"Основная папка":path.substring(path.lastIndexOf('/')+1)));
  title.setText(s.name);bar.setProgress(0);time.setText("…");play.setText("Ⅱ");
  MediaPlayer p=mp=new MediaPlayer();
  p.setOnErrorListener((m,a,b)->{error(m);return true;});
  p.setOnCompletionListener(m->{if(mp==m&&ready)step(1);});
  p.setOnPreparedListener(m->{
   if(mp!=m)return;
   bar.setMax(Math.max(1,m.getDuration()));
   if(position>=bar.getMax())position=0;
   if(position>0){
    m.setOnSeekCompleteListener(q->{if(mp==q){q.setOnSeekCompleteListener(null);prepared();}});
    m.seekTo(position,MediaPlayer.SEEK_CLOSEST);
   }else prepared();
  });
  try{p.setDataSource(this,s.uri);p.prepareAsync();}catch(Exception e){error(p);}
 }
 void prepared(){failed=0;ready=true;save();clock(position);if(want)start();}
 void error(MediaPlayer p){
  if(mp!=p)return;
  release();
  if(++failed>=Math.min(10,songs.size())){title.setText("Проверьте накопитель или формат");return;}
  int token=generation;
  ui.postDelayed(()->{if(token==generation&&mp==null)load(index+1,0);},180);
 }
 void start(){
  want=true;
  if(ready){
   if(audio.requestAudioFocus(focus)!=AudioManager.AUDIOFOCUS_REQUEST_GRANTED){pause();return;}
   mp.start();scheduleSave();
  }
  play.setText("Ⅱ");
 }
 void pause(){want=false;if(ready){mp.pause();checkpoint();}play.setText("▶");}
 void toggle(){
  interrupted=false;
  if(songs.isEmpty()){if(root==null)settings();else scan(root,true);}
  else if(mp==null)scan(root,true);
  else if(want){pause();audio.abandonAudioFocusRequest(focus);}else start();
 }
 void save(){
  scheduleSave();
  if(ready)prefs.edit().putString("root",root.toString()).putString("song",songs.get(index).uri.toString()).putInt("ms",position).apply();
 }
 void checkpoint(){if(ready){position=mp.getCurrentPosition();save();}}
 String fmt(int n){return n/60000+":"+(n/1000%60<10?"0":"")+n/1000%60;}
 void clock(int n){time.setText(fmt(n)+" / "+fmt(bar.getMax()));}
 Runnable tick=new Runnable(){
  public void run(){
   if(ready&&!drag){
    position=mp.getCurrentPosition();bar.setProgress(position);clock(position);
   }
   ui.postDelayed(this,1000);
  }
 };
 protected void onPause(){checkpoint();super.onPause();}
 protected void onStop(){checkpoint();super.onStop();}
 protected void onDestroy(){unregisterReceiver(screenOff);generation++;worker.shutdownNow();ui.removeCallbacksAndMessages(null);checkpoint();release();audio.abandonAudioFocusRequest(focus);super.onDestroy();}
}
