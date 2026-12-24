package net.minecraft.network.protocol; import java.util.*; import net.minecraft.network.chat.Component; import net.minecraft.world.item.ItemStack;
public class P {
 public record ClientboundSystemChatPacket(Component content, boolean overlay){}
 public record ClientboundContainerSetContentPacket(int id, List<ItemStack> items, ItemStack carried){}
 public static class Base { private final String chi="x"; }
 public static class ClientboundBossEventPacket extends Base { private final UUID id=new UUID(1,2); private final Object op; private final int n=7; public ClientboundBossEventPacket(Component c){op=new Add(c);} private static class Add{ private final Component name; private final float f=0.5f; Add(Component c){name=c;} } public String toString(){return id+" "+n+" "+((Add)op).f+" "+((Add)op).name;} }
 public record Param(Component prefix, Component suffix){}
 public record ClientboundSetPlayerTeamPacket(String n, Optional<Param> p){}
 public static class ClientboundBundlePacket { private final Iterable<Object> packets; public ClientboundBundlePacket(List<Object> l){packets=l;} public String toString(){return ""+packets;} }
 public record ClientboundMovePacket(Component x){}
}
