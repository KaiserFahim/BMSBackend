/*
 * Decompiled with CFR 0.152.
 */
package net.bms.bedrock;

import me.clip.placeholderapi.PlaceholderAPI;
import me.clip.placeholderapi.expansion.PlaceholderExpansion;
import net.bms.bedrock.BMSBackend;
import org.bukkit.OfflinePlayer;

public final class BedrockPlaceholders
extends PlaceholderExpansion {
    private final BMSBackend plugin;

    public BedrockPlaceholders(BMSBackend bMSBackend) {
        this.plugin = bMSBackend;
    }

    public String getIdentifier() {
        return "bmsbedrock";
    }

    public String getAuthor() {
        return "BMS";
    }

    public String getVersion() {
        return "1.0.1";
    }

    public boolean persist() {
        return true;
    }

    public String onRequest(OfflinePlayer offlinePlayer, String string) {
        if (offlinePlayer == null) {
            return "";
        }
        if (string.equals("player")) {
            return Boolean.toString(offlinePlayer.isOnline() && this.plugin.bedrock(offlinePlayer.getPlayer()));
        }
        if (string.startsWith("board_")) {
            String string2 = string.substring(6);
            if (!string2.matches("(?:[1-9]|1[0-4])")) {
                return "";
            }
            String string3 = PlaceholderAPI.setPlaceholders((OfflinePlayer)offlinePlayer, (String)("%pixelprofiler_board_line_" + string2 + "%"));
            return string3.replaceAll("[\\p{Co}]", "").replaceAll("\\[[^\\]]+@(?:items|gui|map_decorations)\\]", "").strip();
        }
        return "";
    }
}

