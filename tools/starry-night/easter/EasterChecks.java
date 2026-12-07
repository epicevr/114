import com.immortaladdon.vangogh.DomainPaintNetwork;
import com.immortaladdon.vangogh.vfx.EasterPortrait;
import io.netty.buffer.Unpooled;
import java.lang.reflect.InvocationTargetException;
import java.util.Random;
import java.util.UUID;
import net.minecraft.network.FriendlyByteBuf;

/** Exercise the real codec, all outcomes, malformed wire data and a seeded sampling audit. */
public final class EasterChecks {
    static int checks;
    static void need(boolean b,String reason){checks++;if(!b)throw new AssertionError(reason);}
    public static void main(String[] args)throws Exception{
        for(boolean day:new boolean[]{false,true})for(int roll=0;roll<10;roll++)
            need(EasterPortrait.choose(roll,day)==(roll==0?(day?2:1):0),"one successful bucket per ten, correct day/night");
        for(int bad:new int[]{-1,10,Integer.MAX_VALUE}){
            try{EasterPortrait.choose(bad,true);throw new AssertionError("invalid roll accepted");}
            catch(IllegalArgumentException expected){checks++;}
        }
        var write=DomainPaintNetwork.Packet.class.getDeclaredMethod("encode",DomainPaintNetwork.Packet.class,FriendlyByteBuf.class);
        var read=DomainPaintNetwork.Packet.class.getDeclaredMethod("decode",FriendlyByteBuf.class);
        write.setAccessible(true);read.setAccessible(true);
        for(int portrait=0;portrait<=2;portrait++)for(boolean yellow:new boolean[]{false,true})
        for(boolean river:new boolean[]{false,true})for(boolean stop:new boolean[]{false,true}){
            var p=new DomainPaintNetwork.Packet(new UUID(3,7),Long.MIN_VALUE,3.25,64,-8,179f,12f,120,300,stop,yellow,river,portrait);
            var b=new FriendlyByteBuf(Unpooled.buffer());
            try{
                write.invoke(null,p,b);int length=b.readableBytes();
                need(b.getUnsignedByte(length-1)==portrait,"wire carries selected portrait, independent of domain palette");
                need(p.equals(read.invoke(null,b))&&!b.isReadable(),"all state fields survive actual byte buffer");
                for(int size=0;size<length;size++){
                    var cut=new FriendlyByteBuf(b.copy(0,size));
                    try{read.invoke(null,cut);throw new AssertionError("truncated packet accepted");}
                    catch(InvocationTargetException expected){need(expected.getCause() instanceof IndexOutOfBoundsException,"truncated state rejected");}
                    finally{cut.release();}
                }
                for(int bad:new int[]{3,127,255}){
                    b.setByte(length-1,bad);b.readerIndex(0);
                    try{read.invoke(null,b);throw new AssertionError("bad portrait accepted");}
                    catch(InvocationTargetException expected){need(expected.getCause() instanceof IllegalArgumentException,"unknown portrait rejected");}
                }
            }finally{b.release();}
        }
        var optional=DomainPaintNetwork.class.getDeclaredMethod("compatible",String.class);optional.setAccessible(true);
        need((boolean)optional.invoke(null,"2"),"sidecar v2 accepted");
        need(!(boolean)optional.invoke(null,"1"),"v1 cannot silently decode new payload");
        need((boolean)optional.invoke(null,net.minecraftforge.network.NetworkRegistry.ABSENT.version()),"sidecar remains optional");
        Random r=new Random(20261207);int hits=0;
        for(int i=0;i<200000;i++)if(EasterPortrait.choose(r.nextInt(10),(i&1)==0)!=0)hits++;
        need(hits>19500&&hits<20500,"independent ten-way rolls statistically match ten percent");
        System.out.println("PASS easter checks="+checks+"; all 24 wire combinations; seeded 200000 casts hits="+hits);
    }
}
