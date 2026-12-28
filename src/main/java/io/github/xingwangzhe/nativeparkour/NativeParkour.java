package io.github.xingwangzhe.nativeparkour;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.LongArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.permissions.Permissions;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import java.util.*;

/** Places native Minecraft blocks directly; no video-rendering or combat-mod dependency. */
public final class NativeParkour implements ModInitializer {
    private static final int BUDGET=512;
    private static final int HEADROOM=3; // player height plus head clearance on takeoff
    private static final Map<MinecraftServer,Job> JOBS=new WeakHashMap<>();
    public record Placement(BlockPos pos,BlockState state){}
    private record Job(CommandSourceStack source,List<Placement> blocks,int cursor,boolean placing){}
    @Override public void onInitialize(){
        CommandRegistrationCallback.EVENT.register((dispatcher,registry,env)->{
            var root=Commands.literal("nativeparkour").requires(s->s.permissions().hasPermission(Permissions.COMMANDS_GAMEMASTER));
            var difficulty=Commands.argument("difficulty",StringArgumentType.word()).suggests((c,b)->{for(var mode:CoursePlan.Difficulty.values()){var name=mode.name().toLowerCase(Locale.ROOT);if(name.startsWith(b.getRemainingLowerCase()))b.suggest(name);}return b.buildFuture();}).executes(c->{try{
                var plan=CoursePlan.create(LongArgumentType.getLong(c,"seed"),IntegerArgumentType.getInteger(c,"sections"),IntegerArgumentType.getInteger(c,"lanes"),CoursePlan.Difficulty.valueOf(StringArgumentType.getString(c,"difficulty").toUpperCase(Locale.ROOT)));
                var src=c.getSource();return start(src,plan,BlockPos.containing(src.getPosition()).below());
            }catch(IllegalArgumentException e){c.getSource().sendFailure(Component.literal(e.getMessage()));return 0;}});
            root.then(Commands.literal("generate").then(Commands.argument("seed",LongArgumentType.longArg()).then(Commands.argument("sections",IntegerArgumentType.integer(6,160)).then(Commands.argument("lanes",IntegerArgumentType.integer(1,12)).then(difficulty)))));
            var paths=Commands.argument("paths",IntegerArgumentType.integer(1,4)).executes(c->{try{
                var plan=SpatialCoursePlan.create(LongArgumentType.getLong(c,"seed"),IntegerArgumentType.getInteger(c,"steps"),IntegerArgumentType.getInteger(c,"width"),IntegerArgumentType.getInteger(c,"depth"),IntegerArgumentType.getInteger(c,"height"),IntegerArgumentType.getInteger(c,"paths"));
                var src=c.getSource();return startSpatial(src,plan,BlockPos.containing(src.getPosition()).below());
            }catch(IllegalArgumentException e){c.getSource().sendFailure(Component.literal(e.getMessage()));return 0;}});
            var height=Commands.argument("height",IntegerArgumentType.integer(0,80)).then(paths);
            var depth=Commands.argument("depth",IntegerArgumentType.integer(7,255)).then(height);
            var width=Commands.argument("width",IntegerArgumentType.integer(31,255)).then(depth);
            var steps=Commands.argument("steps",IntegerArgumentType.integer(6,160)).then(width);
            root.then(Commands.literal("spatial").then(Commands.argument("seed",LongArgumentType.longArg()).then(steps)));
            root.then(Commands.literal("status").executes(c->{var job=JOBS.get(c.getSource().getServer());c.getSource().sendSuccess(()->Component.literal(job==null?"No active build":(job.placing?"Placing ":"Checking ")+job.cursor+"/"+job.blocks.size()),false);return 1;}));
            root.then(Commands.literal("cancel").executes(c->{var j=JOBS.remove(c.getSource().getServer());c.getSource().sendSuccess(()->Component.literal(j==null?"No active build":"Build stopped; already placed blocks were preserved."),false);return 1;}));
            dispatcher.register(root);
        });
        ServerTickEvents.END_SERVER_TICK.register(NativeParkour::tick);
        net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents.SERVER_STOPPED.register(JOBS::remove);
    }
    public static List<Placement> placements(CoursePlan.Course plan,BlockPos origin){
        ArrayList<Placement> list=new ArrayList<>();
        for(var p:plan.platforms()){
            BlockState block=block(p.material());
            for(int x=p.minX();x<=p.maxX();x++)for(int z=p.startZ();z<=p.endZ();z++)list.add(new Placement(origin.offset(x,p.y(),z),block));
        }
        return List.copyOf(list);
    }
    private static BlockState block(CoursePlan.Material material){
        return switch(material){
                case START,CHECKPOINT -> Blocks.SMOOTH_QUARTZ.defaultBlockState();case FINISH -> Blocks.EMERALD_BLOCK.defaultBlockState();
                case GRASS -> Blocks.GRASS_BLOCK.defaultBlockState();case SPRUCE -> Blocks.SPRUCE_PLANKS.defaultBlockState();case BRICK -> Blocks.STONE_BRICKS.defaultBlockState();
                case CHERRY -> Blocks.CHERRY_PLANKS.defaultBlockState();case PRISMARINE -> Blocks.PRISMARINE_BRICKS.defaultBlockState();};
    }
    public static List<Placement> spatialPlacements(SpatialCoursePlan.Course plan,BlockPos origin){
        ArrayList<Placement> list=new ArrayList<>();
        for(var t:plan.tiles()){
            BlockState state=block(t.material());
            for(int dx=-SpatialCoursePlan.HALF;dx<=SpatialCoursePlan.HALF;dx++)
                for(int dz=-SpatialCoursePlan.HALF;dz<=SpatialCoursePlan.HALF;dz++)
                    list.add(new Placement(origin.offset(t.x()+dx,t.y(),t.z()+dz),state));
        }
        return List.copyOf(list);
    }
    public static int startSpatial(CommandSourceStack source,SpatialCoursePlan.Course plan,BlockPos origin){
        return begin(source,spatialPlacements(plan,origin),"spatial course "+plan.actualWidth()+"x"+plan.actualDepth()+" blocks, "+plan.steps()+" spine jumps, "+plan.height()+" rise, "+plan.forks().size()+" forks");
    }
    public static int start(CommandSourceStack source,CoursePlan.Course plan,BlockPos origin){
        return begin(source,placements(plan,origin),"course length "+plan.length());
    }
    private static int begin(CommandSourceStack source,List<Placement> blocks,String summary){
        var server=source.getServer();if(JOBS.containsKey(server)){source.sendFailure(Component.literal("Another parkour build is active."));return 0;}
        if(blocks.size()>260000){source.sendFailure(Component.literal("Course too large."));return 0;}
        // Refuse to overwrite existing blocks: preflight every placement before writing any.
        JOBS.put(server,new Job(source,blocks,0,false));source.sendSuccess(()->Component.literal("Checking "+blocks.size()+" positions; "+summary),false);return 1;
    }
    private static void stop(MinecraftServer server,Job job,String reason,BlockPos pos){
        JOBS.remove(server);
        String outcome=job.placing?"Already placed blocks were kept; no existing blocks were replaced.":"No blocks were placed. Try an empty area above ground.";
        job.source.sendFailure(Component.literal("Build stopped: "+reason+" at "+pos.toShortString()+". "+outcome));
        System.out.println("NATIVE_PARKOUR_STOP phase="+(job.placing?"placing":"checking")+" reason="+reason+" pos="+pos.toShortString());
    }
    private static void tick(MinecraftServer server){
        Job job=JOBS.get(server);
        if(job==null)return;
        ServerLevel level=job.source.getLevel();
        int limit=Math.min(job.cursor+BUDGET,job.blocks.size());
        boolean openedChunk=false;
        int i=job.cursor;
        for(;i<limit;i++){
            var p=job.blocks.get(i);
            if(!level.isInWorldBounds(p.pos)||!level.isInWorldBounds(p.pos.above(HEADROOM))||!level.getWorldBorder().isWithinBounds(p.pos)){
                stop(server,job,"outside build height or world border",p.pos);return;
            }
            // A course can cross many chunks. Never initiate multiple synchronous chunk loads in one tick.
            if(!level.hasChunkAt(p.pos)){
                if(openedChunk)break;
                openedChunk=true;
            }
            // Check again during placement: a player could change a checked cell between server ticks.
            for(int h=0;h<=HEADROOM;h++){
                var at=h==0?p.pos:p.pos.above(h);
                if(!level.getBlockState(at).isAir()){
                    stop(server,job,h==0?"occupied platform":"insufficient headroom",at);return;
                }
            }
            if(job.placing&&!level.setBlock(p.pos,p.state,Block.UPDATE_CLIENTS,16)){
                stop(server,job,"cannot place block",p.pos);return;
            }
        }
        if(i<job.blocks.size())JOBS.put(server,new Job(job.source,job.blocks,i,job.placing));
        else if(!job.placing)JOBS.put(server,new Job(job.source,job.blocks,0,true));
        else{
            JOBS.remove(server);
            job.source.sendSuccess(()->Component.literal("Native parkour map placed: "+job.blocks.size()+" blocks."),true);
            System.out.println("NATIVE_PARKOUR_COMPLETE blocks="+job.blocks.size());
        }
    }
}
