package local.drive.player;

class PromptTest {
 public static void main(String[] args){
  assert InstallPrompt.queue(31,0,false);
  assert !InstallPrompt.queue(31,31,false);
  assert InstallPrompt.queue(31,31,true);
  assert InstallPrompt.queue(32,31,false);
  assert InstallPrompt.available(31,30,true);
  assert !InstallPrompt.available(31,31,true);
  assert !InstallPrompt.available(31,30,false);
  assert !InstallPrompt.available(0,30,true);
  System.out.println("Install prompt OK");
 }
}
