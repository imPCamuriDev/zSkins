package br.kon.impepodev.zskins.utils;

import br.kon.impepodev.zskins.models.SkinData;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

public class SkinFetcher {
    
    private static final String MOJANG_UUID_API = "https://api.mojang.com/users/profiles/minecraft/";
    private static final String MOJANG_PROFILE_API = "https://sessionserver.mojang.com/session/minecraft/profile/";
    
    // Cache em memória para reduzir requisições
    private static final Map<String, CachedSkin> SKIN_CACHE = new ConcurrentHashMap<>();
    private static final long CACHE_DURATION = 1000 * 60 * 30; // 30 minutos
    
    /**
     * Busca a skin de um jogador (com cache)
     */
    public static Optional<SkinData> fetchSkin(String playerName) {
        // Verifica cache primeiro
        CachedSkin cached = SKIN_CACHE.get(playerName.toLowerCase());
        if (cached != null && !cached.isExpired()) {
            return Optional.of(cached.skinData);
        }
        
        // Se não está no cache, busca da API
        Optional<SkinData> skinData = fetchFromMojang(playerName);
        
        // Salva no cache se obteve sucesso
        if (skinData.isPresent()) {
            SKIN_CACHE.put(playerName.toLowerCase(), new CachedSkin(skinData.get()));
        }
        
        return skinData;
    }
    
    /**
     * Busca a skin diretamente da API da Mojang
     */
    private static Optional<SkinData> fetchFromMojang(String playerName) {
        try {
            // Passo 1: Buscar UUID do jogador
            Optional<String> uuidOpt = fetchUUID(playerName);
            if (!uuidOpt.isPresent()) {
                return Optional.empty();
            }
            
            String uuid = uuidOpt.get();
            
            // Passo 2: Buscar perfil com texturas
            URL url = new URL(MOJANG_PROFILE_API + uuid + "?unsigned=false");
            HttpURLConnection connection = (HttpURLConnection) url.openConnection();
            connection.setRequestMethod("GET");
            connection.setConnectTimeout(5000);
            connection.setReadTimeout(5000);
            connection.setRequestProperty("User-Agent", "ZSkins/1.0");
            
            if (connection.getResponseCode() != 200) {
                return Optional.empty();
            }
            
            // Lê a resposta
            BufferedReader reader = new BufferedReader(
                    new InputStreamReader(connection.getInputStream())
            );
            StringBuilder response = new StringBuilder();
            String line;
            
            while ((line = reader.readLine()) != null) {
                response.append(line);
            }
            reader.close();
            
            // Parse do JSON
            JsonParser parser = new JsonParser();
            JsonObject jsonObject = parser.parse(response.toString()).getAsJsonObject();
            
            if (!jsonObject.has("properties")) {
                return Optional.empty();
            }
            
            JsonObject properties = jsonObject.getAsJsonArray("properties")
                    .get(0).getAsJsonObject();
            
            String value = properties.get("value").getAsString();
            String signature = properties.get("signature").getAsString();
            
            return Optional.of(SkinData.builder()
                    .skinOwner(playerName)
                    .value(value)
                    .signature(signature)
                    .build());
            
        } catch (Exception e) {
            return Optional.empty();
        }
    }
    
    /**
     * Busca o UUID de um jogador
     */
    private static Optional<String> fetchUUID(String playerName) {
        try {
            URL url = new URL(MOJANG_UUID_API + playerName);
            HttpURLConnection connection = (HttpURLConnection) url.openConnection();
            connection.setRequestMethod("GET");
            connection.setConnectTimeout(5000);
            connection.setReadTimeout(5000);
            connection.setRequestProperty("User-Agent", "ZSkins/1.0");
            
            if (connection.getResponseCode() != 200) {
                return Optional.empty();
            }
            
            BufferedReader reader = new BufferedReader(
                    new InputStreamReader(connection.getInputStream())
            );
            StringBuilder response = new StringBuilder();
            String line;
            
            while ((line = reader.readLine()) != null) {
                response.append(line);
            }
            reader.close();
            
            JsonParser parser = new JsonParser();
            JsonObject jsonObject = parser.parse(response.toString()).getAsJsonObject();
            
            return Optional.of(jsonObject.get("id").getAsString());
            
        } catch (Exception e) {
            return Optional.empty();
        }
    }
    
    /**
     * Limpa o cache de skins expiradas
     */
    public static void cleanCache() {
        SKIN_CACHE.entrySet().removeIf(entry -> entry.getValue().isExpired());
    }
    
    /**
     * Obtém skin do próprio jogador conectado (sem API)
     * Usa as texturas já carregadas pelo servidor
     */
    public static Optional<SkinData> fetchFromPlayer(org.bukkit.entity.Player player) {
        try {
            org.bukkit.craftbukkit.v1_8_R3.entity.CraftPlayer craftPlayer = 
                    (org.bukkit.craftbukkit.v1_8_R3.entity.CraftPlayer) player;
            com.mojang.authlib.GameProfile profile = craftPlayer.getProfile();
            
            com.mojang.authlib.properties.Property textures = 
                    profile.getProperties().get("textures").iterator().next();
            
            if (textures != null) {
                return Optional.of(SkinData.builder()
                        .skinOwner(player.getName())
                        .value(textures.getValue())
                        .signature(textures.getSignature())
                        .build());
            }
        } catch (Exception e) {
            // Ignorar erro
        }
        
        return Optional.empty();
    }
    
    /**
     * Classe interna para cache de skins
     */
    private static class CachedSkin {
        final SkinData skinData;
        final long timestamp;
        
        CachedSkin(SkinData skinData) {
            this.skinData = skinData;
            this.timestamp = System.currentTimeMillis();
        }
        
        boolean isExpired() {
            return (System.currentTimeMillis() - timestamp) > CACHE_DURATION;
        }
    }
}