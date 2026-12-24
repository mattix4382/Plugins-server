package org.bukkit.configuration; public interface ConfigurationSection {
 java.util.Set<String> getKeys(boolean deep); String getString(String path); int getInt(String p); boolean contains(String p); void set(String p,Object o);
 ConfigurationSection getConfigurationSection(String path); }
