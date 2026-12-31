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
 Handler ui=new Handler(Looper.getMainLooper());
 TextView title,folder,time,play,choose;
 SeekBar bar;
 Playback engine;
 Uri pending;
 boolean drag;
 final ServiceConnection connection=new ServiceConnection(){
  public void onServiceConnected(ComponentName n,IBinder b){
   engine=((Playback.Link)b).get();engine.redraw=Player.this::render;
   if(pending!=null){select(pending);pending=null;}
   receiveAudio();continuePlayback();render();
  }
  public void onServiceDisconnected(ComponentName n){engine=null;}
 };
 void render(){
  if(engine==null)return;
  title.setText(engine.name);folder.setText(engine.directory);
  play.setText(engine.want?"Ⅱ":"▶");bar.setMax(Math.max(1,engine.duration));
  bar.setProgress(engine.position);clock(engine.position);
 }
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
   v.setOnClickListener(view->{if(engine!=null)action.onClick(view);});v.setFocusable(true);
  }
  return v;
 }
 protected void onCreate(Bundle b){
  super.onCreate(b);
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
   public void onStopTrackingTouch(SeekBar s){drag=false;if(engine!=null)engine.seek(s.getProgress());}
   public void onProgressChanged(SeekBar s,int n,boolean user){if(user)clock(n);}
  });
  r=row(main,1.65f);
  label(r,"│◀",1,42,v->engine.step(-1)).setContentDescription("Предыдущий трек");
  play=label(r,"▶",1.35f,52,v->{if(engine.root==null&&engine.songs.isEmpty())settings();else engine.toggle();});play.setBackgroundTintList(android.content.res.ColorStateList.valueOf(GREEN));play.setTextColor(BG);
  label(r,"▶│",1,42,v->engine.step(1)).setContentDescription("Следующий трек");
  r=row(main,1.15f);
  label(r,"‹  Папка",1,29,v->engine.jump(-1));label(r,"Папка  ›",1,29,v->engine.jump(1));
  bindService(new Intent(this,Playback.class),connection,BIND_AUTO_CREATE);
 }
 protected void onNewIntent(Intent intent){
  super.onNewIntent(intent);setIntent(intent);receiveAudio();
 }
 void receiveAudio(){
  Intent intent=getIntent();
  if(engine==null||!Intent.ACTION_VIEW.equals(intent.getAction()))return;
  Uri uri=intent.getData();
  setIntent(new Intent(this,Player.class));
  if(uri!=null&&"content".equals(uri.getScheme())&&intent.getType()!=null&&intent.getType().startsWith("audio/"))
   engine.external(uri);
 }
 void defaults(){
  new AlertDialog.Builder(this).setTitle("Плеер по умолчанию")
   .setMessage("В настройках Android выберите «Музыка» → «Автоплеер». Если пункта «Музыка» нет, откройте MP3 в файловом менеджере и выберите «Автоплеер» → «Всегда». Если сразу запускается другой плеер, сначала сбросьте его настройки по умолчанию.")
   .setPositiveButton("Открыть настройки",(d,i)->{
    for(String action:new String[]{android.provider.Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS,
      android.provider.Settings.ACTION_MANAGE_APPLICATIONS_SETTINGS,android.provider.Settings.ACTION_SETTINGS}){
     try{startActivity(new Intent(action));return;}catch(Exception ignored){}
    }
    Toast.makeText(this,"Прошивка не открывает настройки",1).show();
   }).setNegativeButton("Закрыть",null).show();
 }
 void settings(){
  LinearLayout box=new LinearLayout(this);box.setOrientation(1);box.setBackgroundColor(BG);
  AlertDialog d=new AlertDialog.Builder(this).setTitle("Настройки")
    .setNegativeButton("Закрыть",null).create();
  TextView info=new TextView(this);info.setTextSize(19);info.setTextColor(GREEN);
  info.setPadding(dp(16),dp(10),dp(16),dp(10));
  info.setText("Общая папка — "+(engine.root==null?"не выбрана":DocumentsContract.getTreeDocumentId(engine.root)));
  box.addView(info);
  for(int i=0;i<3;i++){
   LinearLayout line=new LinearLayout(this);box.addView(line,new LinearLayout.LayoutParams(-1,dp(66)));
   if(i==0)label(line,"Выбрать общую папку",1,22,v->{d.dismiss();pick();});
   else if(i==1)label(line,"Плеер по умолчанию",1,22,v->{d.dismiss();defaults();});
   else label(line,"Обновить · v1.7",1,22,v->{d.dismiss();update();});
  }
  ScrollView scroll=new ScrollView(this);scroll.addView(box);d.setView(scroll);d.show();
 }
 void showFolders(){
  if(engine.single&&engine.root!=null){engine.scan(engine.root,true);return;}
  if(engine.folders.isEmpty()){settings();return;}
  FolderTree root=new FolderTree("Общая папка",null),current=root;
  for(int i=0;i<engine.folders.size();i++){
   int first=engine.folders.get(i);
   FolderTree item=root.add(engine.songs.get(first).folder,first);
   if(i==engine.group)current=item;
  }
  Dialog dialog=new Dialog(this,android.R.style.Theme_Material_NoActionBar);
  LinearLayout box=new LinearLayout(this);box.setOrientation(1);box.setBackgroundColor(BG);
  LinearLayout top=new LinearLayout(this);box.addView(top,new LinearLayout.LayoutParams(-1,dp(66)));
  ListView list=new ListView(this);box.addView(list,new LinearLayout.LayoutParams(-1,0,1));
  class Browser extends BaseAdapter {
   FolderTree level;
   ArrayList<FolderTree> items=new ArrayList<>();
   TextView up=label(top,"↑ Вверх",1,22,v->back());
   TextView heading=label(top,"",2,23,null);
   TextView close=label(top,"Закрыть",1,22,v->dialog.dismiss());
   void back(){if(level.parent==null)dialog.dismiss();else open(level.parent);}
   void open(FolderTree node){
    level=node;items.clear();
    if(node.first>=0)items.add(node);
    items.addAll(node.children.values());
    heading.setText(node.name);heading.setTextColor(GREEN);
    up.setEnabled(node.parent!=null);up.setAlpha(node.parent==null?.35f:1f);
    notifyDataSetChanged();list.setSelection(0);
   }
   public int getCount(){return items.size();}
   public FolderTree getItem(int i){return items.get(i);}
   public long getItemId(int i){return i;}
   public View getView(int i,View unused,ViewGroup parent){
    FolderTree item=getItem(i);
    LinearLayout line=new LinearLayout(Player.this);
    line.setLayoutParams(new AbsListView.LayoutParams(-1,dp(74)));
    boolean here=item==level;
    View.OnClickListener listen=v->{
     dialog.dismiss();
     if(engine!=null&&(engine.mp==null||engine.folders.get(engine.group)!=item.first))
      engine.load(item.first,0);
    };
    if(here){
     TextView t=label(line,item.first==engine.folders.get(engine.group)&&engine.mp!=null?
      "Текущий альбом · Вернуться":"▶  Слушать эту папку",1,22,listen);
     t.setTextColor(GREEN);
    }else{
     boolean leaf=item.children.isEmpty();
     TextView t=label(line,(leaf?"▶   ":"›   ")+item.name,3,23,leaf?listen:v->open(item));
     t.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);t.setPadding(dp(18),0,dp(8),0);
     if(!leaf&&item.first>=0)label(line,"▶ Слушать",1,21,listen).setTextColor(GREEN);
    }
    return line;
   }
  }
  Browser browser=new Browser();list.setAdapter(browser);
  browser.open(current.children.isEmpty()&&current.parent!=null?current.parent:current);
  dialog.setContentView(box);
  dialog.setOnKeyListener((d,key,event)->{
   if(key!=KeyEvent.KEYCODE_BACK)return false;
   if(event.getAction()==KeyEvent.ACTION_UP)browser.back();
   return true;
  });
  dialog.show();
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
  if(engine==null)pending=u;else select(u);
 }
 void select(Uri u){engine.scan(u,u.toString().equals(engine.prefs.getString("root","")));}
 String fmt(int n){return n/60000+":"+(n/1000%60<10?"0":"")+n/1000%60;}
 void clock(int n){time.setText(fmt(n)+" / "+fmt(bar.getMax()));}
 Runnable tick=new Runnable(){
  public void run(){
   if(engine!=null&&engine.ready&&!drag){
    int n=engine.mp.getCurrentPosition();bar.setProgress(n);clock(n);
   }
   ui.postDelayed(this,1000);
  }
 };
 boolean visible;
 void continuePlayback(){
  if(visible&&engine!=null&&engine.mp!=null&&!engine.want&&!engine.interrupted)engine.start();
 }
 protected void onStart(){super.onStart();visible=true;continuePlayback();ui.post(tick);}
 protected void onPause(){if(engine!=null)engine.checkpoint();super.onPause();}
 protected void onStop(){visible=false;ui.removeCallbacks(tick);if(engine!=null)engine.checkpoint();super.onStop();}
 protected void onDestroy(){if(engine!=null)engine.redraw=null;unbindService(connection);super.onDestroy();}
}
