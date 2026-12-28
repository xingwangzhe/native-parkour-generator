package io.github.xingwangzhe.nativeparkour;

import java.util.*;
import io.github.xingwangzhe.nativeparkour.CoursePlan.*;

public class CoursePlanTest {
    private static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);}
    private static void validate(Course c) {
        check(c.equals(CoursePlan.create(c.seed(),c.sections(),c.lanes(),c.difficulty())),"seed not repeatable");
        Map<Integer,List<Platform>> groups=new TreeMap<>();
        long sum=0;
        for(Platform p:c.platforms()){
            groups.computeIfAbsent(p.index(),k->new ArrayList<>()).add(p);
            check(p.minX()<=p.maxX()&&p.startZ()<=p.endZ()&&p.y()>=-2&&p.y()<=3,"platform bounds");
            sum+=p.volume();
        }
        check(groups.size()==c.sections()+1 && c.blocks()==sum&&sum<=260000,"group or block count");
        var previous=groups.get(0);
        Platform start=previous.getFirst(),finish=groups.get(c.sections()).getFirst();
        check(start.material()==Material.START&&finish.material()==Material.FINISH,"endpoints");
        check(c.length()==finish.endZ()-start.startZ()+1,"incorrect physical length");
        Platform firstCheckpoint=groups.get(6).getFirst();
        check(c.firstCheckpoint()>12&&c.firstCheckpoint()>=firstCheckpoint.startZ()&&c.firstCheckpoint()<=firstCheckpoint.endZ(),"first checkpoint");
        for(int step=1;step<=c.sections();step++){
            List<Platform> curr=groups.get(step);
            boolean shared=step%6==0||step==c.sections();
            check(curr.size()==(shared?1:c.lanes()),"number of lanes");
            for(int lane=0;lane<c.lanes();lane++){
                Platform a=previous.get(previous.size()==1?0:lane), b=curr.get(shared?0:lane);
                int gap=b.startZ()-a.endZ()-1;
                check(gap>=1&&gap<=c.difficulty().maxGap&&Math.abs(b.y()-a.y())<=1&&(b.y()<=a.y()||gap==1),"jump bounds");
                check(Math.min(a.maxX(),b.maxX())-Math.max(a.minX(),b.minX())+1>=4,"no aligned runway");
                check(b.endZ()-b.startZ()+1>=3,"no landing room");
                if(c.difficulty()==Difficulty.CROWD){
                    int length=b.endZ()-b.startZ()+1;
                    check(length>=14&&length<=18&&gap==1&&b.y()==0,"crowd landing or gap");
                    if(!shared)check(b.maxX()-b.minX()+1==7&&b.minX()+b.maxX()==2*(lane*8-(c.lanes()-1)*4),"crowd lane drift");
                }
                if(!shared){
                    check(b.lane()==lane,"lane mismatch");
                    if(lane>0)check(curr.get(lane-1).maxX()<b.minX(),"lane overlap");
                }else check(b.lane()==-1,"checkpoint must span lanes");
            }
            previous=curr;
        }
    }
    private static void invalid(int sections,int lanes){
        try{CoursePlan.create(1,sections,lanes,Difficulty.NORMAL);throw new AssertionError("invalid accepted");}
        catch(IllegalArgumentException expected){}
    }
    public static void main(String[] args){
        int cases=0;
        for(long seed=0;seed<200;seed++)for(var d:Difficulty.values())for(int lanes:new int[]{1,6,12}){
            validate(CoursePlan.create(seed,60,lanes,d));cases++;
        }
        System.out.println("PASS "+cases+" deterministic geometry cases");
        int edge=0;
        for(long seed:new long[]{Long.MIN_VALUE,Long.MAX_VALUE})for(var d:Difficulty.values())
        for(int sections:new int[]{6,7,159,160})for(int lanes:new int[]{1,12}){
            validate(CoursePlan.create(seed,sections,lanes,d));edge++;
        }
        invalid(5,1);invalid(161,1);invalid(10,0);invalid(10,13);
        System.out.println("PASS "+edge+" geometry boundary cases and 4 rejected argument cases");
    }
}
