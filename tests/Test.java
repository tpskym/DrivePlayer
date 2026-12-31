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
  System.out.println("Library OK");
 }
}
