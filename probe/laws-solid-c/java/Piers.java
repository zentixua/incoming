package ua.zentix.destruction.law;
import java.util.*;
/** Flats of six storeys whose third storey is gone but for a pier in each long front, one to eight blocks wide, with three storeys on them (#1799): how many blocks stay up. By hand a brick bears 1.25 MN, 0.8 three high; two wide each gets 0.8, and twice that at once. */
final class Piers { public static void main(String[] a){ for (int wide=1; wide<=8; wide++) { Town t=new Town(); List<int[]> at=new ArrayList<>();
 for (int s=0;s<6;s++) for (int x=0;x<25;x++) for (int z=0;z<13;z++) for (int y=4*s;y<4*s+4;y++) { boolean f=y%4==3, w=x==0||x==24||z==0||z==12||x%8==0||z==6; if (!f&&!w) continue; t.set(x,y,z,f?Stuffs.CONCRETE:Stuffs.BRICK); at.add(new int[]{x,y,z}); }
 int n=at.size(); int[][] p=new int[3][n]; for (int i=0;i<n;i++) for (int k=0;k<3;k++) p[k][i]=at.get(i)[k]; Stand s=new Stand(t,p[0],p[1],p[2]); int left=0, above=0; for (int i=0;i<s.n;i++) { int x=s.x[i],y=s.y[i],z=s.z[i]; boolean pier=(z==0||z==12)&&x>=17-wide/2-(wide%2)&&x<17-wide/2-(wide%2)+wide; if (y>=8&&y<11&&!pier) s.here[i]=false; if (y>=11&&(x<13||x>20)) s.here[i]=false; if (s.here[i]&&y>=11) above++; }
 s.settle(); int stay=0; for (int i=0;i<s.n;i++) if (s.here[i]&&s.y[i]>=11) stay++; System.out.println("two piers "+wide+" wide: over them "+above+" blocks, stay "+stay); } } }
