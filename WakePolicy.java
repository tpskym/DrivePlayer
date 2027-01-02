package local.drive.player;

final class WakePolicy {
 static boolean shouldReturn(long off,long now,boolean restarted){
  if(off<0||now<off)return restarted;
  return now-off>=600_000L;
 }
}
