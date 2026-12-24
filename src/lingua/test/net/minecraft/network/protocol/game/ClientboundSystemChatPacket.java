package net.minecraft.network.protocol.game; import net.minecraft.network.chat.Component;
public record ClientboundSystemChatPacket(Component content, boolean overlay){ public ClientboundSystemChatPacket(net.kyori.adventure.text.Component c, boolean o){this(new Component(c),o);} }
