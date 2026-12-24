package it.lingua;
import java.io.*; import java.util.*; import java.lang.reflect.*; import net.minecraft.network.protocol.P; import net.minecraft.network.protocol.game.*; import net.kyori.adventure.text.Component; import org.bukkit.inventory.ItemStack; import org.bukkit.inventory.meta.ItemMeta; import io.netty.channel.*; import io.netty.channel.embedded.EmbeddedChannel;
public class Tubo {
  static net.minecraft.network.chat.Component c(String s){return new net.minecraft.network.chat.Component(Component.text(s));}
  public static class Ogg extends ItemStack { ItemMeta m; public Ogg(ItemMeta m){this.m=m;} public boolean hasItemMeta(){return m!=null;} public ItemMeta getItemMeta(){return m;} public boolean setItemMeta(ItemMeta x){m=x;return true;} public String toString(){ return m==null?"liscio":Prova.leggi(m.displayName())+" / "+m.lore().stream().map(Prova::leggi).toList(); } }
  public static ItemMeta meta(Component n, List<Component> l){ Object[] s={n,l}; return (ItemMeta)Proxy.newProxyInstance(Tubo.class.getClassLoader(),new Class<?>[]{ItemMeta.class},(p,m,a)->switch(m.getName()){ case "hasDisplayName"->s[0]!=null; case "hasLore"->s[1]!=null; case "displayName"->{ if(a==null) yield s[0]; s[0]=a[0]; yield null;} case "lore"->{ if(a==null) yield s[1]; s[1]=a[0]; yield null;} default->null;}); }
  public static class Conn { public Channel channel; } public static class Comune { public final Conn connection=new Conn(); } public static class Ascolto extends Comune {} public static class Mano { public Ascolto connection=new Ascolto(); }
  static final Mano MANO=new Mano();
  public interface CP extends org.bukkit.entity.Player { Mano getHandle(); }
  public static void main(String[] a) throws Exception {
    UUID id=new UUID(3,4); Map<UUID,String> lin=new HashMap<>();
    Pacchetti p=new Pacchetti(new Motore(new FileInputStream("res/dizionario.txt")),lin,java.util.logging.Logger.getLogger("x")); p.prepara();
    EmbeddedChannel ch=new EmbeddedChannel(); ch.pipeline().addLast("encoder",new ChannelOutboundHandlerAdapter()); ch.pipeline().addLast("packet_handler",new ChannelInboundHandlerAdapter()); MANO.connection.connection.channel=ch;
    CP g=(CP)Proxy.newProxyInstance(Tubo.class.getClassLoader(),new Class<?>[]{CP.class},(q,m,z)->m.getName().equals("getHandle")?MANO:m.getName().equals("getUniqueId")?id:null);
    p.collega(g); System.out.println("tubo: "+ch.pipeline().names());
    for(String l:List.of("it","en","es")){ lin.put(id,l);
      ch.writeAndFlush(new ClientboundSystemChatPacket(c("§aPassword cambiata."),false));
      ch.writeAndFlush(new P.ClientboundBossEventPacket(c("§e§lPAREGGIO")));
      ch.writeAndFlush(new P.ClientboundContainerSetContentPacket(1,List.of(new net.minecraft.world.item.ItemStack(new Ogg(null)),new net.minecraft.world.item.ItemStack(new Ogg(meta(Component.text("§a§lVendi"),List.of(Component.text("§7Prezzo: §d150 shards")))))),new net.minecraft.world.item.ItemStack(new Ogg(null))));
      ch.writeAndFlush("altro"); Object o; while((o=ch.readOutbound())!=null){ String s=o instanceof ClientboundSystemChatPacket k?Prova.leggi(k.content().k()):o.toString(); System.out.println(l+"  "+(s.contains("TextComponentImpl")||s.contains("content=")?s.replaceAll(".*content=\"([^\"]*)\".*","barra: $1"):s)); } }
  }
}
