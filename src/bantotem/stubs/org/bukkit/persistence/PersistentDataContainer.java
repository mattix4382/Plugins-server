package org.bukkit.persistence; public interface PersistentDataContainer extends io.papermc.paper.persistence.PersistentDataContainerView {
 <P, C> void set(org.bukkit.NamespacedKey k, PersistentDataType<P, C> t, C v); }
