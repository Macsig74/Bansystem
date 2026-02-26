package fr.banplugin.utils;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class TimeUtils {

    private static final Pattern TIME_PATTERN = Pattern.compile("(\\d+)([smhdwMy])");

    // Cache pour les formateurs de date afin d'éviter la création répétitive d'objets
    private static final ConcurrentHashMap<String, DateTimeFormatter> FORMATTER_CACHE = new ConcurrentHashMap<>();

    /**
     * Parse une durée en format texte (ex: 1d, 2h, 30m, permanent)
     * Parfaitement Thread-Safe pour Folia.
     */
    public static long parseDuration(String duration) {
        if (duration == null || duration.isEmpty()) {
            return 0;
        }

        duration = duration.toLowerCase().trim();

        if (duration.equals("permanent") || duration.equals("perm") ||
                duration.equals("永久") || duration.equals("-1")) {
            return -1;
        }

        Matcher matcher = TIME_PATTERN.matcher(duration);
        long totalMillis = 0;

        while (matcher.find()) {
            try {
                int amount = Integer.parseInt(matcher.group(1));
                String unit = matcher.group(2);

                switch (unit) {
                    case "s" -> totalMillis += TimeUnit.SECONDS.toMillis(amount);
                    case "m" -> totalMillis += TimeUnit.MINUTES.toMillis(amount);
                    case "h" -> totalMillis += TimeUnit.HOURS.toMillis(amount);
                    case "d" -> totalMillis += TimeUnit.DAYS.toMillis(amount);
                    case "w" -> totalMillis += TimeUnit.DAYS.toMillis(amount * 7L);
                    case "M" -> totalMillis += TimeUnit.DAYS.toMillis(amount * 30L); // Approx
                    case "y" -> totalMillis += TimeUnit.DAYS.toMillis(amount * 365L); // Approx
                }
            } catch (NumberFormatException ignored) {}
        }

        return totalMillis > 0 ? totalMillis : 0;
    }

    /**
     * Formate une durée en millisecondes en texte lisible.
     */
    public static String formatDuration(long millis) {
        if (millis < 0) return "Permanent";
        if (millis == 0) return "0 seconde";

        long days = TimeUnit.MILLISECONDS.toDays(millis);
        long hours = TimeUnit.MILLISECONDS.toHours(millis) % 24;
        long minutes = TimeUnit.MILLISECONDS.toMinutes(millis) % 60;
        long seconds = TimeUnit.MILLISECONDS.toSeconds(millis) % 60;

        StringBuilder sb = new StringBuilder();

        if (days > 0) {
            sb.append(days).append(" jour").append(days > 1 ? "s" : "");
        }
        if (hours > 0) {
            if (!sb.isEmpty()) sb.append(" ");
            sb.append(hours).append(" heure").append(hours > 1 ? "s" : "");
        }
        if (minutes > 0 && days == 0) { // On n'affiche les minutes que si la durée est < 1 jour pour la clarté
            if (!sb.isEmpty()) sb.append(" ");
            sb.append(minutes).append(" minute").append(minutes > 1 ? "s" : "");
        }
        if (sb.isEmpty()) {
            return seconds + " seconde" + (seconds > 1 ? "s" : "");
        }

        return sb.toString();
    }

    /**
     * Formate une date de manière Thread-Safe (Important pour Folia).
     */
    public static String formatDate(long timestamp, String format) {
        if (timestamp < 0) return "Jamais";

        // On récupère ou on crée le formateur (DateTimeFormatter est thread-safe)
        DateTimeFormatter dtf = FORMATTER_CACHE.computeIfAbsent(format, DateTimeFormatter::ofPattern);

        LocalDateTime date = LocalDateTime.ofInstant(Instant.ofEpochMilli(timestamp), ZoneId.systemDefault());
        return dtf.format(date);
    }

    /**
     * Calcule le temps restant par rapport à l'instant T.
     */
    public static long getTimeRemaining(long expirationTime) {
        if (expirationTime < 0) return -1;
        long remaining = expirationTime - System.currentTimeMillis();
        return Math.max(0, remaining);
    }

    /**
     * Vérifie l'expiration.
     */
    public static boolean isExpired(long expirationTime) {
        if (expirationTime < 0) return false;
        return System.currentTimeMillis() >= expirationTime;
    }
}