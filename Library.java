package local.drive.player;

import java.util.*;

final class Library {
 private static final Set<String> formats=new HashSet<>(Arrays.asList(
   "mp3","wav","flac","m4a","aac","ogg","opus","amr","mp4a","oga"));
 static boolean systemFolder(String name){
  return name.startsWith(".")||name.equalsIgnoreCase("__MACOSX")
    ||name.equalsIgnoreCase("System Volume Information")||name.equalsIgnoreCase("$RECYCLE.BIN");
 }
 static boolean audio(String name){
  int dot=name.lastIndexOf('.');
  return dot>0&&!name.startsWith(".")&&formats.contains(name.substring(dot+1).toLowerCase(Locale.ROOT));
 }
 static int next(int current,int failures,int total){
  return failures>=total?-1:(current+1)%total;
 }
}
