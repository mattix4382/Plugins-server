package org.bukkit; public class Location implements Cloneable {
 public Location(World w,double x,double y,double z){} public Location(World w,double x,double y,double z,float yaw,float pitch){}
 public World getWorld(){return null;} public org.bukkit.block.Block getBlock(){return null;} public double getX(){return 0;} public double getY(){return 0;} public double getZ(){return 0;}
 public float getYaw(){return 0;} public float getPitch(){return 0;} public int getBlockX(){return 0;} public int getBlockY(){return 0;} public int getBlockZ(){return 0;}
 public Location clone(){return null;} public Location add(double x,double y,double z){return this;} public void setYaw(float y){} public void setPitch(float p){}  public org.bukkit.util.Vector getDirection(){return null;} public org.bukkit.util.Vector toVector(){return null;} }
