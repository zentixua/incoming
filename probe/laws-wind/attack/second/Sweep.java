package ua.zentix.destruction.law;
import java.util.*;
final class Sweep { public static void main(String[] a){ double[] kg={.125,.25,.35,.5,.7,1,1.4,2,2.8,4,5.6,8,11,16,23,32}; Stuff K=Stuffs.BRICK,B=Stuffs.BOARDS,C=Stuffs.CONCRETE,L=Stuffs.LOG,S=Stuffs.MASONRY;
  LinkedHashMap<String,Object[]> m=new LinkedHashMap<>();
  Town t=new Town(); t.house(0,0,9,9,4,B,B); for(int x:new int[]{0,4,8})for(int z:new int[]{0,4,8}) if(x!=4||z!=4) t.box(x,0,z,x,4,z,L); m.put("board house 9x9 with log posts",new Object[]{t,new int[]{4,1,4}});
  m.put("brick keep, board shed",new Object[]{new Town().house(8,2,6,5,3,B,B).house(0,0,9,9,4,K,C),new int[]{11,1,4}});
  m.put("plain board hut 7x7",new Object[]{new Town().house(0,0,7,7,3,B,B),new int[]{3,1,3}}); m.put("plain brick hut 7x7, concrete",new Object[]{new Town().house(0,0,7,7,3,K,C),new int[]{3,1,3}}); m.put("brick 9x9 charge outside",new Object[]{new Town().house(0,0,9,9,4,K,C),new int[]{-3,1,4}}); m.put("boards 9x9 charge outside",new Object[]{new Town().house(0,0,9,9,4,B,B),new int[]{-3,1,4}});
  Town v=Twenty.village(K,C); m.put("village brick, concrete",new Object[]{v,new int[]{3,0,4}}); m.put("village brick, charge outside",new Object[]{v,new int[]{-3,1,4}}); m.put("village stone boards",new Object[]{Twenty.village(S,B),new int[]{3,0,4}}); m.put("cottage",new Object[]{Buildings.cottage(),new int[]{4,1,4}}); m.put("log hut",new Object[]{new Town().house(0,0,9,7,4,L,B),new int[]{4,1,3}});
  m.forEach((n,o)->{ Town q=(Town)o[0]; List<int[]> at=Winds.at(q); StringBuilder s=new StringBuilder(String.format("%-32s %4d:",n,at.size())); for(double k:kg){ Two w=Two.of(q,at,(int[])o[1],k); s.append(" "+k+"="+w.push+"/"+w.off.lost()+"/"+w.on.lost()+(w.back()>0?"_"+w.back():"")); } System.out.println(s); }); } }
