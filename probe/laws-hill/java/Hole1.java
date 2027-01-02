package ua.zentix.destruction.law;
import java.util.*;
/** One block of soil taken beside a house over a cellar, lost untouched / with 9 kg inside, by how much of the soil is listed: the soil at the edge of the hole goes alone, whatever the house is. */
final class Hole1 { public static void main(String[] a){ 
 for (String hn: new String[]{"wood","brick"}) for (int margin : new int[]{0,1,2,3}) { Ruin.Scene s=Ruin.scenes(List.of(hn),margin,margin==0?0:3).stream().filter(q->q.land().equals("cellar")&&q.where().equals("inside")).findFirst().get(); StringBuilder b=new StringBuilder(hn+" margin "+margin+":");
  for (int[] h : new int[][]{null,{13,4},{14,4},{15,4},{-1,4},{-2,4},{-3,4},{5,9},{5,10},{5,-1},{5,-2}}) { Cells t=(x,y,z)->h!=null&&x==h[0]&&z==h[1]&&y==Ruin.F-1?Stuff.AIR:s.t().at(x,y,z); List<int[]> at=s.at().stream().filter(p->t.at(p[0],p[1],p[2])!=Stuff.AIR).toList();
   Stand q=Blown.stand(t,at); q.settle(); Set<Long> l=Ruin.lost(t,at,s.c(),9); b.append(" "+(h==null?"none":h[0]+","+h[1])+" "+q.lost()+"/"+l.size()); }
  System.out.println(b);} } }
