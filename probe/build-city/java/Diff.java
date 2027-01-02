package ua.zentix.destruction.law;
import java.util.*;
/** A short push beside {@link Blown}, by where the blocks are that only it takes. {@code OPT=-Dnear=0}: its gas left out. */
final class Diff { public static void main(String[] a){
 for (int i : new int[]{3,7}) for (int d : new int[]{75,52}) { City c=new City(64); City.House h=c.put(City.kinds()[i],-8,-5); var w=swift.Sweep.Wave.tnt(900); City.Front f=new City.Front(c,-d,1,0,w,d+60); f.sweep.field(f::note);
 Blow b=Blow.of(f,w,-d,1,0,h,c.from(h)); Set<Integer> own=new HashSet<>(); for(int v:b.lost) own.add(v);
 List<int[]> at=new ArrayList<>(); for(int k=0;k<h.at()[0].length;k++) at.add(new int[]{h.at()[0][k],h.at()[1][k],h.at()[2][k]});
 int front=0,back=0,sides=0,roof=0,floor=0,inner=0,fell=0,n=0,pan=0; double last=0;
 for(Blown.Gone g:Blown.burst(c.from(h),at,-d-h.x(),1,-h.z(),900)){ n++; if(own.contains(g.x()<<16|g.y()<<8|g.z())) continue; if(g.fell()){fell++;continue;} if(h.kind().town().at(g.x(),g.y(),g.z())==Stuffs.GLASS){pan++;continue;} last=Math.max(last,g.when()); if(g.y()==9) roof++; else if(g.y()==4) floor++; else if(g.x()==0) front++; else if(g.x()==16) back++; else if(g.z()==0||g.z()==10) sides++; else inner++; }
 System.out.printf("%s %d m: theirs %d, ours %d; only theirs: panes %d front %d back %d sides %d roof %d floor %d inner %d, fell %d, last at %.3f s%n",h.kind().name(),d,n,own.size(),pan,front,back,sides,roof,floor,inner,fell,last);} } }
