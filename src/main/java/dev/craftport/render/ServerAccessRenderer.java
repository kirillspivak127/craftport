package dev.craftport.render;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import dev.craftport.domain.ServerDefinition;
import tools.jackson.databind.json.JsonMapper;

public final class ServerAccessRenderer {
    private static final JsonMapper MAPPER = JsonMapper.builder().build();

    public static String whitelistJson(ServerDefinition server) {
        return writeEntries(server.whitelist(), false);
    }

    public static String opsJson(ServerDefinition server) {
        return writeEntries(server.ops(), true);
    }

    private static String writeEntries(List<String> names, boolean ops) {
        var entries = new ArrayList<Map<String, Object>>();
        for (var name : names) {
            var entry = new LinkedHashMap<String, Object>();
            entry.put("uuid", offlineUuid(name));
            entry.put("name", name);
            if (ops) {
                entry.put("level", 4);
                entry.put("bypassesPlayerLimit", false);
            }
            entries.add(entry);
        }
        try {
            return MAPPER.writeValueAsString(entries);
        } catch (Exception e) {
            throw new IllegalStateException("cannot serialize server access", e);
        }
    }

    private static String offlineUuid(String name) {
        var bytes = ("OfflinePlayer:" + name).getBytes(StandardCharsets.UTF_8);
        return UUID.nameUUIDFromBytes(bytes).toString();
    }

    private ServerAccessRenderer() {
    }
}
