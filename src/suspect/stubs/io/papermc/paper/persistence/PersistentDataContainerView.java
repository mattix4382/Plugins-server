package io.papermc.paper.persistence; public interface PersistentDataContainerView {
 boolean isEmpty(); <P, C> boolean has(org.bukkit.NamespacedKey k, org.bukkit.persistence.PersistentDataType<P, C> t); <P, C> C get(org.bukkit.NamespacedKey k, org.bukkit.persistence.PersistentDataType<P, C> t); }
