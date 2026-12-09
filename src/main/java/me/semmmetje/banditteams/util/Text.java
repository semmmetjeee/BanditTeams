package me.semmmetje.banditteams.util;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import net.md_5.bungee.api.ChatColor;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Shared color parser for chat, inventory names, lore and dialogs. */
public final class Text {
    private static final Pattern GRADIENT = Pattern.compile("(?i)<#([0-9a-f]{6}):#([0-9a-f]{6})>");
    private static final Pattern SINGLE_HEX = Pattern.compile("(?i)<#([0-9a-f]{6})>");
    private static final Pattern HEX = Pattern.compile("(?i)&#([0-9a-f]{6})");
    private static final LegacyComponentSerializer LEGACY = LegacyComponentSerializer.legacySection();

    private Text() { }

    public static String color(String input) {
        String result = expandGradients(input == null ? "" : input);
        result = replaceHex(result, SINGLE_HEX);
        result = replaceHex(result, HEX);
        return ChatColor.translateAlternateColorCodes('&', result);
    }

    public static Component component(String input) {
        return LEGACY.deserialize(color(input));
    }

    private static String replaceHex(String input, Pattern pattern) {
        Matcher matcher = pattern.matcher(input);
        StringBuffer output = new StringBuffer();
        while (matcher.find()) {
            String hex = matcher.group(1);
            matcher.appendReplacement(output, Matcher.quoteReplacement(hex(hex)));
        }
        matcher.appendTail(output);
        return output.toString();
    }

    private static String expandGradients(String input) {
        StringBuilder output = new StringBuilder();
        int cursor = 0;
        while (cursor < input.length()) {
            Matcher matcher = GRADIENT.matcher(input);
            if (!matcher.find(cursor)) {
                output.append(input, cursor, input.length());
                break;
            }
            output.append(input, cursor, matcher.start());
            int end = findGradientEnd(input, matcher.end());
            output.append(applyGradient(input.substring(matcher.end(), end), matcher.group(1), matcher.group(2)));
            cursor = end;
        }
        return output.toString();
    }

    private static int findGradientEnd(String input, int start) {
        for (int index = start; index < input.length(); index++) {
            if (input.startsWith("<#", index)) return index;
            if (input.charAt(index) == '&' && index + 1 < input.length()) {
                char code = Character.toLowerCase(input.charAt(index + 1));
                if ("0123456789abcdefklmnor".indexOf(code) >= 0) return index;
            }
        }
        return input.length();
    }

    private static String applyGradient(String segment, String startHex, String endHex) {
        try {
            int start = Integer.parseInt(startHex, 16);
            int end = Integer.parseInt(endHex, 16);
            StringBuilder visible = new StringBuilder();
            StringBuilder formats = new StringBuilder();

            for (int index = 0; index < segment.length();) {
                if (segment.charAt(index) == '&' && index + 1 < segment.length()) {
                    char code = Character.toLowerCase(segment.charAt(index + 1));
                    if ("klmno".indexOf(code) >= 0) {
                        String format = "§" + code;
                        if (!formats.toString().contains(format)) formats.append(format);
                        index += 2;
                        continue;
                    }
                    if (code == 'r') {
                        formats.setLength(0);
                        index += 2;
                        continue;
                    }
                }
                int character = segment.codePointAt(index);
                int length = Character.charCount(character);
                visible.appendCodePoint(character);
                index += length;
            }

            int count = visible.codePointCount(0, visible.length());
            int characterIndex = 0;
            StringBuilder result = new StringBuilder();
            for (int offset = 0; offset < visible.length();) {
                int character = visible.codePointAt(offset);
                int length = Character.charCount(character);
                double progress = count <= 1 ? 0D : (double) characterIndex / (count - 1);
                int red = interpolate((start >> 16) & 255, (end >> 16) & 255, progress);
                int green = interpolate((start >> 8) & 255, (end >> 8) & 255, progress);
                int blue = interpolate(start & 255, end & 255, progress);
                result.append(hex(String.format("%02x%02x%02x", red, green, blue)))
                        .append(formats)
                        .appendCodePoint(character);
                offset += length;
                characterIndex++;
            }
            return result.toString();
        } catch (RuntimeException exception) {
            return segment;
        }
    }

    private static int interpolate(int start, int end, double progress) {
        return (int) Math.round(start + (end - start) * progress);
    }

    private static String hex(String value) {
        StringBuilder output = new StringBuilder("§x");
        for (char character : value.toCharArray()) output.append('§').append(character);
        return output.toString();
    }
}
