package local.drive.player;

import java.util.Random;

// Indices belong to one contiguous range in the sorted library.
final class FolderOrder {
 final int first;
 final int[] tracks;
 final long seed;
 final int anchor;
 int cursor;
 FolderOrder(int first,int end,long seed,int anchor){
  this.first=first;
  this.seed=seed;
  this.anchor=anchor;
  tracks=new int[end-first];
  Random r=new Random(seed);
  for(int i=0;i<tracks.length;i++)tracks[i]=first+i;
  for(int i=tracks.length-1;i>0;i--)swap(i,r.nextInt(i+1));
  if(anchor>=first&&anchor<end)swap(0,find(anchor));
 }
 private void swap(int a,int b){
  int value=tracks[a];tracks[a]=tracks[b];tracks[b]=value;
 }
 int find(int track){
  for(int i=0;i<tracks.length;i++)if(tracks[i]==track)return i;
  return -1;
 }
 int current(){return tracks[cursor];}
 boolean last(){return cursor==tracks.length-1;}
 int advance(int direction){
  cursor=Math.floorMod(cursor+direction,tracks.length);
  return current();
 }
 FolderOrder newRound(Random random){
  int n=tracks.length;
  int start=tracks[0];
  if(n>2)start=tracks[1+random.nextInt(n-2)];
  return new FolderOrder(first,first+n,random.nextLong(),start);
 }
}
