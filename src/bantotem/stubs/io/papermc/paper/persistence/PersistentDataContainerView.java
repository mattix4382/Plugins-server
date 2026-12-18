package io.papermc.paper.persistence; public interface PersistentDataContainerView {
 <P, C> C get(org.bukkit.NamespacedKey k, org.bukkit.persistence.PersistentDataType<P, C> t); }
