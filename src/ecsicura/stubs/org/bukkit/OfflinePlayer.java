package org.bukkit; public interface OfflinePlayer { String getName(); java.util.UUID getUniqueId(); boolean hasPlayedBefore(); boolean isOnline(); org.bukkit.entity.Player getPlayer(); }
