package com.tuservidor.store;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

public class StorePlugin extends JavaPlugin {

    private final HttpClient httpClient = HttpClient.newHttpClient();
    private String supabaseUrl;
    private String supabaseKey;
    private boolean requireOnline;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        supabaseUrl = getConfig().getString("supabase-url");
        supabaseKey = getConfig().getString("supabase-key");
        requireOnline = getConfig().getBoolean("require-player-online", true);
        long intervalTicks = getConfig().getLong("check-interval-seconds", 10) * 20L;

        getLogger().info("MiTebexPlugin iniciado. Revisando compras cada " + (intervalTicks / 20) + "s...");
        Bukkit.getScheduler().runTaskTimerAsynchronously(this, this::checkPendingOrders, 40L, intervalTicks);
    }

    private void checkPendingOrders() {
        try {
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(supabaseUrl + "/rest/v1/orders?status=eq.paid&select=*"))
                    .header("apikey", supabaseKey)
                    .header("Authorization", "Bearer " + supabaseKey)
                    .GET()
                    .build();

            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());

            if (response.statusCode() == 200) {
                JsonArray orders = JsonParser.parseString(response.body()).getAsJsonArray();
                for (JsonElement element : orders) {
                    JsonObject order = element.getAsJsonObject();
                    String id = order.get("id").getAsString();
                    String playerName = order.get("player_name").getAsString();
                    String packageName = order.get("package_name").getAsString();
                    String command = order.get("command_to_run").getAsString();

                    Player player = Bukkit.getPlayerExact(playerName);
                    if (requireOnline && (player == null || !player.isOnline())) {
                        continue;
                    }

                    Bukkit.getScheduler().runTask(this, () -> {
                        Bukkit.dispatchCommand(Bukkit.getConsoleSender(), command);
                        Bukkit.broadcastMessage(ChatColor.GOLD + "★ " + ChatColor.YELLOW + playerName +
                                ChatColor.WHITE + " ha comprado " + ChatColor.AQUA + packageName + ChatColor.WHITE + " en la tienda!");
                    });

                    markOrderDelivered(id);
                }
            }
        } catch (Exception e) {
            getLogger().warning("Error consultando órdenes: " + e.getMessage());
        }
    }

    private void markOrderDelivered(String orderId) {
        try {
            String jsonBody = "{\"status\":\"delivered\"}";
            HttpRequest patchRequest = HttpRequest.newBuilder()
                    .uri(URI.create(supabaseUrl + "/rest/v1/orders?id=eq." + orderId))
                    .header("apikey", supabaseKey)
                    .header("Authorization", "Bearer " + supabaseKey)
                    .header("Content-Type", "application/json")
                    .method("PATCH", HttpRequest.BodyPublishers.ofString(jsonBody))
                    .build();

            httpClient.send(patchRequest, HttpResponse.BodyHandlers.ofString());
        } catch (Exception e) {
            getLogger().severe("No se pudo marcar la orden " + orderId + " como entregada: " + e.getMessage());
        }
    }
}
