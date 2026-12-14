package dev.craftport.mods;

import dev.craftport.domain.ModSide;

public record ModSearchResult(
        String slug,
        String title,
        String description,
        ModSide side) {
}
