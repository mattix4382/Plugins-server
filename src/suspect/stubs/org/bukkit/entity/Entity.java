package org.bukkit.entity; public interface Entity { java.util.UUID getUniqueId(); org.bukkit.World getWorld(); org.bukkit.Location getLocation(); boolean teleport(org.bukkit.Location l); }
