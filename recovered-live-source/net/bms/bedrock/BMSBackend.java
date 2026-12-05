/*
 * Decompiled with CFR 0.152.
 */
package net.bms.bedrock;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import net.bms.bedrock.BedrockPlaceholders;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.OfflinePlayer;
import org.bukkit.World;
import org.bukkit.boss.BarColor;
import org.bukkit.boss.BarFlag;
import org.bukkit.boss.BarStyle;
import org.bukkit.boss.BossBar;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.ItemFrame;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;

public final class BMSBackend
extends JavaPlugin
implements Listener {
    private final Map<UUID, List<BossBar>> bars = new HashMap<UUID, List<BossBar>>();
    private final Set<UUID> hidden = new HashSet<UUID>();
    private Object floodgate;
    private Method isBedrock;
    private Method placeholders;
    private final Map<UUID, ItemDisplay> furniture = new HashMap<UUID, ItemDisplay>();

    public void onEnable() {
        this.saveDefaultConfig();
        try {
            Class<?> clazz = Class.forName("org.geysermc.floodgate.api.FloodgateApi");
            this.floodgate = clazz.getMethod("getInstance", new Class[0]).invoke(null, new Object[0]);
            this.isBedrock = clazz.getMethod("isFloodgatePlayer", UUID.class);
        }
        catch (ReflectiveOperationException reflectiveOperationException) {
            this.getLogger().severe("Floodgate API unavailable; Bedrock HUD disabled.");
            this.getServer().getPluginManager().disablePlugin((Plugin)this);
            return;
        }
        try {
            this.placeholders = Class.forName("me.clip.placeholderapi.PlaceholderAPI").getMethod("setPlaceholders", OfflinePlayer.class, String.class);
        }
        catch (ReflectiveOperationException reflectiveOperationException) {
            this.getLogger().info("PlaceholderAPI unavailable; showing native stats only.");
        }
        if (this.placeholders != null) {
            new BedrockPlaceholders(this).register();
        }
        this.getServer().getPluginManager().registerEvents((Listener)this, (Plugin)this);
        Objects.requireNonNull(this.getCommand("bmshud")).setExecutor((commandSender, command, string, stringArray) -> {
            Player player;
            if (stringArray.length > 0 && stringArray[0].equalsIgnoreCase("reload") && commandSender.hasPermission("bmsbackend.admin")) {
                this.reloadConfig();
                commandSender.sendMessage("BMSBackend configuration reloaded.");
                return true;
            }
            if (!(commandSender instanceof Player) || !this.bedrock(player = (Player)commandSender)) {
                commandSender.sendMessage("This HUD command is for Bedrock players.");
                return true;
            }
            if (stringArray.length > 0 && stringArray[0].equalsIgnoreCase("off")) {
                this.hidden.add(player.getUniqueId());
                this.remove(player.getUniqueId());
                player.sendMessage("Bedrock HUD hidden. /bmshud on restores it.");
            } else {
                this.hidden.remove(player.getUniqueId());
                player.sendMessage("Bedrock HUD enabled.");
            }
            return true;
        });
        Bukkit.getScheduler().runTaskTimer((Plugin)this, this::update, 40L, Math.max(5L, this.getConfig().getLong("update-ticks", 10L)));
        for (World world : Bukkit.getWorlds()) {
            for (Entity entity : world.getEntities()) {
                if (!entity.getScoreboardTags().contains("bms-bedrock-furniture")) continue;
                entity.remove();
            }
        }
        Bukkit.getScheduler().runTaskTimer((Plugin)this, this::updateFurniture, 60L, 40L);
        this.getLogger().info("BMSBackend ready: Bedrock-only HUD; Java MythicHUD preserved; /bmshud on|off.");
    }

    boolean bedrock(Player player) {
        try {
            return (Boolean)this.isBedrock.invoke(this.floodgate, player.getUniqueId());
        }
        catch (ReflectiveOperationException reflectiveOperationException) {
            return false;
        }
    }

    private String ph(Player player, String string) {
        if (this.placeholders == null) {
            return string;
        }
        try {
            return String.valueOf(this.placeholders.invoke(null, player, string));
        }
        catch (ReflectiveOperationException reflectiveOperationException) {
            return string;
        }
    }

    private static String clean(String string) {
        return string.replaceAll("(?i)\u00a7[0-9a-z]", "").replaceAll("<[^>]*>", "").replaceAll("[\\p{Co}]", "").replace("[Undefined]", "").replaceAll("%[A-Za-z0-9_]+%", "").strip();
    }

    private static String number(double d) {
        return Math.abs(d - Math.rint(d)) < 0.05 ? Long.toString(Math.round(d)) : String.format(Locale.ROOT, "%.1f", d);
    }

    private static double parse(String string, double d) {
        try {
            return Double.parseDouble(BMSBackend.clean(string).replaceAll("[^0-9.+-]", ""));
        }
        catch (NumberFormatException numberFormatException) {
            return d;
        }
    }

    private static double clamp(double d) {
        return Math.max(0.0, Math.min(1.0, d));
    }

    private void update() {
        if (!this.getConfig().getBoolean("hud.enabled", true)) {
            return;
        }
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (!this.bedrock(player) || this.hidden.contains(player.getUniqueId())) continue;
            if (player.getGameMode() == GameMode.SPECTATOR || player.getGameMode() == GameMode.CREATIVE) {
                this.remove(player.getUniqueId());
                continue;
            }
            List list = this.bars.computeIfAbsent(player.getUniqueId(), uUID -> {
                ArrayList<BossBar> arrayList = new ArrayList<BossBar>();
                for (int i = 0; i < 1; ++i) {
                    BossBar bossBar = Bukkit.createBossBar((String)"", (BarColor)BarColor.WHITE, (BarStyle)BarStyle.SOLID, (BarFlag[])new BarFlag[0]);
                    bossBar.addPlayer(player);
                    arrayList.add(bossBar);
                }
                return arrayList;
            });
            String string = BMSBackend.clean(this.ph(player, this.getConfig().getString("hud.water-placeholder", "%thirstbar_water_percentage%")));
            this.set(list, 0, (String)(string.isEmpty() ? "Water: unavailable" : "Water: " + string + "/100"), BMSBackend.parse(string, 0.0) / 100.0);
        }
    }

    private void set(List<BossBar> list, int n, String string, double d) {
        BossBar bossBar = list.get(n);
        String string2 = "~BMS~" + string;
        if (!bossBar.getTitle().equals(string2)) {
            bossBar.setTitle(string2);
        }
        double d2 = BMSBackend.clamp(d);
        if (Math.abs(bossBar.getProgress() - d2) > 0.001) {
            bossBar.setProgress(d2);
        }
    }

    private void updateFurniture() {
        Iterator<Map.Entry<UUID, Object>> iterator = this.furniture.entrySet().iterator();
        while (iterator.hasNext()) {
            Player player = iterator.next();
            Entity entity = Bukkit.getEntity((UUID)player.getKey());
            if (entity != null && entity.isValid() && ((ItemDisplay)player.getValue()).isValid()) continue;
            ((ItemDisplay)player.getValue()).remove();
            iterator.remove();
        }
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (!this.bedrock(player)) continue;
            for (Entity entity : player.getNearbyEntities(64.0, 48.0, 64.0)) {
                String string;
                ItemFrame itemFrame;
                if (!(entity instanceof ItemFrame) || !(itemFrame = (ItemFrame)entity).isInvisible() || (string = (String)itemFrame.getPersistentDataContainer().get(new NamespacedKey("itemsadder", "placeable_entity_item"), PersistentDataType.STRING)) == null || itemFrame.getItem().getType().isAir()) continue;
                Location location = itemFrame.getLocation().add(0.0, this.getConfig().getDouble("furniture.y-offsets." + string, 0.0), 0.0);
                ItemDisplay itemDisplay = this.furniture.computeIfAbsent(itemFrame.getUniqueId(), uUID -> (ItemDisplay)itemFrame.getWorld().spawn(location, ItemDisplay.class, itemDisplay -> {
                    itemDisplay.setVisibleByDefault(false);
                    itemDisplay.setPersistent(false);
                    itemDisplay.addScoreboardTag("bms-bedrock-furniture");
                    itemDisplay.setItemStack(itemFrame.getItem().clone());
                    itemDisplay.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.FIXED);
                    float f = (float)this.getConfig().getDouble("furniture.scales." + string, this.getConfig().getDouble("furniture.default-scale", 0.25));
                    itemDisplay.setTransformation(new Transformation(new Vector3f(), new Quaternionf(), new Vector3f(f), new Quaternionf()));
                    itemDisplay.setRotation((float)itemFrame.getRotation().ordinal() * 45.0f, 0.0f);
                    itemDisplay.setViewRange(1.5f);
                    itemDisplay.setDisplayWidth(2.0f);
                    itemDisplay.setDisplayHeight(3.0f);
                }));
                float f = (float)this.getConfig().getDouble("furniture.scales." + string, this.getConfig().getDouble("furniture.default-scale", 0.25));
                if (Math.abs(itemDisplay.getTransformation().getScale().x() - f) > 0.001f) {
                    itemDisplay.setTransformation(new Transformation(new Vector3f(), new Quaternionf(), new Vector3f(f), new Quaternionf()));
                }
                if (itemDisplay.getLocation().distanceSquared(location) > 1.0E-4) {
                    itemDisplay.teleport(location);
                }
                if (player.canSee((Entity)itemDisplay)) continue;
                player.showEntity((Plugin)this, (Entity)itemDisplay);
            }
        }
    }

    private void remove(UUID uUID) {
        List<BossBar> list = this.bars.remove(uUID);
        if (list != null) {
            list.forEach(BossBar::removeAll);
        }
    }

    @EventHandler
    public void quit(PlayerQuitEvent playerQuitEvent) {
        this.remove(playerQuitEvent.getPlayer().getUniqueId());
        this.hidden.remove(playerQuitEvent.getPlayer().getUniqueId());
    }

    public void onDisable() {
        for (UUID uUID : new ArrayList<UUID>(this.bars.keySet())) {
            this.remove(uUID);
        }
        this.furniture.values().forEach(Entity::remove);
        this.furniture.clear();
    }
}

