package ua.zentix.destruction.law;
import java.util.*;
final class Again3 { public static void main(String[] a)throws Exception{Town w=Examiner.windmill();int[][] at=Examiner.at(w);Stand s=new Stand(w,at[0],at[1],at[2]);s.here[s.at(6,5,2)]=false;
  var g=Stand.class.getDeclaredMethod("sag");g.setAccessible(true);var r=Stand.class.getDeclaredMethod("rubble");r.setAccessible(true);var h=Stand.class.getDeclaredMethod("hang",boolean.class);h.setAccessible(true);
  for(int k=0;k<5;k++){Object x=g.invoke(s),y=r.invoke(s);System.out.println("sag "+x+" rubble "+y+" hang "+h.invoke(s,false));}
  var f=Stand.class.getDeclaredField("hangs");f.setAccessible(true);Stand q=new Stand(w,at[0],at[1],at[2]);h.invoke(q,true);float[] v=(float[])f.get(q);int[] c=new int[2];for(float u:v)c[u>0?1:0]++;System.out.println("as found hanging blocks "+c[1]+", share at 6 8 3: "+v[q.at(6,8,3)]+", at 6 8 1: "+v[q.at(6,8,1)]);q.here[q.at(6,5,2)]=false;h.invoke(q,true);System.out.println("after one: share "+v[q.at(6,8,3)]+" at 6 6 2 "+v[q.at(6,6,2)]);
  float[] z=v;Map<Float,Integer> m=new TreeMap<>();for(float u:z)m.merge(u,1,Integer::sum);System.out.println(m);}}
