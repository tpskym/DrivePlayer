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
   render();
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
  play=label(r,"▶",1.35f,52,v->{if(engine.root==null)settings();else engine.toggle();});play.setBackgroundTintList(android.content.res.ColorStateList.valueOf(GREEN));play.setTextColor(BG);
  label(r,"▶│",1,42,v->engine.step(1)).setContentDescription("Следующий трек");
  r=row(main,1.15f);
  label(r,"‹  Папка",1,29,v->engine.jump(-1));label(r,"Папка  ›",1,29,v->engine.jump(1));
  bindService(new Intent(this,Playback.class),connection,BIND_AUTO_CREATE);
 }
 void settings(){
  LinearLayout box=new LinearLayout(this);box.setOrientation(1);box.setBackgroundColor(BG);
  AlertDialog d=new AlertDialog.Builder(this).setTitle("Настройки")
    .setNegativeButton("Закрыть",null).create();
  TextView info=new TextView(this);info.setTextSize(19);info.setTextColor(GREEN);
  info.setPadding(dp(16),dp(10),dp(16),dp(10));
  info.setText("Общая папка — "+(engine.root==null?"не выбрана":DocumentsContract.getTreeDocumentId(engine.root)));
  box.addView(info);
  for(int i=0;i<2;i++){
   LinearLayout line=new LinearLayout(this);box.addView(line,new LinearLayout.LayoutParams(-1,dp(66)));
   if(i==0)label(line,"Выбрать общую папку",1,22,v->{d.dismiss();pick();});
   else label(line,"Обновить · v1.2",1,22,v->{d.dismiss();update();});
  }
  ScrollView scroll=new ScrollView(this);scroll.addView(box);d.setView(scroll);d.show();
 }
 void showFolders(){
  if(engine.folders.isEmpty()){settings();return;}
  ListView list=new ListView(this);
  list.setBackgroundColor(BG);
  list.setAdapter(new BaseAdapter(){
   public int getCount(){return engine.folders.size();}
   public Object getItem(int i){return engine.songs.get(engine.folders.get(i)).folder;}
   public long getItemId(int i){return i;}
   public View getView(int i,View recycled,ViewGroup parent){
    TextView t=recycled==null?new TextView(Player.this):(TextView)recycled;
    String path=(String)getItem(i);
    t.setText((i+1)+"   "+(path.isEmpty()?"Основная папка":path.substring(1).replace("/","  ›  ")));
    t.setTextSize(23);t.setGravity(Gravity.CENTER_VERTICAL);
    t.setPadding(dp(18),dp(10),dp(18),dp(10));t.setMinHeight(dp(64));
    t.setTextColor(i==engine.group?GREEN:0xffffffff);
    return t;
   }
  });
  AlertDialog dialog=new AlertDialog.Builder(this).setTitle("Папки с музыкой")
   .setView(list).setNegativeButton("Закрыть",null).create();
  list.setOnItemClickListener((parent,v,i,id)->{
   dialog.dismiss();if(i!=engine.group||engine.mp==null)engine.load(engine.folders.get(i),0);
  });
  dialog.show();list.setSelection(engine.group);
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
 protected void onStart(){super.onStart();ui.post(tick);}
 protected void onPause(){if(engine!=null)engine.checkpoint();super.onPause();}
 protected void onStop(){ui.removeCallbacks(tick);if(engine!=null)engine.checkpoint();super.onStop();}
 protected void onDestroy(){if(engine!=null)engine.redraw=null;unbindService(connection);super.onDestroy();}
}
