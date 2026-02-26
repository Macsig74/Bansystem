package fr.banplugin.models;

import java.util.UUID;

/**
 * Modèle Mute optimisé pour Folia.
 * Utilisé intensivement par les listeners de chat et de voice chat.
 */
public class Mute {

    private int id;
    private UUID playerUuid;
    private String playerName;
    private UUID staffUuid;
    private String staffName;
    private String reason;
    private long muteTime;
    private long expirationTime;
    private boolean active;

    public Mute() {
    }

    public Mute(UUID playerUuid, String playerName, UUID staffUuid, String staffName,
                String reason, long muteTime, long expirationTime) {
        this.playerUuid = playerUuid;
        this.playerName = playerName;
        this.staffUuid = staffUuid;
        this.staffName = staffName;
        this.reason = reason;
        this.muteTime = muteTime;
        this.expirationTime = expirationTime;
        this.active = true;
    }

    // ========== LOGIQUE TEMPORELLE CENTRALISÉE ==========

    /**
     * Vérifie si le mute est permanent.
     */
    public boolean isPermanent() {
        return expirationTime <= 0;
    }

    /**
     * Vérifie si le mute a expiré.
     * Cette méthode est appelée par les threads de région lors de l'envoi d'un message.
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
    public long getMuteTime() { return muteTime; }
    public long getExpirationTime() { return expirationTime; }
    public boolean isActive() { return active; }

    // ========== SETTERS ==========

    public void setId(int id) { this.id = id; }
    public void setPlayerUuid(UUID playerUuid) { this.playerUuid = playerUuid; }
    public void setPlayerName(String playerName) { this.playerName = playerName; }
    public void setStaffUuid(UUID staffUuid) { this.staffUuid = staffUuid; }
    public void setStaffName(String staffName) { this.staffName = staffName; }
    public void setReason(String reason) { this.reason = reason; }
    public void setMuteTime(long muteTime) { this.muteTime = muteTime; }
    public void setExpirationTime(long expirationTime) { this.expirationTime = expirationTime; }
    public void setActive(boolean active) { this.active = active; }

    @Override
    public String toString() {
        return "Mute{" +
                "id=" + id +
                ", playerName='" + playerName + '\'' +
                ", staffName='" + staffName + '\'' +
                ", reason='" + reason + '\'' +
                ", active=" + active +
                ", expired=" + isExpired() +
                '}';
    }
}