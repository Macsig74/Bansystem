package fr.banplugin.models;

import java.util.UUID;

/**
 * Modèle Report compatible Folia.
 * Représente un signalement entre deux joueurs, stocké de manière persistante.
 */
public class Report {

    private int id;
    private UUID reporterUuid;
    private String reporterName;
    private UUID reportedUuid;
    private String reportedName;
    private String reason;
    private long reportTime;
    private boolean handled;
    private UUID handlerUuid;
    private String handlerName;

    public Report() {
    }

    public Report(UUID reporterUuid, String reporterName, UUID reportedUuid,
                  String reportedName, String reason, long reportTime) {
        this.reporterUuid = reporterUuid;
        this.reporterName = reporterName;
        this.reportedUuid = reportedUuid;
        this.reportedName = reportedName;
        this.reason = reason;
        this.reportTime = reportTime;
        this.handled = false;
    }

    // ========== MÉTHODES UTILITAIRES POUR LE STAFF ==========


    public void markAsHandled(UUID staffUuid, String staffName) {
        this.handled = true;
        this.handlerUuid = staffUuid;
        this.handlerName = staffName;
    }

    // ========== GETTERS ==========

    public int getId() { return id; }
    public UUID getReporterUuid() { return reporterUuid; }
    public String getReporterName() { return reporterName; }
    public UUID getReportedUuid() { return reportedUuid; }
    public String getReportedName() { return reportedName; }
    public String getReason() { return reason; }
    public long getReportTime() { return reportTime; }
    public boolean isHandled() { return handled; }
    public UUID getHandlerUuid() { return handlerUuid; }
    public String getHandlerName() { return handlerName; }

    // ========== SETTERS ==========
    // Note : Veillez à ce que les modifications de cet objet soient suivies d'une mise à jour
    // en base de données de manière asynchrone via Bukkit.getAsyncScheduler().

    public void setId(int id) { this.id = id; }
    public void setReporterUuid(UUID reporterUuid) { this.reporterUuid = reporterUuid; }
    public void setReporterName(String reporterName) { this.reporterName = reporterName; }
    public void setReportedUuid(UUID reportedUuid) { this.reportedUuid = reportedUuid; }
    public void setReportedName(String reportedName) { this.reportedName = reportedName; }
    public void setReason(String reason) { this.reason = reason; }
    public void setReportTime(long reportTime) { this.reportTime = reportTime; }
    public void setHandled(boolean handled) { this.handled = handled; }
    public void setHandlerUuid(UUID handlerUuid) { this.handlerUuid = handlerUuid; }
    public void setHandlerName(String handlerName) { this.handlerName = handlerName; }

    @Override
    public String toString() {
        return "Report{" +
                "id=" + id +
                ", reporterName='" + reporterName + '\'' +
                ", reportedName='" + reportedName + '\'' +
                ", reason='" + reason + '\'' +
                ", handled=" + handled +
                '}';
    }
}