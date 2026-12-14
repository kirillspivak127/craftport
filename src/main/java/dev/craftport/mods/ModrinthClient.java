package dev.craftport.mods;

import java.util.ArrayList;
import java.util.List;

import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.util.UriComponentsBuilder;

import dev.craftport.domain.LoaderType;
import dev.craftport.domain.ModSide;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@Component
public class ModrinthClient {
    private final RestClient client = RestClient.create();
    private final JsonMapper mapper = JsonMapper.builder().build();

    public List<ModSearchResult> search(String query, String minecraftVersion, LoaderType loaderType) {
        var loader = loaderKey(loaderType);
        var facets = "[[\"project_type:mod\"],[\"versions:" + minecraftVersion
                + "\"],[\"categories:" + loader + "\"]]";
        var uri = UriComponentsBuilder.fromUriString("https://api.modrinth.com/v2/search")
                .queryParam("query", query == null ? "" : query)
                .queryParam("limit", 20)
                .queryParam("facets", facets)
                .build()
                .encode()
                .toUri();

        try {
            var body = client.get().uri(uri).retrieve().body(String.class);
            var root = mapper.readTree(body);
            var results = new ArrayList<ModSearchResult>();
            for (var hit : root.path("hits")) {
                results.add(new ModSearchResult(
                        hit.path("slug").asString(""),
                        hit.path("title").asString(""),
                        hit.path("description").asString(""),
                        sideFromProject(hit)));
            }
            return results;
        } catch (RestClientException e) {
            throw new IllegalStateException("Modrinth недоступен");
        } catch (RuntimeException e) {
            throw new IllegalStateException("Не удалось разобрать ответ Modrinth");
        }
    }

    public ModVersion findCompatibleVersion(String slug, String minecraftVersion, LoaderType loaderType) {
        var loader = loaderKey(loaderType);
        var uri = UriComponentsBuilder.fromUriString("https://api.modrinth.com/v2/project/{slug}/version")
                .queryParam("loaders", "[\"" + loader + "\"]")
                .queryParam("game_versions", "[\"" + minecraftVersion + "\"]")
                .buildAndExpand(slug)
                .encode()
                .toUri();

        try {
            var body = client.get().uri(uri).retrieve().body(String.class);
            var versions = mapper.readTree(body);
            if (!versions.isArray() || versions.isEmpty()) {
                throw new IllegalArgumentException(
                        "У мода нет версии для Minecraft " + minecraftVersion + " и загрузчика " + loader);
            }

            var version = pickVersion(versions);
            return new ModVersion(
                    version.path("version_number").asString(""),
                    sideFromEnvironment(version.path("environment").asString("")));
        } catch (RestClientException e) {
            throw new IllegalArgumentException("Мод не найден в Modrinth");
        } catch (IllegalArgumentException e) {
            throw e;
        } catch (RuntimeException e) {
            throw new IllegalStateException("Не удалось разобрать ответ Modrinth");
        }
    }

    private JsonNode pickVersion(JsonNode versions) {
        for (var version : versions) {
            if ("release".equals(version.path("version_type").asString(""))) {
                return version;
            }
        }
        return versions.get(0);
    }

    private String loaderKey(LoaderType loaderType) {
        return switch (loaderType) {
            case FABRIC -> "fabric";
            case FORGE -> "forge";
            case NEOFORGE -> "neoforge";
            case VANILLA -> throw new IllegalArgumentException("Для Vanilla моды не поддерживаются");
        };
    }

    private ModSide sideFromProject(JsonNode project) {
        var clientSide = project.path("client_side").asString("");
        var serverSide = project.path("server_side").asString("");
        if ("unsupported".equals(serverSide)) {
            return ModSide.CLIENT;
        }
        if ("unsupported".equals(clientSide)) {
            return ModSide.SERVER;
        }
        return ModSide.BOTH;
    }

    private ModSide sideFromEnvironment(String environment) {
        if ("client_only".equals(environment)) {
            return ModSide.CLIENT;
        }
        if ("server_only".equals(environment)) {
            return ModSide.SERVER;
        }
        return ModSide.BOTH;
    }
}
