package net.bms.bedrock;

import me.clip.placeholderapi.expansion.PlaceholderExpansion;
import me.clip.placeholderapi.PlaceholderAPI;
import org.bukkit.OfflinePlayer;

/** Bedrock-specific text avoids Java font spacing and sprite-font references. */
public final class BedrockPlaceholders extends PlaceholderExpansion {
    private final BMSBackend plugin;
    public BedrockPlaceholders(BMSBackend plugin){this.plugin=plugin;}
    public String getIdentifier(){return "bmsbedrock";}
    public String getAuthor(){return "BMS";}
    public String getVersion(){return "1.0.1";}
    public boolean persist(){return true;}
    public String onRequest(OfflinePlayer player,String params){
        if(player==null)return "";
        if(params.equals("player"))return Boolean.toString(player.isOnline()&&plugin.bedrock(player.getPlayer()));
        if(params.startsWith("board_")){
            String n=params.substring(6);
            if(!n.matches("(?:[1-9]|1[0-4])"))return "";
            String text=PlaceholderAPI.setPlaceholders(player,"%pixelprofiler_board_line_"+n+"%");
            return text.replaceAll("[\\p{Co}]","").replaceAll("\\[[^\\]]+@(?:items|gui|map_decorations)\\]","").strip();
        }
        return "";
    }
}
