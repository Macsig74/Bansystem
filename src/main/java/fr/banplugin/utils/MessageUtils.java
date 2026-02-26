package fr.banplugin.utils;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;

public class MessageUtils {

    // Sérialiseur pour les codes couleurs classiques (&c, &l, etc.)
    private static final LegacyComponentSerializer LEGACY_SERIALIZER =
            LegacyComponentSerializer.builder()
                    .character('&')
                    .extractUrls()
                    .hexColors()
                    .build();

    // Sérialiseur pour le texte brut (sans couleur)
    private static final PlainTextComponentSerializer PLAIN_SERIALIZER =
            PlainTextComponentSerializer.plainText();

    // Support pour MiniMessage <red>Texte</red> (Standard Paper/Folia)
    private static final MiniMessage MINI_MESSAGE = MiniMessage.miniMessage();

    /**
     * Transforme les codes & en couleurs Legacy.
     * Sur Folia, essayez de privilégier toComponent() pour l'envoi de messages.
     */
    public static String colorize(String message) {
        if (message == null || message.isEmpty()) return "";
        // On désérialise puis on resérialise en format section (§) pour la compatibilité String
        return LegacyComponentSerializer.legacySection().serialize(LEGACY_SERIALIZER.deserialize(message));
    }

    /**
     * Convertit une String (Legacy ou MiniMessage) en Component Adventure.
     * C'est la méthode à utiliser pour player.sendMessage() sur Folia.
     */
    public static Component toComponent(String message) {
        if (message == null || message.isEmpty()) return Component.empty();

        // Si le message contient des balises MiniMessage <...>, on l'utilise
        if (message.contains("<") && message.contains(">")) {
            return MINI_MESSAGE.deserialize(message).decorationIfAbsent(TextDecoration.ITALIC, TextDecoration.State.FALSE);
        }

        // Sinon, on traite le format & classique
        return LEGACY_SERIALIZER.deserialize(message).decorationIfAbsent(TextDecoration.ITALIC, TextDecoration.State.FALSE);
    }

    /**
     * Supprime toutes les couleurs d'un message.
     */
    public static String stripColor(String message) {
        if (message == null || message.isEmpty()) return "";
        return PLAIN_SERIALIZER.serialize(toComponent(message));
    }

    /**
     * Remplace les placeholders et gère la colorisation.
     */
    public static String replacePlaceholders(String message, String... replacements) {
        if (message == null || replacements.length % 2 != 0) return message;

        String result = message;
        for (int i = 0; i < replacements.length; i += 2) {
            String target = replacements[i];
            String value = replacements[i + 1] != null ? replacements[i + 1] : "null";
            result = result.replace("{" + target + "}", value);
        }
        return result;
    }
}