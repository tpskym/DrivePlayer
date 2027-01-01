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
 // Sort a parent and its descendants together, including names like "Rock" and "Rock 2".
 static int comparePaths(String a,String b){
  int n=Math.min(a.length(),b.length());
  for(int i=0;i<n;i++){
   char x=a.charAt(i),y=b.charAt(i);
   if(x!=y)return x=='/'?-1:y=='/'?1:x-y;
  }
  return Integer.compare(a.length(),b.length());
 }
 static final class Scope {
  final String path;
  final int start,end;
  Scope(String path,int start,int end){this.path=path;this.start=start;this.end=end;}
  int first(int group){return group>=start&&group<end?start:group;}
  int limit(int group){return group>=start&&group<end?end:group+1;}
 }
 static Scope scope(String path,int count,java.util.function.IntFunction<String> folder){
  if(path==null)return new Scope(null,0,0);
  String prefix=path+"/";
  int start=-1,end=0;
  for(int i=0;i<count;i++){
   String item=folder.apply(i);
   if(item.equals(path)||item.startsWith(prefix)){
    if(start<0)start=i;
    end=i+1;
   }else if(start>=0)break;
  }
  return start<0?new Scope(null,0,0):new Scope(path,start,end);
 }
 final String path;
 final String name;
 final FolderTree parent;
 final Map<String,FolderTree> children=new LinkedHashMap<>();
 int first=-1,firstBelow=-1;
 int startTrack(){return first>=0?first:firstBelow;}
 FolderTree(String name,FolderTree parent){this.name=name;this.parent=parent;this.path=parent==null?"":parent.path+"/"+name;}
 FolderTree add(String path,int track){
  FolderTree node=this;
  for(String part:path.split("/")){
   if(part.isEmpty())continue;
   if(node.firstBelow<0||track<node.firstBelow)node.firstBelow=track;
   FolderTree next=node.children.get(part);
   if(next==null){next=new FolderTree(part,node);node.children.put(part,next);}
   node=next;
  }
  node.first=track;
  return node;
 }
}
