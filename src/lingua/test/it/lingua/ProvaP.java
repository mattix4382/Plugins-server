package it.lingua;
import java.io.*; import java.util.*; import java.lang.reflect.*; import net.minecraft.network.protocol.P; import net.kyori.adventure.text.Component; import org.bukkit.inventory.ItemStack; import org.bukkit.inventory.meta.ItemMeta;
public class ProvaP {
  static net.minecraft.network.chat.Component c(String s){return new net.minecraft.network.chat.Component(Component.text(s));}
  static class Ogg extends ItemStack { ItemMeta m; Ogg(ItemMeta m){this.m=m;} public boolean hasItemMeta(){return m!=null;} public ItemMeta getItemMeta(){return m;} public boolean setItemMeta(ItemMeta x){m=x;return true;} public String toString(){ return m==null?"liscio":Prova.leggi(m.displayName())+" / "+m.lore().stream().map(Prova::leggi).toList(); } }
  static ItemMeta meta(Component n, List<Component> l){ Object[] s={n,l}; return (ItemMeta)Proxy.newProxyInstance(ProvaP.class.getClassLoader(),new Class<?>[]{ItemMeta.class},(p,m,a)->switch(m.getName()){ case "hasDisplayName","hasLore"->true; case "displayName"->{ if(a==null) yield s[0]; s[0]=a[0]; yield null;} case "lore"->{ if(a==null) yield s[1]; s[1]=a[0]; yield null;} default->null;}); }
  static void f(Pacchetti p,String n,Object v)throws Exception{ var x=Pacchetti.class.getDeclaredField(n); x.setAccessible(true); x.set(p,v); }
  public static void main(String[] a) throws Exception {
    Pacchetti p=new Pacchetti(new Motore(new FileInputStream("res/dizionario.txt")),new HashMap<>(),java.util.logging.Logger.getGlobal());
    Class<?> C=net.minecraft.network.chat.Component.class,I=net.minecraft.world.item.ItemStack.class,A=io.papermc.paper.adventure.PaperAdventure.class,B=org.bukkit.craftbukkit.inventory.CraftItemStack.class;
    f(p,"componente",C); f(p,"oggetto",I); f(p,"inKyori",A.getMethod("asAdventure",C)); f(p,"inGioco",A.getMethod("asVanilla",Component.class)); f(p,"specchio",B.getMethod("asBukkitCopy",I)); f(p,"daSpecchio",B.getMethod("asNMSCopy",ItemStack.class));
    Class<?> u=Class.forName("sun.misc.Unsafe"); Field q=u.getDeclaredField("theUnsafe"); q.setAccessible(true); f(p,"unsafe",q.get(null)); f(p,"nuovo",u.getMethod("allocateInstance",Class.class));
    Object liscio=new net.minecraft.world.item.ItemStack(new Ogg(null));
    Object[] t={new P.ClientboundSystemChatPacket(c("§aPassword cambiata."),false),new P.ClientboundBossEventPacket(c("§e§lPAREGGIO")),new P.ClientboundSetPlayerTeamPacket("t",Optional.of(new P.Param(c("§7Grado"),c("x")))),
      new P.ClientboundContainerSetContentPacket(1,List.of((net.minecraft.world.item.ItemStack)liscio,new net.minecraft.world.item.ItemStack(new Ogg(meta(Component.text("§a§lVendi"),List.of(Component.text("§7Vendi i tuoi oggetti"),Component.text("§f12")))))),(net.minecraft.world.item.ItemStack)liscio),
      new P.ClientboundBundlePacket(List.of(new P.ClientboundMovePacket(c("§cInventario pieno.")),new P.ClientboundSystemChatPacket(c("§cInventario pieno."),false)))};
    for(Object o:t){ String prima=o.toString(); Object r=p.cambia(o,"en",false,0); System.out.println(prima.equals(o.toString())+" "+(r!=o)+" stesso in it: "+(p.cambia(o,"it",false,0)==o)+"\n   "+r.toString().replaceAll("TextComponentImpl\\{|, children=\\[\\]|StyleImpl",""));  }
  }
}
