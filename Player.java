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
 static final int BG=0xff0d141d, PANEL=0xff1e2d3e, GREEN=0xff68e5c0;
 Handler ui=new Handler(Looper.getMainLooper());
 TextView title,folder,play;
 TrackProgress progress;
 Playback engine;
 Uri pending;
 MediaPlayer lastSeekPlayer;
 long lastSeekAt;
 int lastTarget;
 void skip(int direction){
  if(!engine.ready||engine.mp==null)return;
  long now=SystemClock.elapsedRealtime();
  int from=lastSeekPlayer==engine.mp&&now-lastSeekAt<600?lastTarget:engine.mp.getCurrentPosition();
  lastSeekAt=now;lastSeekPlayer=engine.mp;
  lastTarget=Gestures.skip(from,engine.duration,direction);
  engine.seek(lastTarget);
 }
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
  ((GradientDrawable)shuffle.getBackground()).setColor(engine.shuffled?GREEN:PANEL);
  shuffle.setContentDescription(engine.shuffled?"Выключить перемешивание":"Перемешать треки в папке");
  shuffle.invalidate();
  destinationName(backFolder,-1);destinationName(forwardFolder,1);
  if(engine.mp!=null&&!engine.folders.isEmpty()){
   folder.setText(FolderTree.caption(engine.songs.get(engine.index).folder,engine.rootName));
   String number=FolderTree.trackNumber(engine.folders,engine.group,engine.index,engine.songs.size());
   String prefix=number.replace(' ','\u00a0')+"  ·  ";
   android.text.SpannableString track=new android.text.SpannableString(prefix+engine.name);
   track.setSpan(new android.text.style.ForegroundColorSpan(GREEN),0,prefix.length(),0);
   track.setSpan(new android.text.style.RelativeSizeSpan(.72f),0,prefix.length(),0);
   title.setMaxLines(engine.name.length()<=16?2:fit.lines);
   title.setText(track);
  }else{
   folder.setText(engine.directory);title.setMaxLines(fit.lines);title.setText(engine.name);
  }
  play.setContentDescription(engine.want?"Пауза":"Воспроизвести");play.invalidate();
  progress.update(engine.position,engine.duration);
 }
 int sizePercent=100;
 ControlSize fit;
 float scale(){return ControlSize.clamp(.92f,fit.text,1.3f);}
 int unit(int n){return Math.round(n*fit.unit*getResources().getDisplayMetrics().density);}
 void type(TextView view,int nominal){
  view.setAutoSizeTextTypeUniformWithConfiguration(fit.minFont(nominal),fit.font(nominal),1,2);
 }
 int dp(int n){return Math.round(n*scale()*getResources().getDisplayMetrics().density);}
 int gap(int normal,int big){return Math.round(fit.spacing(normal,big)*getResources().getDisplayMetrics().density);}
 int baseDp(int value){return Math.round(value*getResources().getDisplayMetrics().density);}
 void applySize(int value){
  if(value==sizePercent)return;
  getSharedPreferences("controls",0).edit().putInt("layout127",value).apply();
  sizePercent=value;
  ui.removeCallbacks(restoreNightLabel);
  buildScreen();restoreNightLabel.run();showShade();render();
 }
 void chooseSize(){
  final int[] sizes=ControlSize.levels;
  LinearLayout box=new LinearLayout(this);box.setOrientation(1);box.setBackgroundColor(BG);
  box.setPadding(baseDp(12),baseDp(8),baseDp(12),baseDp(8));
  TextView number=new TextView(this);number.setGravity(Gravity.CENTER);
  number.setAutoSizeTextTypeUniformWithConfiguration(16,25,1,2);number.setTextColor(GREEN);box.addView(number,-1,baseDp(44));
  SeekBar slider=new SeekBar(this,null,android.R.attr.seekBarStyle);
  slider.setMax(sizes.length-1);slider.setKeyProgressIncrement(1);
  slider.setProgressTintList(android.content.res.ColorStateList.valueOf(GREEN));
  slider.setThumbTintList(android.content.res.ColorStateList.valueOf(GREEN));
  GradientDrawable tickMark=new GradientDrawable();tickMark.setShape(GradientDrawable.OVAL);
  tickMark.setSize(baseDp(7),baseDp(7));tickMark.setColor(0xff9cb7ce);slider.setTickMark(tickMark);
  slider.setPaddingRelative(baseDp(21),0,baseDp(21),0);
  box.addView(slider,-1,baseDp(50));
  LinearLayout ticks=new LinearLayout(this);box.addView(ticks,-1,baseDp(34));
  TextView[] marks=new TextView[sizes.length];
  for(int i=0;i<sizes.length;i++){
   final int pos=i;
   TextView mark=marks[i]=new TextView(this);
   mark.setGravity(Gravity.CENTER);mark.setText(""+(i+1));mark.setSingleLine(true);
   mark.setAutoSizeTextTypeUniformWithConfiguration(10,16,1,2);
   mark.setOnClickListener(v->slider.setProgress(pos));
   ticks.addView(mark,new LinearLayout.LayoutParams(0,-1,1));
  }
  slider.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->{
   int inset=(r-l)/(sizes.length*2);
   if(inset>0&&v.getPaddingLeft()!=inset)v.setPadding(inset,0,inset,0);
  });
  slider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
   public void onStartTrackingTouch(SeekBar s){}
   public void onStopTrackingTouch(SeekBar s){}
   public void onProgressChanged(SeekBar s,int i,boolean user){
    number.setText(ControlSize.names[i]);s.setContentDescription("Размер интерфейса "+ControlSize.names[i]);
    for(int k=0;k<marks.length;k++)marks[k].setTextColor(k==i?GREEN:0xffc7d6e5);
   }
  });
  int current=Arrays.binarySearch(sizes,sizePercent);
  slider.setProgress(1);slider.setProgress(current<0?2:current);
  ScrollView scroll=new ScrollView(this);scroll.addView(box);
  AlertDialog d=new AlertDialog.Builder(this).setTitle("Размер интерфейса").setView(scroll)
    .setNeutralButton("Стандарт",(dialog,i)->applySize(100))
    .setNegativeButton("Отмена",null)
    .setPositiveButton("Применить",(dialog,i)->applySize(sizes[slider.getProgress()])).create();
  showPanel(d);
 }
 LinearLayout row(LinearLayout parent,float weight){
  LinearLayout r=new LinearLayout(this);
  parent.addView(r,new LinearLayout.LayoutParams(-1,0,weight));return r;
 }
 final class PlayerLabel extends TextView {
  private Icon glyph;
  PlayerLabel(){super(Player.this);}
  void showIcon(Icon icon){
   glyph=icon;
   setWillNotDraw(false);
   invalidate();
  }
  @Override protected void onDraw(android.graphics.Canvas canvas){
   if(glyph==null){super.onDraw(canvas);return;}
   int x=getScrollX(),y=getScrollY();
   glyph.setBounds(x,y,x+getWidth(),y+getHeight());
   glyph.draw(canvas);
  }
 }
 TextView label(LinearLayout r,String s,float w,int size,View.OnClickListener action){
  TextView v=new PlayerLabel();
  v.setSingleLine();v.setEllipsize(android.text.TextUtils.TruncateAt.END);
  v.setGravity(Gravity.CENTER);v.setTextColor(0xfff3f8ff);v.setText(s);
  v.setAutoSizeTextTypeUniformWithConfiguration(Math.min(16,Math.round(16*scale())),Math.max(10,Math.round(size*scale())),1,2);
  LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,-1,w);
  int margin=gap(4,2);p.setMargins(margin,margin,margin,margin);r.addView(v,p);
  if(action!=null){
   GradientDrawable d=new GradientDrawable();d.setColor(PANEL);d.setCornerRadius(dp(24));
   v.setBackground(new android.graphics.drawable.RippleDrawable(android.content.res.ColorStateList.valueOf(0x55ffffff),d,null));
   v.setOnClickListener(view->{if(engine!=null)action.onClick(view);});v.setFocusable(true);
  }
  return v;
 }
 // Scalable controls, independent of the fonts installed on the head unit.
 class Icon extends android.graphics.drawable.Drawable {
  final android.graphics.Paint ink=new android.graphics.Paint(3);
  final android.graphics.Path triangle=new android.graphics.Path();
  final int kind;
  final android.graphics.RectF arc=new android.graphics.RectF(-17,-15,17,19);
  Icon(int kind,int color){
   this.kind=kind;ink.setColor(color);
   triangle.moveTo(-11,-17);triangle.lineTo(16,0);triangle.lineTo(-11,17);triangle.close();
   ink.setStrokeJoin(android.graphics.Paint.Join.ROUND);
  }
  public void draw(android.graphics.Canvas c){
   android.graphics.Rect b=getBounds();
   if(kind==0){
    float radius=Math.min(b.width(),b.height())*.49f;
    ink.setColor(BG);c.drawCircle(b.exactCenterX(),b.exactCenterY(),radius,ink);
    ink.setColor(GREEN);c.drawCircle(b.exactCenterX(),b.exactCenterY(),radius*fit.playFill(),ink);
    ink.setColor(BG);
   }
   float scale=Math.min(unit(kind==0?66:kind==5?50:kind==2||kind==4?36:Math.abs(kind)==3?44:52),Math.min(b.width(),b.height())*(kind==0?.48f:.91f))/48f;
   c.save();c.translate(b.exactCenterX(),b.exactCenterY());c.scale(kind==-1||kind==-8?-scale:scale,scale);
   if(kind==4){
    for(int j=0;j<8;j++){c.drawRoundRect(-3,-20,3,-12,1,1,ink);c.rotate(45);}
    ink.setStyle(android.graphics.Paint.Style.STROKE);ink.setStrokeWidth(9);
    c.drawCircle(0,0,11,ink);ink.setStyle(android.graphics.Paint.Style.FILL);
   }else if(kind==9){
    ink.setColor(engine!=null&&engine.shuffled?BG:0xffd5e6f4);
    ink.setStyle(android.graphics.Paint.Style.STROKE);ink.setStrokeWidth(3.2f);
    ink.setStrokeCap(android.graphics.Paint.Cap.ROUND);
    triangle.reset();triangle.moveTo(-17,11);triangle.cubicTo(1,11,-4,-11,15,-11);
    triangle.moveTo(-17,-11);triangle.quadTo(-10,-11,-6,-6);
    triangle.moveTo(5,6);triangle.quadTo(9,11,15,11);
    for(int y=-11;y<=11;y+=22){
     triangle.moveTo(11,y-5);triangle.lineTo(17,y);triangle.lineTo(11,y+5);
    }
    c.drawPath(triangle,ink);
   }else if(kind==5){
    ink.setColor(0xffc1d4ff);
    if(dim){
     c.drawCircle(0,0,10,ink);
     for(int j=0;j<8;j++){c.drawRoundRect(-1.6f,-21,1.6f,-14,1,1,ink);c.rotate(45);}
    }else{
     c.drawCircle(0,0,18,ink);ink.setColor(PANEL);c.drawCircle(8,-7,16,ink);
    }
   }else if(kind==6){
    triangle.reset();triangle.moveTo(-20,-14);triangle.lineTo(-6,-14);triangle.lineTo(0,-8);
    triangle.lineTo(20,-8);triangle.lineTo(20,15);triangle.lineTo(-20,15);triangle.close();
    ink.setStyle(android.graphics.Paint.Style.STROKE);ink.setStrokeWidth(3);
    c.drawPath(triangle,ink);c.drawLine(-20,-2,20,-2,ink);
   }else if(kind==7){
    for(int j=0;j<4;j++){
     int h=j==0?7:j==1?14:j==2?21:10;
     c.drawRoundRect(j*11-20,-h,j*11-14,h,3,3,ink);
    }
   }else if(Math.abs(kind)==8){
    ink.setStrokeCap(android.graphics.Paint.Cap.ROUND);ink.setStrokeWidth(5);
    c.drawLine(-6,-13,7,0,ink);c.drawLine(7,0,-6,13,ink);
   }else if(Math.abs(kind)==3){
    c.save();if(kind<0)c.scale(-1,1);
    ink.setStyle(android.graphics.Paint.Style.STROKE);ink.setStrokeWidth(3.2f);
    ink.setStrokeCap(android.graphics.Paint.Cap.ROUND);
    c.drawArc(arc,-47,321,false,ink);
    c.drawLine(-4,-21,2,-15,ink);c.drawLine(-4,-9,2,-15,ink);
    c.restore();ink.setStyle(android.graphics.Paint.Style.FILL);ink.setTextSize(15);
    ink.setFakeBoldText(true);ink.setTextAlign(android.graphics.Paint.Align.CENTER);
    c.drawText("10",0,8,ink);
   }else if(kind==2){
    for(int x=-19;x<10;x+=22)for(int y=-19;y<10;y+=22)c.drawRoundRect(x,y,x+16,y+16,4,4,ink);
   }else if(kind==0&&engine!=null&&engine.want){
    c.drawRoundRect(-13,-17,-4,17,2,2,ink);c.drawRoundRect(4,-17,13,17,2,2,ink);
   }else{
    if(kind!=0){c.drawRoundRect(11,-15,17,15,2,2,ink);c.translate(-6,0);c.scale(.88f,.88f);}
    ink.setStyle(android.graphics.Paint.Style.FILL_AND_STROKE);ink.setStrokeWidth(3);
    c.drawPath(triangle,ink);ink.setStyle(android.graphics.Paint.Style.FILL);
   }
   c.restore();
  }
  public void setAlpha(int a){ink.setAlpha(a);}
  public void setColorFilter(android.graphics.ColorFilter f){ink.setColorFilter(f);}
  public int getOpacity(){return android.graphics.PixelFormat.TRANSLUCENT;}
 }
 final ArrayList<View> mainButtons=new ArrayList<>();
 LinearLayout transportRow;
 TextView previousTrack,nextTrack;
 View pendingTap;
 View buttonAt(MotionEvent event){
  android.graphics.Rect bounds=new android.graphics.Rect();
  if(transportRow.getGlobalVisibleRect(bounds)&&bounds.contains((int)event.getX(),(int)event.getY())){
   float x=event.getX()-bounds.exactCenterX(),y=event.getY()-bounds.exactCenterY();
   int target=Gestures.transport(x,y,bounds.width()/2f-gap(4,2),bounds.height()/2f-gap(13,4),
     Math.min(play.getWidth(),play.getHeight())*.49f*fit.playFill());
   if(target==Gestures.PLAY)return play;
   if(target==Gestures.PREVIOUS)return previousTrack;
   if(target==Gestures.NEXT)return nextTrack;
   return null;
  }
  for(View button:mainButtons){
   if(button.isEnabled()&&button.getGlobalVisibleRect(bounds)&&bounds.contains((int)event.getX(),(int)event.getY()))return button;
  }
  return null;
 }
 TextView control(LinearLayout row,String text,float weight,int size,int fill,View.OnClickListener tap){
  TextView v=label(row,text,weight,size,view->{
   view.animate().cancel();view.setAlpha(.76f);view.animate().alpha(1f).setDuration(125).start();
   tap.onClick(view);
  });
  mainButtons.add(v);
  GradientDrawable shape=new GradientDrawable();shape.setColor(fill);
  v.setBackground(shape);
  v.addOnLayoutChangeListener((button,l,t,r,b,ol,ot,or,ob)->{
   if(button.getBackground()==shape&&shape.getShape()==GradientDrawable.RECTANGLE)
    shape.setCornerRadius(Math.min(r-l,b-t)*.43f);
  });
  v.setTypeface(android.graphics.Typeface.create("sans-serif-medium",0));
  return v;
 }
 TextView symbol(LinearLayout r,int kind,String description,float weight,View.OnClickListener tap){
  TextView v=control(r,"",weight,20,kind==0?GREEN:PANEL,tap);
  if(Math.abs(kind)<=1)v.setBackground(null);
  if(Math.abs(kind)==3){
   GradientDrawable key=(GradientDrawable)v.getBackground();
   key.setColor(0xff1e3043);key.setStroke(dp(1),0xff435f75);
  }
  ((PlayerLabel)v).showIcon(new Icon(kind,kind==0?BG:kind==2?GREEN:Math.abs(kind)==3?0xffd5e6f4:0xfff0f6ff));
  v.setContentDescription(description);return v;
 }
 TextView backFolder,forwardFolder;
 TextView fixed(TextView v,int width,int height){
  LinearLayout.LayoutParams lp=(LinearLayout.LayoutParams)v.getLayoutParams();
  lp.width=baseDp(width);lp.weight=0;lp.gravity=Gravity.CENTER_VERTICAL;
  if(height>0)lp.height=baseDp(height);
  v.setLayoutParams(lp);return v;
 }
 Icon small(int kind,int color,int size){
  Icon icon=new Icon(kind,color);icon.setBounds(0,0,dp(size),dp(size));return icon;
 }
 TextView destination(LinearLayout row,int direction){
  TextView v=control(row,"",1,23,0xff142335,x->engine.jump(direction));
  type(v,23);v.setSingleLine(false);v.setMaxLines(fit.lines);v.setIncludeFontPadding(false);v.setHorizontallyScrolling(false);
  v.setEllipsize(android.text.TextUtils.TruncateAt.END);
  v.setBreakStrategy(android.text.Layout.BREAK_STRATEGY_BALANCED);
  int pad=fit.split?baseDp(3):unit(9);v.setPadding(pad,dp(3),pad,dp(3));
  v.setCompoundDrawablePadding(dp(4));
  Icon arrow=small(direction*8,GREEN,fit.split?18:25);
  v.setCompoundDrawables(direction<0?arrow:null,null,direction>0?arrow:null,null);
  GradientDrawable shape=(GradientDrawable)v.getBackground();
  shape.setStroke(dp(1),0xff2b4157);
  return v;
 }
 void destinationName(TextView v,int direction){
  int count=engine.folders.size();
  boolean enabled=count>1;
  v.setEnabled(enabled);v.setAlpha(enabled?1f:.46f);
  String text="—";
  if(enabled){
   int group=FolderTree.neighbor(engine.group,direction,count);
   String path=engine.songs.get(engine.folders.get(group)).folder;
   String rootName=engine.rootName;
   text=FolderTree.caption(path,rootName);
   int other=FolderTree.neighbor(engine.group,-direction,count);
   if(other!=group&&!path.isEmpty()&&text.equals(FolderTree.caption(engine.songs.get(engine.folders.get(other)).folder,rootName)))
    text=path.substring(1).replace("/"," › ");
  }
  v.setText(text);
  v.setContentDescription((direction<0?"Предыдущая папка, ":"Следующая папка, ")+text);
 }
 boolean fullscreen;
 void applyScreen(Window window){
  if(window==null)return;
  int flags=View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY|View.SYSTEM_UI_FLAG_FULLSCREEN|
    View.SYSTEM_UI_FLAG_HIDE_NAVIGATION|View.SYSTEM_UI_FLAG_LAYOUT_STABLE|
    View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION|View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN;
  window.getDecorView().setSystemUiVisibility(fullscreen?flags:View.SYSTEM_UI_FLAG_VISIBLE);
 }
 @Override public void onWindowFocusChanged(boolean focused){
  super.onWindowFocusChanged(focused);if(focused){applyScreen(getWindow());Update.showPending();}
 }
 void showPanel(Dialog panel){
  applyScreen(panel.getWindow());panel.show();applyScreen(panel.getWindow());
 }
 protected void onCreate(Bundle b){
  super.onCreate(b);
  if(!Update.schedule(this))Update.toast(this,"Android не принял расписание обновлений");
  SharedPreferences controls=getSharedPreferences("controls",0);
  if(Build.VERSION.SDK_INT>=33&&Update.autoEnabled(this)&&!controls.getBoolean("askedUpdates",false)
    &&checkSelfPermission("android.permission.POST_NOTIFICATIONS")!=0){
   controls.edit().putBoolean("askedUpdates",true).apply();
   requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"},8);
  }
  fullscreen=getSharedPreferences("controls",0).getBoolean("fullscreen",true);applyScreen(getWindow());
  method=getSharedPreferences("controls",0).getInt("method",1);
  getWindow().setStatusBarColor(BG);getWindow().setNavigationBarColor(BG);
  sizePercent=controls.getInt("layout127",ControlSize.migrate(controls.getInt("uiSize",100)));
  buildScreen();
  bindService(new Intent(this,Playback.class),connection,BIND_AUTO_CREATE);
 }
 void addClock(LinearLayout row){
  TextClock clock=new TextClock(this);
  clock.setFormat12Hour("HH:mm");clock.setFormat24Hour("HH:mm");
  clock.setTextColor(GREEN);clock.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
  clock.setGravity(Gravity.CENTER);clock.setIncludeFontPadding(false);
  clock.setSingleLine(true);clock.setHorizontallyScrolling(false);
  clock.setAutoSizeTextTypeUniformWithConfiguration(16,fit.font(36),1,2);
  LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(baseDp(fit.clock),-1);
  int m=gap(4,2);lp.setMargins(m,m,m,m);row.addView(clock,lp);
 }
 void buildScreen(){
  android.util.DisplayMetrics metrics=getResources().getDisplayMetrics();
  View content=findViewById(android.R.id.content);
  int width=content!=null&&content.getWidth()>0?content.getWidth():metrics.widthPixels;
  int height=content!=null&&content.getHeight()>0?content.getHeight():metrics.heightPixels;
  fit=new ControlSize(Math.round(width/metrics.density),Math.round(height/metrics.density),sizePercent);
  mainButtons.clear();pendingTap=null;
  LinearLayout main=new LinearLayout(this);main.setOrientation(1);main.setBackgroundColor(BG);
  main.setPadding(gap(10,3),gap(3,1),gap(10,3),gap(6,2));setContentView(main);
  main.addOnLayoutChangeListener((view,l,t,right,b,ol,ot,or,ob)->{
   if(right-l>0&&b-t>0&&(right-l!=width||b-t!=height))view.post(()->{
    if(view.isAttachedToWindow()&&!isFinishing()&&drawer==null){
     buildScreen();restoreNightLabel.run();showShade();render();
    }
   });
  });
  LinearLayout r=row(main,1);
  folder=label(r,"Автоплеер",1.48f,23,null);
  folder.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);folder.setPadding(dp(5),0,0,0);
  folder.setSingleLine(false);folder.setMaxLines(fit.lines==4?3:2);folder.setHorizontallyScrolling(false);
  folder.setIncludeFontPadding(false);folder.setEllipsize(android.text.TextUtils.TruncateAt.END);
  folder.setCompoundDrawables(small(6,GREEN,32),null,null,null);folder.setCompoundDrawablePadding(dp(8));
  type(folder,23);
  float space=fit.spacer();
  if(fit.split){addClock(r);r=row(main,.82f);}
  int button=fit.button,seekWidth=fit.seek;
  TextView pick=control(r,"Выбрать папку",1.12f,21,PANEL,v->showFolders());
  pick.setSingleLine(false);pick.setMaxLines(2);pick.setHorizontallyScrolling(false);
  pick.setIncludeFontPadding(false);type(pick,21);
  if(fit.compact){
   pick.setText("");pick.setContentDescription("Выбрать папку");
   ((PlayerLabel)pick).showIcon(new Icon(6,GREEN));
  }else if(fit.showFolderIcon){
   pick.setPadding(dp(12),0,dp(8),0);pick.setCompoundDrawables(small(6,GREEN,32),null,null,null);
  }
  shuffle=fixed(symbol(r,9,"Перемешать треки в папке",1,v->{
   engine.toggleShuffle();
   feedback(engine.shuffled?(engine.scope.limit(engine.group)-engine.scope.first(engine.group)>1?"Вперемешку со всеми подпапками":"Вперемешку внутри папки"):"По порядку");
  }),Math.min(button,Math.max(48,fit.px(58))),0);
  fixed(symbol(r,4,"Настройки",1,v->settings()),button,0);
  fixed(symbol(r,2,"Приложения",1,v->showApps()),button,0);
  if(!fit.split)addClock(r);
  if(space>0)row(main,space);
  r=row(main,1.12f);
  fixed(symbol(r,-3,"Назад на 10 секунд",1,v->skip(-1)),seekWidth,0);
  title=label(r,"Укажите общую папку в настройках",1,34,null);
  title.setSingleLine(false);title.setMaxLines(fit.lines);type(title,34);title.setHorizontallyScrolling(false);
  title.setIncludeFontPadding(false);title.setEllipsize(android.text.TextUtils.TruncateAt.END);
  title.setBreakStrategy(android.text.Layout.BREAK_STRATEGY_BALANCED);
  fixed(symbol(r,3,"Вперёд на 10 секунд",1,v->skip(1)),seekWidth,0);
  title.setTypeface(android.graphics.Typeface.create("sans-serif-medium",0));
  progress=new TrackProgress();
  row(main,fit.progressWeight()).addView(progress,new LinearLayout.LayoutParams(-1,-1));
  if(space>0)row(main,space);
  transportRow=r=row(main,fit.transportWeight());
  int inset=Math.min(unit(48),width/16);
  r.setPadding(inset,0,inset,0);
  GradientDrawable strip=new GradientDrawable();strip.setColor(0xff142335);strip.setCornerRadius(dp(512));
  r.setBackground(new android.graphics.drawable.InsetDrawable(strip,gap(4,2),gap(13,4),gap(4,2),gap(13,4)));
  previousTrack=symbol(r,-1,"Предыдущий трек",1,v->engine.step(-1));
  play=symbol(r,0,"Воспроизвести",1.15f,v->{if(engine.root==null&&engine.songs.isEmpty())settings();else engine.toggle();});
  nextTrack=symbol(r,1,"Следующий трек",1,v->engine.step(1));
  r.addOnLayoutChangeListener((panel,x,y,end,bottom,ox,oy,oe,ob)->{
   int diameter=Math.min(bottom-y,Math.round((end-x)*fit.diameterFraction()));
   LinearLayout.LayoutParams lp=(LinearLayout.LayoutParams)play.getLayoutParams();
   if(lp.width!=diameter&&diameter>0){
    lp.width=diameter;lp.weight=0;play.setLayoutParams(lp);
    panel.post(panel::requestLayout);
   }
  });
  if(space>0)row(main,space);
  r=row(main,1.42f);
  backFolder=destination(r,-1);
  night=fixed(symbol(r,5,"Ночной режим",1,v->toggleNight()),fit.moon,fit.moon);
  r.addOnLayoutChangeListener((rowView,l,t,rightEdge,lower,ol,ot,or,ob)->{
   int diameter=Math.min(baseDp(fit.moon),lower-t-2*gap(4,2));
   LinearLayout.LayoutParams lp=(LinearLayout.LayoutParams)night.getLayoutParams();
   if(diameter>0&&lp.height!=diameter){
    lp.width=lp.height=diameter;night.setLayoutParams(lp);
    rowView.post(rowView::requestLayout);
   }
  });
  ((GradientDrawable)night.getBackground()).setShape(GradientDrawable.OVAL);
  forwardFolder=destination(r,1);
  if(shade==null)nightShade=getSharedPreferences("controls",0).getInt("nightShade",65);
  shade=new NightShade();shade.setVisibility(View.GONE);
  shade.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
  addContentView(shade,new ViewGroup.LayoutParams(-1,-1));
 }
 @Override public void onConfigurationChanged(android.content.res.Configuration config){
  super.onConfigurationChanged(config);
  if(drawer!=null)closeApps();
  buildScreen();restoreNightLabel.run();showShade();render();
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
 boolean homeSelected(){return HomeReturn.selected(this);}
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
 boolean tracking,consumed,volumeGesture,tapCancelled;
 TextView night,shuffle;
 View shade;
 int nightShade;
 boolean shadeChanged;
 final Runnable restoreNightLabel=()->{
  night.setText("");((PlayerLabel)night).showIcon(new Icon(5,0xffc1d4ff));
  night.setContentDescription(this.dim?"Дневной режим":"Ночной режим");
 };
 void saveShade(){
  if(!shadeChanged)return;
  getSharedPreferences("controls",0).edit().putInt("nightShade",nightShade).apply();
  shadeChanged=false;
 }
 final class NightShade extends View {
  final int[] buttonXY=new int[2],shadeXY=new int[2];
  final android.graphics.Path cutout=new android.graphics.Path();
  NightShade(){super(Player.this);setWillNotDraw(false);}
  @Override protected void onDraw(android.graphics.Canvas c){
   int amount=Gestures.shadeAtButton(nightShade,drawer!=null);
   if(amount==nightShade){c.drawARGB(Math.round(nightShade*2.55f),0,0,0);return;}
   night.getLocationInWindow(buttonXY);getLocationInWindow(shadeXY);
   float cx=buttonXY[0]-shadeXY[0]+night.getWidth()/2f;
   float cy=buttonXY[1]-shadeXY[1]+night.getHeight()/2f;
   cutout.reset();cutout.addCircle(cx,cy,Math.min(night.getWidth(),night.getHeight())/2f,android.graphics.Path.Direction.CW);
   c.save();c.clipOutPath(cutout);c.drawARGB(Math.round(nightShade*2.55f),0,0,0);c.restore();
   c.save();c.clipPath(cutout);c.drawARGB(Math.round(amount*2.55f),0,0,0);c.restore();
  }
 }
 void showShade(){
  shade.invalidate();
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
    ((PlayerLabel)night).showIcon(null);night.setText("−"+nightShade+"%");
    ui.removeCallbacks(restoreNightLabel);ui.postDelayed(restoreNightLabel,900);
    return;
   }
   float current=getWindow().getAttributes().screenBrightness;
   if(current<0)current=android.provider.Settings.System.getInt(getContentResolver(),"screen_brightness",128)/255f;
   float level=Gestures.brightness(current,steps);
   brightness(level);dim=false;restoreNightLabel.run();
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
  TextView hint=new TextView(this);hint.setTextSize(scale()*17);hint.setPadding(dp(12),dp(4),dp(12),dp(6));
  hint.setText(Build.MODEL+" · "+Build.HARDWARE+" · Android "+Build.VERSION.RELEASE+
   "\nНажмите штатные кнопки громкости и следите за цифрами. Проверьте способы, начиная с «−». Сохраните тот, который меняет звук.");
  body.addView(hint);
  String[] names={"1. Системная громкость","2. Пошаговая регулировка","3. Активный аудиопоток"};
  TextView[] buttons=new TextView[3];int[] chosen={method};
  Runnable highlight=()->{for(int j=0;j<3;j++){
   buttons[j].setText((chosen[0]==j?"✓  ":"")+names[j]);
   markActive(buttons[j],chosen[0]==j);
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
  d.setOnDismissListener(x->ui.removeCallbacks(watch));d.setContentView(box);showPanel(d);watch.run();
 }
 public boolean dispatchTouchEvent(MotionEvent event){
  int action=event.getActionMasked();
  if(action==MotionEvent.ACTION_UP||action==MotionEvent.ACTION_CANCEL)saveShade();
  float density=getResources().getDisplayMetrics().density;
  if(action==MotionEvent.ACTION_DOWN){
   tapCancelled=consumed=volumeGesture=false;tracking=drawer==null&&engine!=null;
   pendingTap=tracking?buttonAt(event):null;
   downX=event.getX();right=Gestures.right(downX,getWindow().getDecorView().getWidth());volumeY=downY=event.getY();
  }
  if(consumed){
   if(event.getPointerCount()>1)volumeGesture=false;
   if(volumeGesture&&action==MotionEvent.ACTION_MOVE)changeVolume(event.getY(),density);
   return true;
  }
  if(tracking&&engine!=null){
   float dx=event.getX()-downX,dy=event.getY()-downY;
   if(!tapCancelled&&(event.getPointerCount()>1||
      Gestures.moved(dx,dy,ViewConfiguration.get(this).getScaledTouchSlop()))){
    tapCancelled=true;
    pendingTap=null;
   }
   if(event.getPointerCount()>1){tracking=false;consumed=true;return true;}
   if(tapCancelled){
    if(action!=MotionEvent.ACTION_MOVE&&action!=MotionEvent.ACTION_UP)return true;
    int gesture=Gestures.direction(dx/density,dy/density);
    if(gesture==Gestures.NONE)return true;
    consumed=true;tracking=false;
    if(gesture==Gestures.VOLUME){volumeGesture=true;changeVolume(event.getY(),density);if(action==MotionEvent.ACTION_UP)saveShade();}
    else engine.step(gesture==Gestures.NEXT?1:-1);
    return true;
   }
   if(action==MotionEvent.ACTION_UP&&pendingTap!=null&&pendingTap==buttonAt(event)){
    View target=pendingTap;pendingTap=null;target.performClick();
   }
   if(action==MotionEvent.ACTION_CANCEL)pendingTap=null;
   return true;
  }
  return super.dispatchTouchEvent(event);
 }
 void closeApps(){
  if(drawer==null)return;
  ((ViewGroup)drawer.getParent()).removeView(drawer);drawer=null;shade.invalidate();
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
      tile.setGravity(Gravity.CENTER);tile.setTextColor(0xfff3f8ff);tile.setTextSize(scale()*17);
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
 void sharePlayer(){
  Dialog dialog=new Dialog(this,android.R.style.Theme_Material_NoActionBar);
  LinearLayout page=new LinearLayout(this);
  boolean wide=getResources().getConfiguration().orientation==android.content.res.Configuration.ORIENTATION_LANDSCAPE;
  page.setOrientation(wide?LinearLayout.HORIZONTAL:LinearLayout.VERTICAL);
  page.setBackgroundColor(BG);page.setPadding(dp(14),dp(12),dp(14),dp(12));
  ImageView qr=new ImageView(this);
  qr.setContentDescription("QR-код для скачивания Автоплеера");
  qr.setScaleType(ImageView.ScaleType.FIT_CENTER);
  try(java.io.InputStream in=getAssets().open("download.png")){
   android.graphics.Bitmap image=android.graphics.BitmapFactory.decodeStream(in);
   android.graphics.drawable.BitmapDrawable drawable=new android.graphics.drawable.BitmapDrawable(getResources(),image);
   drawable.setFilterBitmap(false);qr.setImageDrawable(drawable);
  }catch(java.io.IOException e){Update.toast(this,"Используйте ссылку для скачивания");}
  page.addView(qr,new LinearLayout.LayoutParams(wide?0:-1,wide?-1:0,1));
  ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);
  page.addView(scroll,new LinearLayout.LayoutParams(wide?0:-1,wide?-1:0,wide?1.13f:1f));
  LinearLayout box=new LinearLayout(this);box.setOrientation(1);box.setGravity(Gravity.CENTER);
  box.setPadding(dp(10),dp(4),dp(4),dp(4));scroll.addView(box);
  TextView heading=new TextView(this);heading.setText("Скачать Автоплеер");heading.setTextSize(scale()*25);
  heading.setGravity(Gravity.CENTER);heading.setTextColor(GREEN);box.addView(heading);
  TextView help=new TextView(this);help.setText("Наведите камеру телефона на QR-код, чтобы скачать последнюю версию APK.");
  help.setTextColor(0xfff3f8ff);help.setTextSize(scale()*18);help.setGravity(Gravity.CENTER);
  help.setPadding(0,dp(9),0,dp(8));box.addView(help);
  TextView link=new TextView(this);link.setText(Update.LINK);link.setTextColor(GREEN);
  link.setTextSize(scale()*16);link.setGravity(Gravity.CENTER);link.setPadding(0,dp(4),0,dp(12));
  link.setOnClickListener(v->{
   try{startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(Update.LINK)));}
   catch(RuntimeException e){Update.copy(this);}
  });box.addView(link);
  LinearLayout actions=new LinearLayout(this);box.addView(actions,-1,dp(62));
  label(actions,"Копировать ссылку",1.65f,19,v->Update.copy(this));
  label(actions,"Закрыть",1,19,v->dialog.dismiss());
  dialog.setContentView(page);showPanel(dialog);
 }
 void markActive(TextView item,boolean active){
  GradientDrawable bg=new GradientDrawable();
  bg.setCornerRadius(dp(24));bg.setColor(active?0xff10483e:PANEL);
  if(active)bg.setStroke(Math.max(1,dp(1)),GREEN);
  item.setBackground(new android.graphics.drawable.RippleDrawable(android.content.res.ColorStateList.valueOf(0x55ffffff),bg,null));
  item.setTextColor(active?GREEN:0xfff3f8ff);
  item.setSelected(active);
 }
 void settings(){
  LinearLayout box=new LinearLayout(this);box.setOrientation(1);box.setBackgroundColor(BG);
  AlertDialog d=new AlertDialog.Builder(this).setTitle("Настройки")
    .setNegativeButton("Закрыть",null).create();
  TextView info=new TextView(this);info.setTextSize(scale()*19);info.setTextColor(GREEN);
  info.setPadding(dp(16),dp(10),dp(16),dp(10));
  info.setText("Общая папка — "+(engine.root==null?"не выбрана":DocumentsContract.getTreeDocumentId(engine.root)));
  box.addView(info);
  LinearLayout sizing=new LinearLayout(this);box.addView(sizing,-1,Math.max(baseDp(52),dp(62)));
  label(sizing,"Интерфейс · "+ControlSize.names[fit.level],1,21,v->{d.dismiss();chooseSize();}).setAutoSizeTextTypeUniformWithConfiguration(13,21,1,2);
  for(int i=0;i<9;i++){
   LinearLayout line=new LinearLayout(this);box.addView(line,new LinearLayout.LayoutParams(-1,dp(66)));
   if(i==0)label(line,"Выбрать общую папку",1,22,v->{d.dismiss();pick();});
   else if(i==1)label(line,fullscreen?"Полный экран · Вкл":"Полный экран · Выкл",1,22,v->{
    fullscreen=!fullscreen;
    getSharedPreferences("controls",0).edit().putBoolean("fullscreen",fullscreen).apply();
    d.dismiss();applyScreen(getWindow());
   });
   else if(i==2)label(line,homeSelected()?"Сменить лаунчер":"Лаунчер по умолчанию",1,22,v->{d.dismiss();chooseHome();});
   else if(i==3)label(line,"Плеер по умолчанию",1,22,v->{d.dismiss();defaults();});
   else if(i==4)label(line,"Управление громкостью",1,22,v->{d.dismiss();diagnostics();});
   else if(i==5)label(line,"Обновить · v1.29",1,22,v->{d.dismiss();update();});
   else if(i==6)label(line,Update.autoEnabled(this)?"Автообновление по Wi-Fi · Вкл":"Автообновление по Wi-Fi · Выкл",1,21,v->{
    boolean enable=!Update.autoEnabled(this);
    getSharedPreferences("controls",0).edit().putBoolean("wifiUpdates",enable).apply();
    d.dismiss();
    if(!Update.schedule(this)){
     feedback("Android не принял расписание обновлений");return;
    }
    if(enable&&Build.VERSION.SDK_INT>=33&&checkSelfPermission("android.permission.POST_NOTIFICATIONS")!=0)
     requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"},8);
    feedback(enable?"Автообновление по Wi-Fi включено":"Автообновление выключено");
   });
   else if(i==7)label(line,HomeReturn.enabled(this)?"Возврат после сна · Вкл":"Возврат после сна · Выкл",1,21,v->{
    boolean enable=!HomeReturn.enabled(this);
    getSharedPreferences("controls",0).edit().putBoolean("wakeHome",enable).apply();
    d.dismiss();feedback(enable?"Возврат после сна для лаунчера включён":"Возврат после сна выключен");
   });
   else label(line,"Поделиться приложением · QR",1,21,v->{d.dismiss();sharePlayer();});
   if(i==1||i==2||i==6||i==7){
    boolean active=i==1?fullscreen:i==2?homeSelected():i==6?Update.autoEnabled(this):HomeReturn.enabled(this);
    TextView item=(TextView)line.getChildAt(0);
    if(active)item.setText("✓  "+item.getText());
    markActive(item,active);
   }
  }
  ScrollView scroll=new ScrollView(this);scroll.addView(box);d.setView(scroll);showPanel(d);
 }
 void showFolders(){
  if(engine.single&&engine.root!=null){engine.scan(engine.root,true);return;}
  if(engine.folders.isEmpty()){settings();return;}
  FolderTree root=new FolderTree(engine.rootName,null),current=root;
  for(int i=0;i<engine.folders.size();i++){
   int first=engine.folders.get(i);
   FolderTree item=root.add(engine.songs.get(first).folder,first);
   if(i==engine.group)current=item;
  }
  Dialog dialog=new Dialog(this,android.R.style.Theme_Material_NoActionBar);
  LinearLayout box=new LinearLayout(this);box.setOrientation(1);box.setBackgroundColor(BG);
  LinearLayout top=new LinearLayout(this);box.addView(top,new LinearLayout.LayoutParams(-1,dp(66)));
  ListView list=new ListView(this);box.addView(list,new LinearLayout.LayoutParams(-1,0,1));
  LinearLayout bottom=new LinearLayout(this);
  box.addView(bottom,new LinearLayout.LayoutParams(-1,dp(74)));
  class Browser extends BaseAdapter {
   FolderTree level;
   int count;
   ArrayList<FolderTree> items=new ArrayList<>();
   Map<FolderTree,Integer> positions=new HashMap<>();
   TextView up=label(top,"↑ Вверх",1,22,v->back());
   TextView heading=label(top,"",2,23,null);
   TextView close=label(top,"Закрыть",1,22,v->dialog.dismiss());
   TextView listen=label(bottom,"",1,23,v->playFolder());
   void back(){if(level.parent==null)dialog.dismiss();else open(level.parent);}
   void playFolder(){
    int target=level.startTrack();
    if(engine==null||target<0||target>=engine.songs.size())return;
    dialog.dismiss();
    engine.playSelection(level);
   }
   void open(FolderTree node){
    if(level!=null)positions.put(level,Math.max(0,list.getFirstVisiblePosition()));
    level=node;items.clear();items.addAll(node.children.values());
    count=node.first<0?0:engine.endOf(engine.groupOf(node.first))-node.first;
    heading.setText(node.name);heading.setTextColor(GREEN);
    heading.setSingleLine(false);heading.setMaxLines(2);heading.setHorizontallyScrolling(false);
    up.setEnabled(node.parent!=null);up.setAlpha(node.parent==null?.35f:1f);
    boolean playable=node.startTrack()>=0;
    listen.setEnabled(playable);
    listen.setBackgroundTintList(android.content.res.ColorStateList.valueOf(playable?GREEN:PANEL));
    listen.setTextColor(playable?BG:0xffc7d6e5);
    listen.setSingleLine(false);listen.setMaxLines(2);listen.setHorizontallyScrolling(false);
    listen.setPadding(dp(12),0,dp(12),0);
    String action=items.isEmpty()?"▶  Слушать «":engine.shuffled?"▶  Вперемешку из «":"▶  Слушать всё в «";
    listen.setText(playable?action+node.name+"»":"Здесь нет музыки");
    notifyDataSetChanged();list.setSelection(positions.getOrDefault(node,0));
   }
   public int getCount(){return items.size()+count;}
   public Object getItem(int i){return i<items.size()?items.get(i):engine.songs.get(level.first+i-items.size());}
   public long getItemId(int i){return i;}
   public boolean areAllItemsEnabled(){return false;}
   public boolean isEnabled(int i){return i<items.size();}
   public View getView(int i,View recycled,ViewGroup parent){
    boolean folderRow=isEnabled(i);
    TextView t=recycled==null?new TextView(Player.this):(TextView)recycled;
    t.setLayoutParams(new AbsListView.LayoutParams(-1,dp(folderRow?72:52)));
    t.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);t.setPadding(dp(18),0,dp(18),0);
    t.setMaxLines(2);t.setEllipsize(android.text.TextUtils.TruncateAt.END);
    t.setTextSize(scale()*(folderRow?22:18));t.setCompoundDrawablePadding(dp(14));
    t.setTextColor(folderRow?0xfff3f8ff:0xffb5c7d9);
    t.setCompoundDrawables(folderRow?small(6,GREEN,34):null,null,folderRow?small(8,GREEN,28):null,null);
    if(folderRow){
     FolderTree child=items.get(i);t.setText(child.name);
     t.setContentDescription("Открыть папку "+child.name);
    }else{
     int n=i-items.size();
     t.setText((n+1)+"   "+engine.songs.get(level.first+n).name);
     t.setContentDescription(null);
    }
    return t;
   }
  }
  Browser browser=new Browser();list.setAdapter(browser);
  list.setOnItemClickListener((parent,v,i,id)->{
   if(browser.isEnabled(i))browser.open(browser.items.get(i));
  });
  browser.open(current.children.isEmpty()&&current.parent!=null?current.parent:current);
  dialog.setContentView(box);
  dialog.setOnKeyListener((d,key,event)->{
   if(key!=KeyEvent.KEYCODE_BACK)return false;
   if(event.getAction()==KeyEvent.ACTION_UP)browser.back();
   return true;
  });
  showPanel(dialog);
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
 final class TrackProgress extends View {
  final android.graphics.Paint ink=new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
  float fraction;
  TrackProgress(){super(Player.this);setClickable(false);setFocusable(false);}
  void update(int position,int duration){
   float next=duration<=0?0f:Math.max(0f,Math.min(1f,(float)position/duration));
   if(next==fraction)return;
   fraction=next;invalidate();
  }
  @Override protected void onDraw(android.graphics.Canvas canvas){
   float left=dp(12),right=getWidth()-left,mid=getHeight()/2f;
   float radius=Math.min(dp(4),mid);
   ink.setColor(0xff304459);
   canvas.drawRoundRect(left,mid-radius,right,mid+radius,radius,radius,ink);
   if(fraction>0){
    ink.setColor(GREEN);
    canvas.drawRoundRect(left,mid-radius,left+(right-left)*fraction,mid+radius,radius,radius,ink);
   }
  }
 }
 Runnable tick=new Runnable(){
  public void run(){
   if(engine!=null&&engine.ready){
    progress.update(engine.mp.getCurrentPosition(),engine.duration);
   }
   ui.postDelayed(this,1000);
  }
 };
 boolean visible;
 void continuePlayback(){
  if(!visible||engine==null)return;
  engine.restorePaused=false;
  if(engine.mp!=null&&!engine.want&&!engine.interrupted)engine.start();
 }
 protected void onStart(){super.onStart();HomeReturn.setVisible(true);visible=true;continuePlayback();ui.post(tick);}
 protected void onResume(){super.onResume();Update.resumed(this);}
 protected void onPause(){Update.paused(this);saveShade();if(engine!=null)engine.checkpoint();super.onPause();}
 protected void onStop(){HomeReturn.setVisible(false);visible=false;ui.removeCallbacks(tick);if(engine!=null)engine.checkpoint();super.onStop();}
 protected void onDestroy(){if(engine!=null)engine.redraw=null;unbindService(connection);super.onDestroy();}
}
