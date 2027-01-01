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
  List<String> dirs=Arrays.asList("/А","/Кино","/Кино/1988","/Кино/1989/Диск 1","/Кино/1990","/Кино 2");
  FolderTree.Scope scope=FolderTree.scope("/Кино",dirs.size(),dirs::get);
  assert scope.first(3)==1&&scope.limit(3)==5;
  assert scope.first(5)==5&&scope.limit(0)==1;
  assert FolderTree.scope("",dirs.size(),dirs::get).limit(0)==6;
  assert FolderTree.scope("/Кино/1989",dirs.size(),dirs::get).first(3)==3;
  assert FolderTree.scope("/Кино/1990",dirs.size(),dirs::get).limit(4)==5;
  assert FolderTree.scope("/Нет",dirs.size(),dirs::get).path==null;
  System.out.println("Shuffle OK");
 }
}
