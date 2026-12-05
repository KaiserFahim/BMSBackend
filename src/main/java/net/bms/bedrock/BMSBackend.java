package net.bms.bedrock;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.attribute.Attribute;
import org.bukkit.boss.*;
import org.bukkit.entity.Player;
import org.bukkit.entity.ItemFrame;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.NamespacedKey;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.util.Transformation;
import org.bukkit.event.*;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.java.JavaPlugin;
import java.lang.reflect.Method;
import java.util.*;

/** Bedrock-only native HUD data. Java players retain their existing MythicHUD. */
public final class BMSBackend extends JavaPlugin implements Listener {
    private final Map<UUID,List<BossBar>> bars=new HashMap<>();
    private final Set<UUID> hidden=new HashSet<>();
    private Object floodgate;private Method isBedrock,placeholders;
    private final Map<UUID,ItemDisplay> furniture=new HashMap<>();
    public void onEnable(){
        saveDefaultConfig();
        try{Class<?> api=Class.forName("org.geysermc.floodgate.api.FloodgateApi");floodgate=api.getMethod("getInstance").invoke(null);isBedrock=api.getMethod("isFloodgatePlayer",UUID.class);}
        catch(ReflectiveOperationException e){getLogger().severe("Floodgate API unavailable; Bedrock HUD disabled.");getServer().getPluginManager().disablePlugin(this);return;}
        try{placeholders=Class.forName("me.clip.placeholderapi.PlaceholderAPI").getMethod("setPlaceholders",OfflinePlayer.class,String.class);}
        catch(ReflectiveOperationException e){getLogger().info("PlaceholderAPI unavailable; showing native stats only.");}
        if(placeholders!=null)new BedrockPlaceholders(this).register();
        getServer().getPluginManager().registerEvents(this,this);
        Objects.requireNonNull(getCommand("bmshud")).setExecutor((sender,command,label,args)->{
            if(args.length>0&&args[0].equalsIgnoreCase("reload")&&sender.hasPermission("bmsbackend.admin")){reloadConfig();sender.sendMessage("BMSBackend configuration reloaded.");return true;}
            if(!(sender instanceof Player p)||!bedrock(p)){sender.sendMessage("This HUD command is for Bedrock players.");return true;}
            if(args.length>0&&args[0].equalsIgnoreCase("off")){hidden.add(p.getUniqueId());remove(p.getUniqueId());p.sendMessage("Bedrock HUD hidden. /bmshud on restores it.");}
            else{hidden.remove(p.getUniqueId());p.sendMessage("Bedrock HUD enabled.");}return true;
        });
        Bukkit.getScheduler().runTaskTimer(this,this::update,40L,Math.max(5L,getConfig().getLong("update-ticks",10L)));
        // Item frames cannot render 3D attachables on Bedrock. Mirror only IA
        // furniture for Bedrock viewers; the original owns clicks and collisions.
        for(var world:Bukkit.getWorlds())for(var entity:world.getEntities())
            if(entity.getScoreboardTags().contains("bms-bedrock-furniture"))entity.remove();
        Bukkit.getScheduler().runTaskTimer(this,this::updateFurniture,60L,40L);
        getLogger().info("BMSBackend ready: Bedrock-only HUD; Java MythicHUD preserved; /bmshud on|off.");
    }
    boolean bedrock(Player p){try{return (boolean)isBedrock.invoke(floodgate,p.getUniqueId());}catch(ReflectiveOperationException e){return false;}}
    private String ph(Player p,String text){
        if(placeholders==null)return text;
        try{return String.valueOf(placeholders.invoke(null,p,text));}catch(ReflectiveOperationException e){return text;}
    }
    private static String clean(String s){return s.replaceAll("(?i)§[0-9a-z]","").replaceAll("<[^>]*>","").replaceAll("[\\p{Co}]","").replace("[Undefined]","").replaceAll("%[A-Za-z0-9_]+%","").strip();}
    private static String number(double v){return Math.abs(v-Math.rint(v))<0.05?Long.toString(Math.round(v)):String.format(Locale.ROOT,"%.1f",v);}
    private static double parse(String s,double fallback){try{return Double.parseDouble(clean(s).replaceAll("[^0-9.+-]",""));}catch(NumberFormatException e){return fallback;}}
    private static double clamp(double n){return Math.max(0,Math.min(1,n));}
    private void update(){
        if(!getConfig().getBoolean("hud.enabled",true))return;
        for(Player p:Bukkit.getOnlinePlayers()){
            if(!bedrock(p)||hidden.contains(p.getUniqueId()))continue;
            if(p.getGameMode()==org.bukkit.GameMode.SPECTATOR||p.getGameMode()==org.bukkit.GameMode.CREATIVE){remove(p.getUniqueId());continue;}
            List<BossBar> list=bars.computeIfAbsent(p.getUniqueId(),id->{List<BossBar> result=new ArrayList<>();for(int i=0;i<1;i++){BossBar b=Bukkit.createBossBar("",BarColor.WHITE,BarStyle.SOLID);b.addPlayer(p);result.add(b);}return result;});
            String water=clean(ph(p,getConfig().getString("hud.water-placeholder","%thirstbar_water_percentage%")));
            set(list,0,water.isEmpty()?"Water: unavailable":"Water: "+water+"/100",parse(water,0)/100.0);
        }
    }
    private void set(List<BossBar> list,int index,String text,double progress){BossBar b=list.get(index);String title="~BMS~"+text;if(!b.getTitle().equals(title))b.setTitle(title);double value=clamp(progress);if(Math.abs(b.getProgress()-value)>0.001)b.setProgress(value);}
    private void updateFurniture(){
        for(var it=furniture.entrySet().iterator();it.hasNext();){var entry=it.next();Entity original=Bukkit.getEntity(entry.getKey());if(original==null||!original.isValid()||!entry.getValue().isValid()){entry.getValue().remove();it.remove();}}
        for(Player p:Bukkit.getOnlinePlayers()){
            if(!bedrock(p))continue;
            for(Entity entity:p.getNearbyEntities(64,48,64)){
                if(!(entity instanceof ItemFrame frame)||!frame.isInvisible())continue;
                String id=frame.getPersistentDataContainer().get(new NamespacedKey("itemsadder","placeable_entity_item"),PersistentDataType.STRING);
                if(id==null||frame.getItem().getType().isAir())continue;
                var target=frame.getLocation().add(0,getConfig().getDouble("furniture.y-offsets."+id,0),0);
                ItemDisplay display=furniture.computeIfAbsent(frame.getUniqueId(),key->frame.getWorld().spawn(target,ItemDisplay.class,d->{
                    d.setVisibleByDefault(false);d.setPersistent(false);d.addScoreboardTag("bms-bedrock-furniture");
                    d.setItemStack(frame.getItem().clone());d.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.FIXED);
                    float scale=(float)getConfig().getDouble("furniture.scales."+id,getConfig().getDouble("furniture.default-scale",0.25));
                    d.setTransformation(new Transformation(new org.joml.Vector3f(),new org.joml.Quaternionf(),new org.joml.Vector3f(scale),new org.joml.Quaternionf()));
                    d.setRotation(frame.getRotation().ordinal()*45f,0f);d.setViewRange(1.5f);d.setDisplayWidth(2);d.setDisplayHeight(3);
                }));
                float scale=(float)getConfig().getDouble("furniture.scales."+id,getConfig().getDouble("furniture.default-scale",0.25));
                if(Math.abs(display.getTransformation().getScale().x()-scale)>0.001f)
                    display.setTransformation(new Transformation(new org.joml.Vector3f(),new org.joml.Quaternionf(),new org.joml.Vector3f(scale),new org.joml.Quaternionf()));
                if(display.getLocation().distanceSquared(target)>0.0001)display.teleport(target);
                if(!p.canSee(display))p.showEntity(this,display);
            }
        }
    }
    private void remove(UUID id){List<BossBar> list=bars.remove(id);if(list!=null)list.forEach(BossBar::removeAll);}
    @EventHandler public void quit(PlayerQuitEvent e){remove(e.getPlayer().getUniqueId());hidden.remove(e.getPlayer().getUniqueId());}
    public void onDisable(){for(UUID id:new ArrayList<>(bars.keySet()))remove(id);furniture.values().forEach(Entity::remove);furniture.clear();}
}
