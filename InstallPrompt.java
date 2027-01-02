package local.drive.player;

final class InstallPrompt {
 static boolean queue(long version,long shown,boolean manual){
  return version>0&&(manual||version>shown);
 }
 static boolean available(long version,long installed,boolean exists){
  return exists&&version>installed;
 }
}
