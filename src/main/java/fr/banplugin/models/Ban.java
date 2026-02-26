package fr.banplugin.models;

import java.util.UUID;

/**
 * Modèle Ban compatible Folia.
 * Cet objet est conçu pour être passé entre différents threads de région
 * et threads asynchrones sans risque de corruption de données simple.
 */
public class Ban {

    private int id;
    private UUID playerUuid;
    private String playerName;
    private UUID staffUuid;
    private String staffName;
    private String reason;
    private long banTime;
    private long expirationTime;
    private boolean active;
    private String serverName;

    public Ban() {
    }

    public Ban(UUID playerUuid, String playerName, UUID staffUuid, String staffName,
               String reason, long banTime, long expirationTime) {
        this.playerUuid = playerUuid;
        this.playerName = playerName;
        this.staffUuid = staffUuid;
        this.staffName = staffName;
        this.reason = reason;
        this.banTime = banTime;
        this.expirationTime = expirationTime;
        this.active = true;
        this.serverName = "GLOBAL";
    }

    // ========== MÉTHODES UTILITAIRES POUR FOLIA ==========

    /**
     * Vérifie si le ban est permanent.
     */
    public boolean isPermanent() {
        return expirationTime <= 0;
    }

    /**
     * Vérifie si le ban est expiré par rapport au temps actuel.
     * Centraliser cette logique ici évite les erreurs de thread lors des calculs.
     */
    public boolean isExpired() {
        if (isPermanent()) return false;
        return System.currentTimeMillis() > expirationTime;
    }

    // ========== GETTERS ==========

    public int getId() { return id; }
    public UUID getPlayerUuid() { return playerUuid; }
    public String getPlayerName() { return playerName; }
    public UUID getStaffUuid() { return staffUuid; }
    public String getStaffName() { return staffName; }
    public String getReason() { return reason; }
    public long getBanTime() { return banTime; }
    public long getExpirationTime() { return expirationTime; }
    public boolean isActive() { return active; }
    public String getServerName() { return serverName; }

    // ========== SETTERS ==========
    // Note : Dans un environnement multithread, évitez d'appeler ces setters
    // sur un objet déjà stocké dans le cache du BanManager.

    public void setId(int id) { this.id = id; }
    public void setPlayerUuid(UUID playerUuid) { this.playerUuid = playerUuid; }
    public void setPlayerName(String playerName) { this.playerName = playerName; }
    public void setStaffUuid(UUID staffUuid) { this.staffUuid = staffUuid; }
    public void setStaffName(String staffName) { this.staffName = staffName; }
    public void setReason(String reason) { this.reason = reason; }
    public void setBanTime(long banTime) { this.banTime = banTime; }
    public void setExpirationTime(long expirationTime) { this.expirationTime = expirationTime; }
    public void setActive(boolean active) { this.active = active; }
    public void setServerName(String serverName) { this.serverName = serverName; }

    @Override
    public String toString() {
        return "Ban{" +
                "id=" + id +
                ", playerName='" + playerName + '\'' +
                ", active=" + active +
                ", permanent=" + isPermanent() +
                '}';
    }
}