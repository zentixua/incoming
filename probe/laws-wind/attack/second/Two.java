package ua.zentix.destruction.law;
import java.util.*;
import java.lang.reflect.*;
/** One blast, with rule 9 and without. */
final class Two {
    static Method TIP,SETTLE; static { try { for(Method m:Stand.class.getDeclaredMethods()){ if(m.getName().equals("tip")&&m.isVarArgs()){TIP=m;m.setAccessible(true);} if(m.getName().equals("settle")&&m.getParameterCount()==0){SETTLE=m;m.setAccessible(true);} } } catch(Exception e){throw new Error(e);} }
    Stand on,off; int push;
    static void without(Stand s,boolean[] b,Stand.Push... by){ try { TIP.invoke(s,null,1.0,by); for(int i=0;i<s.n;i++) if(b[i]) s.here[i]=s.fell[i]=false; SETTLE.invoke(s); } catch(Exception e){ throw new Error(e);} }
    static Two of(Town t,List<int[]> at,int[] c,double kg){ Two r=new Two(); r.on=Blown.stand(t,at); r.off=Blown.stand(t,at); Blown j=new Blown(t,r.on,c,kg,1); for(boolean x:j.broken) if(x) r.push++; without(r.off,j.broken.clone(),j.px,j.pz); r.on.blow(j.broken,j.px,j.pz); return r; }
    int back(){int q=0; for(int i=0;i<on.n;i++) if(on.here[i]&&!off.here[i]) q++; return q;}
    int more(){int q=0; for(int i=0;i<on.n;i++) if(!on.here[i]&&off.here[i]) q++; return q;}
    /** farthest of what only the rule took, from the charge */
    double far(int[] c){double q=0; for(int i=0;i<on.n;i++) if(!on.here[i]&&off.here[i]) q=Math.max(q,Math.sqrt(Math.pow(on.x[i]-c[0],2)+Math.pow(on.y[i]-c[1],2)+Math.pow(on.z[i]-c[2],2))); return q;}
    public static void main(String[] a){ int from=Integer.parseInt(a[0]),to=Integer.parseInt(a[1]); long end=System.nanoTime()+(long)(Double.parseDouble(a[2])*1e9); double[] KG={.25,.5,1,2,4,8}; int ran=0;
        for(int seed=from;seed<to&&System.nanoTime()<end;seed++){ Fz f=Fz.of(seed); int n=f.at.size(); if(n==0||n>600) continue; Random r=new Random(seed); int[] b=f.box(),c=null; boolean out=r.nextInt(3)==0;
            for(int q=0;q<199&&c==null;q++){ int m=out?3:0; int[] p={b[0]-m+r.nextInt(b[3]-b[0]+1+2*m),b[1]+r.nextInt(3),b[2]-m+r.nextInt(b[5]-b[2]+1+2*m)}; if(!f.t.at(p[0],p[1],p[2]).solid()) c=p; } if(c==null) continue; ran++;
            try { StringBuilder s=new StringBuilder("#"+seed+" n="+n+" at "+Arrays.toString(c)+(out?" o":" i")+" kg:push/off/on"); int mOn=0,mOff=0; String flag="";
                Two hold=null;
                for(double kg:KG){ Two w=of(f.t,f.list(),c,kg); int l=w.on.lost(),o=w.off.lost(); s.append(" "+kg+":"+w.push+"/"+o+"/"+l); if(w.back()>0) flag+=" BACK"+w.back()+"@"+kg; if(l<mOn-.05*n&&l<mOn-3) flag+=" LESS"+(mOn-l)+"(off "+(mOff-o)+")@"+kg; if(l-o>.15*n) flag+=" MUCH"+(l-o)+"@"+kg+"far"+(int)w.far(c); if(w.push<=3&&l-o>5) flag+=" TRIFLE"+(l-o)+"@"+kg; mOn=Math.max(mOn,l); mOff=Math.max(mOff,o); hold=w; }
                int k=1+r.nextInt(7); Fz g=f.turned(k); for(double kg:new double[]{.5,2}){ Two w=of(f.t,f.list(),c,kg),v=of(g.t,g.list(),Fz.tp(c,k),kg); int d9=Fz.diff(f,w.on,g,v.on,k),d0=Fz.diff(f,w.off,g,v.off,k); if(d9+d0>0) flag+=" TURN"+d9+"(off "+d0+")k"+k+"@"+kg; }
                System.out.println(s+" |"+flag);
            } catch(Throwable e){ Throwable q=e; while(q.getCause()!=null) q=q.getCause(); System.out.println("#"+seed+" THROW "+q+" "+Arrays.toString(Arrays.copyOf(q.getStackTrace(),4))); } }
        System.out.println("ran "+ran); }
}
