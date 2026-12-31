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
  method=getSharedPreferences("controls",0).getInt("method",1);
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
  r.addView(bar,new LinearLayout.LayoutParams(0,-1,1.9f));
  time=label(r,"0:00 / 0:00",.95f,21,null);
  label(r,"Приложения",1.08f,22,v->showApps()).setTextColor(GREEN);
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
  label(r,"‹  Папка",1,29,v->engine.jump(-1));
  night=label(r,"Ночь",.65f,24,v->toggleNight());night.setTextColor(GREEN);
  label(r,"Папка  ›",1,29,v->engine.jump(1));
  nightShade=getSharedPreferences("controls",0).getInt("nightShade",65);
  shade=new View(this);shade.setBackgroundColor(0xff000000);shade.setVisibility(View.GONE);
  shade.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
  addContentView(shade,new ViewGroup.LayoutParams(-1,-1));
  bindService(new Intent(this,Playback.class),connection,BIND_AUTO_CREATE);
 }
 protected void onNewIntent(Intent intent){
  super.onNewIntent(intent);closeApps();setIntent(intent);receiveAudio();
 }
 void receiveAudio(){
  Intent intent=getIntent();
  if(engine==null||!Intent.ACTION_VIEW.equals(intent.getAction()))return;
  Uri uri=intent.getData();
  setIntent(new Intent(this,Player.class));
  if(uri!=null&&"content".equals(uri.getScheme())&&intent.getType()!=null&&intent.getType().startsWith("audio/"))
   engine.external(uri);
 }
 boolean homeSelected(){
  Intent home=new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME);
  android.content.pm.ResolveInfo info=getPackageManager().resolveActivity(home,android.content.pm.PackageManager.MATCH_DEFAULT_ONLY);
  return info!=null&&info.activityInfo!=null&&getPackageName().equals(info.activityInfo.packageName);
 }
 void chooseHome(){
  if(Build.VERSION.SDK_INT>=29){
   try{
    android.app.role.RoleManager roles=getSystemService(android.app.role.RoleManager.class);
    String role=android.app.role.RoleManager.ROLE_HOME;
    if(roles!=null&&roles.isRoleAvailable(role)&&!roles.isRoleHeld(role)){
     startActivityForResult(roles.createRequestRoleIntent(role),21);return;
    }
   }catch(RuntimeException ignored){}
  }
  for(String action:new String[]{android.provider.Settings.ACTION_HOME_SETTINGS,
      android.provider.Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS,android.provider.Settings.ACTION_SETTINGS}){
   try{startActivity(new Intent(action));return;}catch(RuntimeException ignored){}
  }
  Toast.makeText(this,"Прошивка не открывает выбор главного экрана",1).show();
 }
 LinearLayout drawer;
 float downX,downY,volumeY;
 boolean tracking,consumed,volumeGesture;
 TextView night;
 View shade;
 int nightShade;
 boolean shadeChanged;
 final Runnable restoreNightLabel=()->night.setText(this.dim?"День":"Ночь");
 void saveShade(){
  if(!shadeChanged)return;
  getSharedPreferences("controls",0).edit().putInt("nightShade",nightShade).apply();
  shadeChanged=false;
 }
 void showShade(){
  shade.setAlpha(nightShade/100f);
  shade.setVisibility(dim?View.VISIBLE:View.GONE);
  shade.bringToFront();
 }
 boolean right,dim;
 float previous=-1f;
 int method;
 Toast notice;
 void feedback(String msg){
  if(notice!=null)notice.cancel();
  notice=Toast.makeText(this,msg,Toast.LENGTH_SHORT);notice.show();
 }
 void brightness(float level){
  WindowManager.LayoutParams p=getWindow().getAttributes();
  p.screenBrightness=level;getWindow().setAttributes(p);
 }
 void toggleNight(){
  if(!dim){previous=getWindow().getAttributes().screenBrightness;brightness(.01f);}
  else brightness(previous);
  dim=!dim;showShade();
  ui.removeCallbacks(restoreNightLabel);restoreNightLabel.run();
 }
 void changeVolume(float y,float density){
  int steps=Gestures.steps((volumeY-y)/density);
  if(steps==0)return;
  volumeY-=steps*32*density;
  if(right){
   if(dim){
    nightShade=Gestures.nightShade(nightShade,steps);shadeChanged=true;showShade();
    night.setText("−"+nightShade+"%");
    ui.removeCallbacks(restoreNightLabel);ui.postDelayed(restoreNightLabel,900);
    return;
   }
   float current=getWindow().getAttributes().screenBrightness;
   if(current<0)current=android.provider.Settings.System.getInt(getContentResolver(),"screen_brightness",128)/255f;
   float level=Gestures.brightness(current,steps);
   brightness(level);dim=false;night.setText("Ночь");
   feedback("Яркость "+Math.round(level*100)+" %");
  }else adjust(method,steps);
 }
 void adjust(int mode,int steps){
  AudioManager a=getSystemService(AudioManager.class);
  int music=AudioManager.STREAM_MUSIC;
  try{
   int before=a.getStreamVolume(music);
   if(mode==0){
    int value=Math.max(a.getStreamMinVolume(music),Math.min(a.getStreamMaxVolume(music),before+steps));
    a.setStreamVolume(music,value,AudioManager.FLAG_SHOW_UI);
   }else{
    int direction=steps>0?AudioManager.ADJUST_RAISE:AudioManager.ADJUST_LOWER;
    for(int i=0;i<Math.min(3,Math.abs(steps));i++){
     if(mode==1)a.adjustStreamVolume(music,direction,AudioManager.FLAG_SHOW_UI);
     else a.adjustVolume(direction,AudioManager.FLAG_SHOW_UI);
    }
   }
   if(a.isVolumeFixed())feedback("Android сообщает о фиксированной громкости");
  }catch(RuntimeException e){feedback("Громкость недоступна · "+e.getClass().getSimpleName());}
 }
 void diagnostics(){
  AudioManager a=getSystemService(AudioManager.class);
  Dialog d=new Dialog(this,android.R.style.Theme_Material_NoActionBar);
  LinearLayout box=new LinearLayout(this);box.setOrientation(1);box.setBackgroundColor(BG);
  LinearLayout head=new LinearLayout(this);box.addView(head,-1,dp(60));
  TextView info=label(head,"",3,22,null);info.setTextColor(GREEN);
  label(head,"Закрыть",1,21,v->d.dismiss());
  ScrollView scroll=new ScrollView(this);box.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
  LinearLayout body=new LinearLayout(this);body.setOrientation(1);scroll.addView(body);
  TextView hint=new TextView(this);hint.setTextSize(17);hint.setPadding(dp(12),dp(4),dp(12),dp(6));
  hint.setText(Build.MODEL+" · "+Build.HARDWARE+" · Android "+Build.VERSION.RELEASE+
   "\nНажмите штатные кнопки громкости и следите за цифрами. Проверьте способы, начиная с «−». Сохраните тот, который меняет звук.");
  body.addView(hint);
  String[] names={"1. Системная громкость","2. Пошаговая регулировка","3. Активный аудиопоток"};
  TextView[] buttons=new TextView[3];int[] chosen={method};
  Runnable highlight=()->{for(int j=0;j<3;j++){
   buttons[j].setText((chosen[0]==j?"✓  ":"")+names[j]);
   buttons[j].setTextColor(chosen[0]==j?GREEN:0xffffffff);
  }};
  for(int j=0;j<3;j++){
   final int k=j;
   LinearLayout line=new LinearLayout(this);body.addView(line,-1,dp(70));
   buttons[j]=label(line,names[j],3,21,v->{chosen[0]=k;highlight.run();});
   label(line,"−",1,36,v->{chosen[0]=k;highlight.run();adjust(k,-1);});
   label(line,"+",1,36,v->{chosen[0]=k;highlight.run();adjust(k,1);});
  }
  highlight.run();
  LinearLayout bottom=new LinearLayout(this);box.addView(bottom,-1,dp(60));
  label(bottom,"Сохранить способ",1,22,v->{
   method=chosen[0];getSharedPreferences("controls",0).edit().putInt("method",method).apply();
   feedback(names[method]);d.dismiss();
  }).setTextColor(GREEN);
  Runnable watch=new Runnable(){
   public void run(){
    if(!d.isShowing())return;
    int stream=AudioManager.STREAM_MUSIC;
    try{info.setText("Android   "+a.getStreamVolume(stream)+" / "+a.getStreamMaxVolume(stream)+
      "    Фиксированная: "+(a.isVolumeFixed()?"да":"нет"));}
    catch(RuntimeException e){info.setText("Нет данных Android");}
    ui.postDelayed(this,300);
   }
  };
  d.setOnDismissListener(x->ui.removeCallbacks(watch));d.setContentView(box);d.show();watch.run();
 }
 public boolean dispatchTouchEvent(MotionEvent event){
  int action=event.getActionMasked();
  if(action==MotionEvent.ACTION_UP||action==MotionEvent.ACTION_CANCEL)saveShade();
  float density=getResources().getDisplayMetrics().density;
  if(action==MotionEvent.ACTION_DOWN){
   consumed=volumeGesture=false;tracking=drawer==null&&engine!=null;
   downX=event.getX();right=Gestures.right(downX,getWindow().getDecorView().getWidth());volumeY=downY=event.getY();
   if(bar!=null){
    int[] at=new int[2];bar.getLocationOnScreen(at);
    float x=event.getRawX()-at[0],y=event.getRawY()-at[1];
    if(x>=0&&x<bar.getWidth()&&y>=0&&y<bar.getHeight())tracking=false;
   }
  }
  if(event.getPointerCount()>1){tracking=false;volumeGesture=false;}
  if(consumed){
   if(volumeGesture&&action==MotionEvent.ACTION_MOVE)changeVolume(event.getY(),density);
   return true;
  }
  if(tracking&&engine!=null&&(action==MotionEvent.ACTION_MOVE||action==MotionEvent.ACTION_UP)){
   int gesture=Gestures.direction((event.getX()-downX)/density,(event.getY()-downY)/density);
   if(gesture!=Gestures.NONE){
    consumed=true;tracking=false;
    MotionEvent cancel=MotionEvent.obtain(event);cancel.setAction(MotionEvent.ACTION_CANCEL);
    super.dispatchTouchEvent(cancel);cancel.recycle();
    if(gesture==Gestures.VOLUME){volumeGesture=true;changeVolume(event.getY(),density);if(action==MotionEvent.ACTION_UP)saveShade();}
    else engine.step(gesture==Gestures.NEXT?1:-1);
    return true;
   }
  }
  return super.dispatchTouchEvent(event);
 }
 void closeApps(){
  if(drawer==null)return;
  ((ViewGroup)drawer.getParent()).removeView(drawer);drawer=null;
 }
 public void onBackPressed(){
  if(drawer!=null){closeApps();return;}
  if(!homeSelected())super.onBackPressed();
 }
 void showApps(){
  if(drawer!=null)return;
  LinearLayout page=drawer=new LinearLayout(this);
  page.setOrientation(1);page.setBackgroundColor(BG);page.setClickable(true);
  LinearLayout top=new LinearLayout(this);
  page.addView(top,new LinearLayout.LayoutParams(-1,dp(64)));
  label(top,"‹  Плеер",1,22,v->closeApps());
  TextView heading=label(top,"Приложения",1.3f,24,null);heading.setTextColor(GREEN);
  label(top,"Лаунчер",1,22,v->chooseHome());
  GridView grid=new GridView(this);
  grid.setNumColumns(GridView.AUTO_FIT);grid.setColumnWidth(dp(145));grid.setStretchMode(GridView.STRETCH_COLUMN_WIDTH);
  grid.setPadding(dp(6),0,dp(6),dp(6));grid.setVerticalSpacing(dp(5));grid.setHorizontalSpacing(dp(5));
  page.addView(grid,new LinearLayout.LayoutParams(-1,0,1));
  addContentView(page,new ViewGroup.LayoutParams(-1,-1));
  if(dim)showShade();
  page.setTranslationX(getWindow().getDecorView().getWidth());page.animate().translationX(0).setDuration(160).start();
  android.content.pm.PackageManager pm=getPackageManager();
  new Thread(()->{
   ArrayList<android.content.pm.ResolveInfo> apps=new ArrayList<>();
   HashSet<ComponentName> seen=new HashSet<>();
   try{
    Intent launch=new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
    for(android.content.pm.ResolveInfo item:pm.queryIntentActivities(launch,0)){
     android.content.pm.ActivityInfo a=item.activityInfo;
     if(a!=null&&a.exported&&!a.packageName.equals(getPackageName())&&seen.add(new ComponentName(a.packageName,a.name)))apps.add(item);
    }
    apps.sort(new android.content.pm.ResolveInfo.DisplayNameComparator(pm));
   }catch(RuntimeException ignored){}
   runOnUiThread(()->{
    if(drawer!=page||isDestroyed())return;
    heading.setText(apps.isEmpty()?"Нет приложений":"Приложения · "+apps.size());
    grid.setAdapter(new BaseAdapter(){
     public int getCount(){return apps.size();}
     public Object getItem(int i){return apps.get(i);}
     public long getItemId(int i){return i;}
     public View getView(int i,View recycled,ViewGroup parent){
      TextView tile=recycled==null?new TextView(Player.this):(TextView)recycled;
      tile.setLayoutParams(new AbsListView.LayoutParams(-1,dp(123)));
      tile.setGravity(Gravity.CENTER);tile.setTextColor(0xfff3f8ff);tile.setTextSize(17);
      tile.setMaxLines(2);tile.setEllipsize(android.text.TextUtils.TruncateAt.END);
      tile.setPadding(dp(4),dp(8),dp(4),dp(4));tile.setCompoundDrawablePadding(dp(5));
      android.content.pm.ResolveInfo item=apps.get(i);
      tile.setText(item.loadLabel(pm));
      android.graphics.drawable.Drawable icon=item.loadIcon(pm);
      if(icon!=null)icon.setBounds(0,0,dp(54),dp(54));
      tile.setCompoundDrawables(null,icon,null,null);
      return tile;
     }
    });
    grid.setOnItemClickListener((parent,view,i,id)->{
     android.content.pm.ActivityInfo a=apps.get(i).activityInfo;
     try{
      startActivity(Intent.makeMainActivity(new ComponentName(a.packageName,a.name))
       .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED));
      closeApps();
     }catch(RuntimeException e){Toast.makeText(this,"Не удалось открыть приложение",1).show();}
    });
   });
  }).start();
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
  for(int i=0;i<5;i++){
   LinearLayout line=new LinearLayout(this);box.addView(line,new LinearLayout.LayoutParams(-1,dp(66)));
   if(i==0)label(line,"Выбрать общую папку",1,22,v->{d.dismiss();pick();});
   else if(i==1)label(line,homeSelected()?"Сменить лаунчер":"Лаунчер по умолчанию",1,22,v->{d.dismiss();chooseHome();});
   else if(i==2)label(line,"Плеер по умолчанию",1,22,v->{d.dismiss();defaults();});
   else if(i==3)label(line,"Управление громкостью",1,22,v->{d.dismiss();diagnostics();});
   else label(line,"Обновить · v1.10",1,22,v->{d.dismiss();update();});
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
 protected void onPause(){saveShade();if(engine!=null)engine.checkpoint();super.onPause();}
 protected void onStop(){visible=false;ui.removeCallbacks(tick);if(engine!=null)engine.checkpoint();super.onStop();}
 protected void onDestroy(){if(engine!=null)engine.redraw=null;unbindService(connection);super.onDestroy();}
}
