package dev.craftport.render;

public final class JavaVersionMapper {
    public static JavaVersion map(String minecraftVersion) {
        var parts = minecraftVersion.split("\\.");
        if (parts.length < 2) {
            throw new IllegalArgumentException("unsupported minecraft version: " + minecraftVersion);
        }

        int major = parsePart(parts[0], minecraftVersion);
        int minor = parsePart(parts[1], minecraftVersion);
        int patch = parts.length > 2 ? parsePart(parts[2], minecraftVersion) : 0;

        if (major >= 26) {
            return JavaVersion.JAVA_25;
        }

        if (major != 1 || minor < 10) {
            throw new IllegalArgumentException("unsupported minecraft version: " + minecraftVersion);
        }

        if (minor < 17) {
            return JavaVersion.JAVA_8;
        }

        if (minor < 20 || (minor == 20 && patch < 5)) {
            return JavaVersion.JAVA_17;
        }

        return JavaVersion.JAVA_21;
    }

    private static int parsePart(String part, String minecraftVersion) {
        var end = 0;
        while (end < part.length() && Character.isDigit(part.charAt(end))) {
            end++;
        }
        if (end == 0) {
            throw new IllegalArgumentException("unsupported minecraft version: " + minecraftVersion);
        }
        return Integer.parseInt(part.substring(0, end));
    }

    private JavaVersionMapper() {
    }
}
