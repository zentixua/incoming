package ua.zentix.destruction.law;
import java.util.*;
final class Nine { public static void main(String[] a){ int reps=a.length == 0 ? 4 : Integer.parseInt(a[0]);
  for(int rep=0;rep<reps;rep++) for(int i:new int[]{0,1,2,3}) for(double[] q:new double[][]{{11.7e3,1},{35e3,.9},{35e3,3},{70e3,.7}}) for(int way=0;way<2;way++){ var h=Houses.kinds()[i]; double R=2000,near=100;
    var c=new ua.zentix.laws.seam.Front.Curve(){ public double peak(double r){return q[0]*(R+near)/(R+r);} public double push(double r){return peak(r)*q[1]/2;} };
    var l=Far.wash(h,way==0?-100:h.wide()/2,1,way==0?h.deep()/2:-100,c,1); Blown b=Far.last;
    if(rep==reps-1) System.out.printf("%-22s %.0f kPa %.1f s %d: %s; rest state %.0f ms, front %.0f ms, all together %.0f ms%n",h.name(),q[0]/1e3,q[1],way,Far.say(h,l),Far.rest,Far.front,Far.rest+Far.front+Far.ms); } } }
