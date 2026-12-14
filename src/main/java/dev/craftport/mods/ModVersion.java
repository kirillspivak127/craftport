package dev.craftport.mods;

import dev.craftport.domain.ModSide;

public record ModVersion(
        String version,
        ModSide side) {
}
