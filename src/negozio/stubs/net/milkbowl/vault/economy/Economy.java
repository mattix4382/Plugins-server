package net.milkbowl.vault.economy; public interface Economy {
 double getBalance(org.bukkit.OfflinePlayer p); boolean has(org.bukkit.OfflinePlayer p, double a);
 EconomyResponse withdrawPlayer(org.bukkit.OfflinePlayer p, double a); EconomyResponse depositPlayer(org.bukkit.OfflinePlayer p, double a); }
