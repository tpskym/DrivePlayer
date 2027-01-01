package local.drive.player;
import java.util.*;
class OrderTest {
 public static void main(String[] args){
  Random random=new Random(14);
  for(int n:new int[]{1,2,3,7,100,1000}){
   FolderOrder order=new FolderOrder(13,13+n,random.nextLong(),13+n-1);
   assert order.current()==13+n-1;
   for(int round=0;round<50;round++){
    Set<Integer> seen=new HashSet<>();
    do{
     int track=order.current();
     assert track>=13&&track<13+n&&seen.add(track);
     if(order.last())break;
     int next=order.advance(1);
     assert order.advance(-1)==track;
     assert order.advance(1)==next;
    }while(true);
    assert seen.size()==n;
    FolderOrder restored=new FolderOrder(13,13+n,order.seed,order.anchor);
    assert Arrays.equals(restored.tracks,order.tracks);
    FolderOrder fresh=order.newRound(random);
    assert n<2||fresh.current()!=order.current();
    assert n<3||fresh.current()!=order.tracks[0];
    order=fresh;
   }
  }
  System.out.println("Shuffle OK");
 }
}
