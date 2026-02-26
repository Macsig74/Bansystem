package fr.banplugin.discord;

import fr.banplugin.AdvancedBanSystem;
import fr.banplugin.models.Ban;
import fr.banplugin.models.IPBan;
import fr.banplugin.models.Mute;
import fr.banplugin.models.Report;
import fr.banplugin.utils.TimeUtils;
import net.dv8tion.jda.api.EmbedBuilder;
import net.dv8tion.jda.api.JDA;
import net.dv8tion.jda.api.JDABuilder;
import net.dv8tion.jda.api.entities.channel.concrete.TextChannel;
import net.dv8tion.jda.api.requests.GatewayIntent;
import org.bukkit.Bukkit;

import java.awt.*;
import java.time.Instant;
import java.util.logging.Level;

public class DiscordBot {

    private final AdvancedBanSystem plugin;
    private JDA jda;
    private String channelId;

    public DiscordBot(AdvancedBanSystem plugin) {
        this.plugin = plugin;
    }

    public void connect() {
        String token = plugin.getConfigManager().getDiscordToken();
        channelId = plugin.getConfigManager().getDiscordChannelId();

        if (token == null || token.isEmpty() || token.equals("VOTRE_TOKEN_BOT_DISCORD")) {
            plugin.getLogger().warning("Token Discord non configuré ou invalide !");
            return;
        }

        // Connexion au bot (Bloquant, idéalement dans onEnable)
        try {
            jda = JDABuilder.createDefault(token)
                    .enableIntents(GatewayIntent.GUILD_MESSAGES, GatewayIntent.MESSAGE_CONTENT)
                    .build();

            jda.awaitReady();
            plugin.getLogger().info("✓ Bot Discord connecté : " + jda.getSelfUser().getName());
        } catch (Exception e) {
            plugin.getLogger().log(Level.SEVERE, "Erreur lors de la connexion au bot Discord", e);
        }
    }

    public void disconnect() {
        if (jda != null) {
            jda.shutdown();
        }
    }

    private boolean isBotReady() {
        return jda != null && jda.getStatus().equals(JDA.Status.CONNECTED);
    }

    // ========== BAN NOTIFICATIONS ==========

    public void sendBanNotification(Ban ban) {
        if (!isBotReady()) return;

        // Folia : Utilisation du nouveau AsyncScheduler
        Bukkit.getAsyncScheduler().runNow(plugin, (task) -> {
            try {
                TextChannel channel = jda.getTextChannelById(channelId);
                if (channel == null) return;

                EmbedBuilder embed = new EmbedBuilder();
                embed.setTitle("🔨 Bannissement");
                embed.setColor(Color.RED);
                embed.addField("Joueur", ban.getPlayerName(), true);
                embed.addField("Staff", ban.getStaffName() != null ? ban.getStaffName() : "Console", true);
                embed.addField("Raison", ban.getReason(), false);

                String duration = ban.isPermanent() ? "**Permanent**" :
                        TimeUtils.formatDuration(ban.getExpirationTime() - ban.getBanTime());
                embed.addField("Durée", duration, true);

                if (!ban.isPermanent()) {
                    embed.addField("Expire le", TimeUtils.formatDate(ban.getExpirationTime(),
                            plugin.getConfigManager().getDateFormat()), true);
                }

                embed.setTimestamp(Instant.now());
                embed.setFooter("AdvancedBanSystem", null);

                channel.sendMessageEmbeds(embed.build()).queue();
            } catch (Exception e) {
                plugin.getLogger().warning("Erreur envoi notification Discord : " + e.getMessage());
            }
        });
    }

    public void sendUnbanNotification(String playerName, String staffName) {
        if (!isBotReady()) return;

        Bukkit.getAsyncScheduler().runNow(plugin, (task) -> {
            try {
                TextChannel channel = jda.getTextChannelById(channelId);
                if (channel == null) return;

                EmbedBuilder embed = new EmbedBuilder();
                embed.setTitle("✅ Débannissement");
                embed.setColor(Color.GREEN);
                embed.addField("Joueur", playerName, true);
                embed.addField("Débanni par", staffName, true);
                embed.setTimestamp(Instant.now());

                channel.sendMessageEmbeds(embed.build()).queue();
            } catch (Exception e) {
                plugin.getLogger().warning("Erreur Discord Unban : " + e.getMessage());
            }
        });
    }

    // ========== IP BAN NOTIFICATIONS ==========

    public void sendIPBanNotification(IPBan ipBan) {
        if (!isBotReady()) return;

        Bukkit.getAsyncScheduler().runNow(plugin, (task) -> {
            try {
                TextChannel channel = jda.getTextChannelById(channelId);
                if (channel == null) return;

                EmbedBuilder embed = new EmbedBuilder();
                embed.setTitle("🚫 Ban IP");
                embed.setColor(Color.BLACK);
                embed.addField("IP", ipBan.getIpAddress(), true);
                embed.addField("Staff", ipBan.getStaffName(), true);
                embed.addField("Raison", ipBan.getReason(), false);
                embed.setTimestamp(Instant.now());

                channel.sendMessageEmbeds(embed.build()).queue();
            } catch (Exception e) {
                plugin.getLogger().warning("Erreur Discord IPBan : " + e.getMessage());
            }
        });
    }

