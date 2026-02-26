package fr.banplugin.models;

import java.util.UUID;

/**
 * Modèle IPBan optimisé pour Folia.
 * Utilisé principalement lors de l'AsyncPlayerPreLoginEvent pour bloquer les connexions.
 */
public class IPBan {

    private int id;
    private String ipAddress;
    private UUID staffUuid;
    private String staffName;
    private String reason;
    private long banTime;
    private long expirationTime;
    private boolean active;

    public IPBan() {
    }

    public IPBan(String ipAddress, UUID staffUuid, String staffName,
                 String reason, long banTime, long expirationTime) {
        this.ipAddress = ipAddress;
        this.staffUuid = staffUuid;
        this.staffName = staffName;
        this.reason = reason;
        this.banTime = banTime;
        this.expirationTime = expirationTime;
        this.active = true;
    }

    // ========== LOGIQUE FOLIA / MULTITHREAD ==========

    /**
     * Vérifie si le ban IP est permanent.
     */
    public boolean isPermanent() {
        return expirationTime <= 0;
    }

    /**
     * Vérifie si le ban IP est expiré.
     * Très utile dans l'AsyncPlayerPreLoginEvent pour décider d'autoriser ou non la connexion
     * sans refaire de calculs complexes sur le thread de login.
     */
    public boolean isExpired() {
        if (isPermanent()) return false;
        return System.currentTimeMillis() > expirationTime;
    }

    // ========== GETTERS ==========

    public int getId() { return id; }
    public String getIpAddress() { return ipAddress; }
    public UUID getStaffUuid() { return staffUuid; }
    public String getStaffName() { return staffName; }
    public String getReason() { return reason; }
    public long getBanTime() { return banTime; }
    public long getExpirationTime() { return expirationTime; }
    public boolean isActive() { return active; }

    // ========== SETTERS ==========

    public void setId(int id) { this.id = id; }
    public void setIpAddress(String ipAddress) { this.ipAddress = ipAddress; }
    public void setStaffUuid(UUID staffUuid) { this.staffUuid = staffUuid; }
    public void setStaffName(String staffName) { this.staffName = staffName; }
    public void setReason(String reason) { this.reason = reason; }
    public void setBanTime(long banTime) { this.banTime = banTime; }
    public void setExpirationTime(long expirationTime) { this.expirationTime = expirationTime; }
    public void setActive(boolean active) { this.active = active; }

    @Override
    public String toString() {
        return "IPBan{" +
                "id=" + id +
                ", ipAddress='" + ipAddress + '\'' +
                ", staffName='" + staffName + '\'' +
                ", reason='" + reason + '\'' +
                ", active=" + active +
                ", permanent=" + isPermanent() +
                '}';
    }
}