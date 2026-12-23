package org.bukkit.configuration; public interface ConfigurationSection {
 java.util.Set<String> getKeys(boolean deep); String getString(String path); java.util.List<String> getStringList(String path); double getDouble(String path);
 int getInt(String path); boolean contains(String path); void set(String path, Object value);
 ConfigurationSection getConfigurationSection(String path); }
