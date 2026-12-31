package local.drive.player;
class Test {
 public static void main(String[] args){
  FolderTree root=new FolderTree("root",null);
  FolderTree a=root.add("/Rock/Band/Album 1",0), b=root.add("/Rock/Band/Album 2",3);
  FolderTree c=root.add("/Other/Album 1",6);
  assert a.parent==b.parent && a.parent.children.size()==2;
  assert a.parent.parent.parent==root && root.parent==null;
  assert c!=a && c.parent!=a.parent;
  assert root.add("/Rock/Band",9)==a.parent && a.parent.first==9;
  assert root.add("",10)==root && root.children.size()==2;
  for(String folder:new String[]{".Trashes","__MACOSX","System Volume Information","$RECYCLE.BIN"})
   assert Library.systemFolder(folder);
  assert !Library.systemFolder("Альбом 1");
  assert !Library.audio("._01.mp3")&&!Library.audio("mp3")&&Library.audio("01.Песня.MP3");
  int i=0;
  for(int n=1;n<=12;n++)i=Library.next(i,n,13);
  assert i==12 && Library.next(i,13,13)==-1 && Library.next(12,1,13)==0;
  assert Library.next(0,1,1)==-1;
  assert Gestures.direction(88,10)==Gestures.NEXT;
  assert Gestures.direction(-88,10)==Gestures.PREVIOUS;
  assert Gestures.direction(8,-55)==Gestures.VOLUME;
  assert Gestures.direction(5,60)==Gestures.VOLUME;
  assert Gestures.direction(14,8)==Gestures.NONE;
  assert Gestures.direction(75,75)==Gestures.NONE;
  assert Gestures.steps(38)==1&&Gestures.steps(-68)==-2;
  assert !Gestures.right(399,800)&&Gestures.right(400,800);
  assert Gestures.brightness(.02f,-1)==.01f&&Gestures.brightness(.98f,1)==1f;
  assert Gestures.nightShade(65,-1)==70;
  assert Gestures.nightShade(65,1)==60;
  assert Gestures.nightShade(85,-5)==90;
  assert Gestures.nightShade(5,5)==0;
  assert Gestures.skip(9000,90000,-1)==0;
  assert Gestures.skip(25000,90000,1)==35000;
  assert Gestures.skip(25000,90000,-1)==15000;
  assert Gestures.skip(88000,90000,1)==89999;
  assert !Gestures.moved(3,-2,8);
  assert Gestures.moved(12,0,8)&&Gestures.direction(12,0)==Gestures.NONE;
  assert Gestures.moved(-7,7,8);
  assert Gestures.moved(86,1,8)&&Gestures.direction(86,1)==Gestures.NEXT;
  assert FolderTree.neighbor(0,-1,8)==7;
  assert FolderTree.neighbor(7,1,8)==0;
  assert FolderTree.neighbor(0,1,2)==FolderTree.neighbor(0,-1,2);
  assert FolderTree.caption("/Артист/Альбом 1990","Музыка").equals("Альбом 1990");
  assert FolderTree.caption("","Музыка").equals("Музыка");
  System.out.println("Library and gestures OK");
 }
}