    // ========== MUTE NOTIFICATIONS ==========

    public void sendMuteNotification(Mute mute) {
        if (!isBotReady()) return;

        Bukkit.getAsyncScheduler().runNow(plugin, (task) -> {
            try {
                TextChannel channel = jda.getTextChannelById(channelId);
                if (channel == null) return;

                EmbedBuilder embed = new EmbedBuilder();
                embed.setTitle("🔇 Mute");
                embed.setColor(Color.ORANGE);
                embed.addField("Joueur", mute.getPlayerName(), true);
                embed.addField("Staff", mute.getStaffName(), true);
                embed.addField("Raison", mute.getReason(), false);

                String dur = mute.isPermanent() ? "Permanent" : TimeUtils.formatDuration(mute.getExpirationTime() - mute.getMuteTime());
                embed.addField("Durée", dur, true);
                embed.setTimestamp(Instant.now());

                channel.sendMessageEmbeds(embed.build()).queue();
            } catch (Exception e) {
                plugin.getLogger().warning("Erreur Discord Mute : " + e.getMessage());
            }
        });
    }

    // ========== REPORT NOTIFICATIONS ==========

    public void sendReportNotification(Report report) {
        if (!isBotReady()) return;

        Bukkit.getAsyncScheduler().runNow(plugin, (task) -> {
            try {
                TextChannel channel = jda.getTextChannelById(channelId);
                if (channel == null) return;

                EmbedBuilder embed = new EmbedBuilder();
                embed.setTitle("🚨 Nouveau Signalement");
                embed.setColor(Color.YELLOW);
                embed.addField("Cible", report.getReportedName(), true);
                embed.addField("Auteur", report.getReporterName(), true);
                embed.addField("Raison", report.getReason(), false);
                embed.addField("Action", "Utilisez `/reports` en jeu", false);
                embed.setTimestamp(Instant.now());

                channel.sendMessageEmbeds(embed.build()).queue();
            } catch (Exception e) {
                plugin.getLogger().warning("Erreur Discord Report : " + e.getMessage());
            }
        });
    }

    public void sendKickNotification(String playerName, String staffName, String reason) {
        if (!isBotReady()) return;

        Bukkit.getAsyncScheduler().runNow(plugin, (task) -> {
            try {
                TextChannel channel = jda.getTextChannelById(channelId);
                if (channel == null) return;

                EmbedBuilder embed = new EmbedBuilder();
                embed.setTitle("👢 Expulsion");
                embed.setColor(Color.LIGHT_GRAY);
                embed.addField("Joueur", playerName, true);
                embed.addField("Staff", staffName, true);
                embed.addField("Raison", reason, false);
                embed.setTimestamp(Instant.now());

                channel.sendMessageEmbeds(embed.build()).queue();
            } catch (Exception e) {
                plugin.getLogger().warning("Erreur Discord Kick : " + e.getMessage());
            }
        });
    }

    public void sendIPUnbanNotification(String ipAddress, String staffName) {
        if (!isBotReady()) return;

        Bukkit.getAsyncScheduler().runNow(plugin, (task) -> {
            try {
                TextChannel channel = jda.getTextChannelById(channelId);
                if (channel == null) return;

                EmbedBuilder embed = new EmbedBuilder();
                embed.setTitle("✅ Déban IP");
                embed.setColor(Color.GREEN);
                embed.addField("IP", ipAddress, true);
                embed.addField("Staff", staffName, true);
                embed.setTimestamp(Instant.now());

                channel.sendMessageEmbeds(embed.build()).queue();
            } catch (Exception e) {
                plugin.getLogger().warning("Erreur Discord IP Unban : " + e.getMessage());
            }
        });
    }

    public void sendUnmuteNotification(String playerName, String staffName) {
        if (!isBotReady()) return;

        Bukkit.getAsyncScheduler().runNow(plugin, (task) -> {
            try {
                TextChannel channel = jda.getTextChannelById(channelId);
                if (channel == null) return;

                EmbedBuilder embed = new EmbedBuilder();
                embed.setTitle("🔊 Unmute");
                embed.setColor(Color.GREEN);
                embed.addField("Joueur", playerName, true);
                embed.addField("Staff", staffName, true);
                embed.setTimestamp(Instant.now());

                channel.sendMessageEmbeds(embed.build()).queue();
            } catch (Exception e) {
                plugin.getLogger().warning("Erreur Discord Unmute : " + e.getMessage());
            }
        });
    }

    public JDA getJda() {
        return jda;
    }
}