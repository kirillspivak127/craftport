package dev.craftport.render;

import dev.craftport.domain.ModSide;
import dev.craftport.domain.ServerDefinition;

public final class ComposeRenderer {

	public static String render(ServerDefinition server) {
		var javaTag = JavaVersionMapper.map(server.minecraft()).imageTag();

		var extraEnv = new StringBuilder();
		if (!server.whitelist().isEmpty()) {
			extraEnv.append("\n      WHITELIST: \"%s\"".formatted(String.join(",", server.whitelist())));
		}
		if (!server.ops().isEmpty()) {
			extraEnv.append("\n      OPS: \"%s\"".formatted(String.join(",", server.ops())));
		}

		var serverMods = server.mods().stream()
				.filter(mod -> mod.side() == ModSide.SERVER || mod.side() == ModSide.BOTH)
				.map(mod -> mod.version() == null || mod.version().isBlank()
						? mod.slug()
						: mod.slug() + ":" + mod.version())
				.sorted()
				.toList();
		if (!serverMods.isEmpty()) {
			extraEnv.append("\n      MODRINTH_PROJECTS: \"%s\"".formatted(String.join(",", serverMods)));
			extraEnv.append("\n      MODRINTH_DOWNLOAD_DEPENDENCIES: \"required\"");
		}

		if (!isOnlineMode(server)) {
			extraEnv.append("\n      ONLINE_MODE: \"FALSE\"");
		}

		var loaderVersion = server.loader().version();
		if (loaderVersion != null && !loaderVersion.isBlank()) {
			switch (server.loader().type()) {
				case FABRIC -> extraEnv.append("\n      FABRIC_LOADER_VERSION: \"%s\""
						.formatted(loaderVersion));
				case NEOFORGE -> extraEnv.append("\n      NEOFORGE_VERSION: \"%s\""
						.formatted(loaderVersion));
				case FORGE -> extraEnv.append("\n      FORGE_VERSION: \"%s\""
						.formatted(loaderVersion));
				default -> {
				}
			}
		}

		return """
				services:
				  minecraft:
				    image: itzg/minecraft-server:%s
				    container_name: craftport-%s
				    restart: unless-stopped
				    ports:
				      - "%d:25565"
				    environment:
				      EULA: "TRUE"
				      TYPE: %s
				      VERSION: "%s"
				      MEMORY: %s%s
				    volumes:
				      - ../data:/data
				""".stripIndent().formatted(
				javaTag,
				server.id(),
				server.port(),
				server.loader().type(),
				server.minecraft(),
				server.memory(),
				extraEnv);
	}

	private static boolean isOnlineMode(ServerDefinition server) {
		var value = server.serverProperties().get("online-mode");
		if (value == null) {
			return true;
		}
		if (value instanceof Boolean bool) {
			return bool;
		}
		return !"false".equalsIgnoreCase(String.valueOf(value).trim());
	}

	private ComposeRenderer() {
	}
}
