package ua.zentix.destruction.law;
import java.util.*;
import java.util.function.*;
final class Kernels {
  static final int L=256;
  static void axpy(int n,double[] a,double[] b,double[] s,double[] k,double[] o){for(int i=0;i<n;i++){double d=b[i]-a[i];o[i]=s[i]*d+k[i]*d;}}
  static void off(int n,double[] a,double[] b,int f){for(int i=0;i<n;i++)b[f+i]=a[i]+2*b[f+i];}
  static void mx(int n,double[] a,double[] b,double[] o){for(int i=0;i<n;i++)o[i]=Math.max(a[i],b[i]);}
  static void ab(int n,double[] a,double[] b,double[] o){for(int i=0;i<n;i++)o[i]=Math.abs(a[i])+b[i];}
  static void cross(int n,double s,double arm,double[] t,double[] a3,double[] ov,double[] ou,double[] a2,double[] a1){for(int i=0;i<n;i++)t[i]+=s*(a3[i]+(ov[i]*arm*a2[i]- -(ou[i]*arm)*a1[i]));}
  static void t(String n,Runnable r){for(int k=0;k<20000;k++)r.run();long z=System.nanoTime();for(int k=0;k<100000;k++)r.run();System.out.printf("%-8s %.3f ns a cell%n",n,(System.nanoTime()-z)/1e5/L);}
  public static void main(String[] x){double[][] a=new double[10][4*L];Random r=new Random(1);for(double[] b:a)for(int i=0;i<b.length;i++)b[i]=r.nextDouble()*1e-3;
    t("spring",()->axpy(L,a[0],a[1],a[2],a[3],a[4]));t("offset",()->off(L,a[0],a[1],300));t("max",()->mx(L,a[0],a[1],a[5]));t("abs",()->ab(L,a[0],a[1],a[5]));t("cross",()->cross(L,1,.5,a[6],a[1],a[2],a[3],a[4],a[5]));t("copy",()->System.arraycopy(a[0],33,a[7],0,L));}
}
