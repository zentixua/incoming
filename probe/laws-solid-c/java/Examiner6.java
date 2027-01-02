package ua.zentix.destruction.law;
final class Examiner6 {
    static void h(String n,Town t,int ax,int[] sl,int[]... b){Examiner.hang(t,Examiner.at(t),n,ax,sl,b);}
    public static void main(String[] a){
        h("L brick: ground storey front+left walls out",Examiner.lshape(Stuffs.BRICK,Stuffs.CONCRETE),2,new int[]{0,3,6,14},Examiner.b(0,0,0,13,2,0),Examiner.b(0,0,1,0,2,14));
        h("L brick: ground storey all but one corner post and back bit",Examiner.lshape(Stuffs.BRICK,Stuffs.CONCRETE),2,new int[]{0,3,6,14},Examiner.b(1,0,0,13,2,14),Examiner.b(0,0,1,0,2,13),Examiner.b(13,0,7,13,2,7));
        h("L wood: same",Examiner.lshape(Stuffs.BOARDS,Stuffs.BOARDS),2,new int[]{0,3,6,14},Examiner.b(1,0,0,13,2,14),Examiner.b(0,0,1,0,2,13),Examiner.b(13,0,7,13,2,7));
        h("cottage: both long walls out to the eaves",Examiner.cot(0,0,new Town(),Examiner.B,Examiner.L,Examiner.B),0,new int[]{0,2,4,8},Examiner.b(1,0,0,7,3,0),Examiner.b(1,0,6,7,3,6));
        h("cottage: all walls and posts but one corner",Examiner.cot(0,0,new Town(),Examiner.B,Examiner.L,Examiner.B),0,new int[]{0,2,4,8},Examiner.b(1,0,0,8,3,6),Examiner.b(0,0,1,0,3,6));
        h("cottage: everything of the walls one course at y=1 but the 4 posts",Examiner.cot(0,0,new Town(),Examiner.B,Examiner.L,Examiner.B),0,new int[]{0,4,8},Examiner.b(1,1,0,7,1,6),Examiner.b(0,1,1,8,1,5));
        h("stilt: three front posts",Examiner.stilt(),2,new int[]{0,4,8},Examiner.b(0,0,0,8,4,0));
        h("stilt: six of nine posts",Examiner.stilt(),0,new int[]{0,4,8},Examiner.b(0,0,0,8,4,4));
        h("church: tower foot three sides",Examiner.church(),2,new int[]{-5,-3,-1,10},Examiner.b(2,0,-5,6,2,-2));
        h("church: one long wall",Examiner.church(),2,new int[]{0,10,20},Examiner.b(0,0,1,0,7,19));
        h("windmill: half the foot",Examiner.windmill(),2,new int[]{2,6,10},Examiner.b(0,0,0,6,2,12));
        h("aqueduct: one pier",Examiner.aqueduct(),2,new int[]{0,1},Examiner.b(10,0,0,11,6,2));
        h("aqueduct: keystones of middle arch",Examiner.aqueduct(),2,new int[]{0,1},Examiner.b(15,8,0,16,10,2));
        h("tree: trunk cut",Examiner.tree(),2,new int[]{4,6},Examiner.b(4,1,4,4,1,4));
        h("tree: trunk cut beside a wall it touches",Examiner.tree().box(8,0,0,8,9,8,Examiner.K),2,new int[]{4,6},Examiner.b(4,1,4,4,1,4));
        h("mushroom: three of four shaft columns",Examiner.mushroom(),2,new int[]{0,5,6},Examiner.b(5,3,5,6,3,5),Examiner.b(5,3,6,5,3,6));
        h("colonnade: two columns of one side",Examiner.colonnade(),2,new int[]{0,6,12},Examiner.b(6,0,0,12,5,0));
        h("manor: middle storey all gone but one wall",Examiner5.manor(21,21,3),2,new int[]{0,5,10},Examiner.b(0,5,0,20,8,9),Examiner.b(0,5,11,20,8,20));
        // tree crown over a house roof, its trunk gone; tower leaning on a house; stairwell
        Town t=Examiner.cot(0,0,new Town(),Examiner.B,Examiner.L,Examiner.B);t.box(9,0,0,13,25,4,Examiner.M).box(10,0,1,12,25,3,Stuff.AIR);
        h("stone tower 26 high beside a wooden cottage it touches, tower's foot gone",t,2,new int[]{0,2,4},Examiner.b(9,0,0,13,2,4));
    }
}
