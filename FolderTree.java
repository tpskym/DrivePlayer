package local.drive.player;
import java.util.*;

final class FolderTree {
 static String trackNumber(List<Integer> starts,int group,int index,int total){
  int start=starts.get(group);
  int end=group+1<starts.size()?starts.get(group+1):total;
  return (index-start+1)+" из "+(end-start);
 }
 static int neighbor(int group,int delta,int count){return Math.floorMod(group+delta,count);}
 static String caption(String path,String rootName){
  return path.isEmpty()?rootName:path.substring(path.lastIndexOf('/')+1);
 }
 final String name;
 final FolderTree parent;
 final Map<String,FolderTree> children=new LinkedHashMap<>();
 int first=-1;
 FolderTree(String name,FolderTree parent){this.name=name;this.parent=parent;}
 FolderTree add(String path,int track){
  FolderTree node=this;
  for(String part:path.split("/")){
   if(part.isEmpty())continue;
   FolderTree next=node.children.get(part);
   if(next==null){next=new FolderTree(part,node);node.children.put(part,next);}
   node=next;
  }
  node.first=track;
  return node;
 }
}
