package dev.craftport.domain;

public enum ModSide {
    CLIENT,
    SERVER,
    BOTH;

    public String label() {
        return switch (this) {
            case CLIENT -> "Клиент";
            case SERVER -> "Сервер";
            case BOTH -> "Сервер и клиент";
        };
    }
}
