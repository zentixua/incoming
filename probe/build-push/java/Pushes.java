package ua.zentix.destruction.law;
import java.util.*;
final class Pushes { public static void main(String[] a){ double[] last={.01,.02,.04,.08,.15,.3,.6,1,2,3}; double fine=Double.parseDouble(System.getProperty("fine","1"));
 for(double kpa:new double[]{14,35,70}) for(int i:new int[]{2,3,5,7,9}){ var h=Houses.kinds()[i]; StringBuilder s=new StringBuilder(String.format("%2.0f kPa %-22s",kpa,h.name())); int most=0,mine=0; double back=0,own=0;
  for(double t:last){ var c=new ua.zentix.laws.seam.Front.Curve(){ public double peak(double r){return 1000*kpa*1100/(1000+r);} public double push(double r){return peak(r)*t/2;} }; var l=Far.wash(h,-100,1,h.deep()/2,c,fine); int n=l.size(),all=h.at()[0].length,m=(int)l.stream().filter(g->!g.fell()).count(); own=Math.max(own,100.*(mine-m)/all); mine=Math.max(mine,m); back=Math.max(back,100.*(most-n)/all); most=Math.max(most,n); s.append(String.format(" %5.1f",100.*n/all)); }
  System.out.println(s+String.format("  back %.1f, of what the wave takes itself %.1f",back,own)); } } }
