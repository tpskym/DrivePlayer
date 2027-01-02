package local.drive.player;
class WakeTest {
 public static void main(String[] args){
  assert !WakePolicy.shouldReturn(-1,500,false);
  assert WakePolicy.shouldReturn(-1,500,true);
  assert !WakePolicy.shouldReturn(100,300100,true);
  assert WakePolicy.shouldReturn(100,600100,false);
  assert WakePolicy.shouldReturn(100,3600100,true);
  assert WakePolicy.shouldReturn(900000,10,true);
  String[] paths={"/Папка 3","/Папка 2/Альбом Б","/Папка 1","/Папка 2/Альбом А"};
  java.util.Arrays.sort(paths,FolderTree::comparePaths);
  int g=FolderTree.neighbor(0,1,paths.length);
  assert FolderTree.caption(paths[g],"").equals("Альбом А");
  assert FolderTree.caption(paths[FolderTree.neighbor(g,1,paths.length)],"").equals("Альбом Б");
  System.out.println("Wake and folder navigation OK");
 }
}
