package io.github.xingwangzhe.nativeparkour;

import java.util.*;

/** Independent seeded course planner. All coordinates are integer vanilla block positions. */
public final class CoursePlan {
    public enum Difficulty { EASY(1,0), NORMAL(2,1), ADVANCED(3,1), CROWD(1,0);
        final int maxGap, maxRise;
        Difficulty(int gap,int rise){maxGap=gap;maxRise=rise;}
    }
    public enum Material { START, GRASS, SPRUCE, BRICK, CHERRY, PRISMARINE, CHECKPOINT, FINISH }
    public record Platform(int index,int lane,int minX,int maxX,int y,int startZ,int endZ,Material material) {
        public long volume(){return (long)(maxX-minX+1)*(endZ-startZ+1);}
    }
    public record Course(long seed,int sections,int lanes,Difficulty difficulty,List<Platform> platforms,int length,int firstCheckpoint,long blocks) {
        public Course { platforms=List.copyOf(platforms); }
    }
    private CoursePlan(){}
    public static Course create(long seed,int sections,int lanes,Difficulty difficulty){
        Objects.requireNonNull(difficulty);
        if(sections<6||sections>160||lanes<1||lanes>12)throw new IllegalArgumentException("sections 6..160; lanes 1..12");
        SplittableRandom random=new SplittableRandom(seed);
        List<Platform> result=new ArrayList<>();
        boolean crowd=difficulty==Difficulty.CROWD;
        int half=lanes*4+3,z=12,y=0,slide=0,checkpoint=-1;
        result.add(new Platform(0,-1,-half,half,0,-9,z,Material.START));
        Material[] palette={Material.GRASS,Material.SPRUCE,Material.BRICK,Material.CHERRY,Material.PRISMARINE};
        for(int n=1;n<=sections;n++){
            int from=z+2+(n<=6?0:random.nextInt(difficulty.maxGap));
            int size=crowd?14+random.nextInt(5):3+random.nextInt(3),newY=crowd||n<=6?0:Math.max(-2,Math.min(3,y+random.nextInt(-difficulty.maxRise,difficulty.maxRise+1)));
            // Longer gaps only on level or downhill platforms; this is an intentionally conservative route profile.
            if(newY>y)from=Math.min(from,z+2);
            if(!crowd)slide=Math.max(-2,Math.min(2,slide+random.nextInt(-1,2)));
            if(n%6==0||n==sections){
                if(!crowd)size=7;
                result.add(new Platform(n,-1,-half,half,newY,from,from+size-1,n==sections?Material.FINISH:Material.CHECKPOINT));
                if(checkpoint<0)checkpoint=(from+from+size-1)/2;
            }else{
                Material m=palette[random.nextInt(palette.length)];
                for(int lane=0;lane<lanes;lane++){
                    int cx=(lane*8-(lanes-1)*4)+slide;
                    int laneHalf=crowd?3:2;
                    result.add(new Platform(n,lane,cx-laneHalf,cx+laneHalf,newY,from,from+size-1,m));
                }
            }
            z=from+size-1;y=newY;
        }
        long amount=result.stream().mapToLong(Platform::volume).sum();
        return new Course(seed,sections,lanes,difficulty,result,z-result.getFirst().startZ()+1,checkpoint,amount);
    }
    public static void main(String[] args){
        long seed=args.length>0?Long.parseLong(args[0]):721;int sections=args.length>1?Integer.parseInt(args[1]):60;int lanes=args.length>2?Integer.parseInt(args[2]):6;
        Difficulty d=args.length>3?Difficulty.valueOf(args[3].toUpperCase(Locale.ROOT)):Difficulty.NORMAL;Course c=create(seed,sections,lanes,d);
        System.out.printf(Locale.ROOT,"seed=%d sections=%d lanes=%d length=%d checkpoint=%d blocks=%d%n",c.seed,c.sections,c.lanes,c.length,c.firstCheckpoint,c.blocks);
        for(Platform p:c.platforms)System.out.printf(Locale.ROOT,"%d,%d,%d,%d,%d,%d,%d,%s%n",p.index,p.lane,p.minX,p.maxX,p.y,p.startZ,p.endZ,p.material);
    }
}
