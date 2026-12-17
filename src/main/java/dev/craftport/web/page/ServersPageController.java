package dev.craftport.web.page;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import org.springframework.web.util.HtmlUtils;

import dev.craftport.app.DeploymentInProgressException;
import dev.craftport.app.DeploymentService;
import dev.craftport.app.ServerNotFoundException;
import dev.craftport.app.ServerService;
import dev.craftport.domain.Loader;
import dev.craftport.domain.LoaderType;
import dev.craftport.domain.ModEntry;
import dev.craftport.domain.ServerDefinition;
import dev.craftport.mods.ModSearchResult;
import dev.craftport.mods.ModrinthClient;
import dev.craftport.runtime.ContainerStatus;
import dev.craftport.runtime.DockerException;

@Controller
public class ServersPageController {
    private static final Logger log = LoggerFactory.getLogger(ServersPageController.class);

    private final ServerService serverService;
    private final DeploymentService deploymentService;
    private final ModrinthClient modrinthClient;

    public ServersPageController(
            ServerService serverService,
            DeploymentService deploymentService,
            ModrinthClient modrinthClient) {
        this.serverService = serverService;
        this.deploymentService = deploymentService;
        this.modrinthClient = modrinthClient;
    }

    @GetMapping("/")
    String list(Model model) {
        addServersModel(model);
        return "servers";
    }

    @GetMapping("/servers/panel")
    String serversPanel(Model model) {
        addServersModel(model);
        return "servers :: servers-panel";
    }

    private void addServersModel(Model model) {
        var servers = serverService.list();
        Map<String, ContainerStatus> statuses = new HashMap<>();
        for (var server : servers) {
            statuses.put(server.id(), status(server.id()));
        }

        model.addAttribute("servers", servers);
        model.addAttribute("statuses", statuses);
    }

    @GetMapping("/servers/new")
    String newServer(Model model) {
        addFormModel(model, defaultForm(), false, null, List.of(), "", List.of());
        model.addAttribute("pageTitle", "Новый сервер");
        model.addAttribute("kicker", "Создание");
        model.addAttribute("subtitle", "Основные параметры будущего Minecraft-сервера");
        model.addAttribute("formAction", "/servers");
        model.addAttribute("submitLabel", "Создать сервер");
        return "server-form";
    }

    @GetMapping("/servers/{id}/edit")
    String editServer(
            @PathVariable String id,
            @RequestParam(defaultValue = "") String query,
            Model model,
            RedirectAttributes redirectAttributes) {
        try {
            var server = serverService.get(id);
            var form = formFromServer(server);
            var results = List.<ModSearchResult>of();

            if (!query.isBlank()) {
                try {
                    results = modrinthClient.search(query, server.minecraft(), server.loader().type());
                } catch (RuntimeException e) {
                    model.addAttribute("searchError", e.getMessage());
                }
            }

            addFormModel(model, form, true, id, server.mods(), query, results);
            model.addAttribute("pageTitle", "Настройки сервера");
            model.addAttribute("kicker", "Редактирование");
            model.addAttribute("subtitle", "Параметры, моды и удаление сервера " + server.name());
            model.addAttribute("formAction", "/servers/" + id);
            model.addAttribute("submitLabel", "Сохранить изменения");
            return "server-form";
        } catch (ServerNotFoundException e) {
            redirectAttributes.addFlashAttribute("error", "Сервер не найден");
            return "redirect:/";
        }
    }

    @PostMapping("/servers")
    String createServer(
            @RequestParam(defaultValue = "") String id,
            @RequestParam(defaultValue = "") String name,
            @RequestParam(defaultValue = "") String host,
            @RequestParam(defaultValue = "") String port,
            @RequestParam(defaultValue = "") String minecraft,
            @RequestParam(defaultValue = "") String loaderType,
            @RequestParam(defaultValue = "") String loaderVersion,
            @RequestParam(defaultValue = "") String memory,
            @RequestParam(defaultValue = "") String motd,
            @RequestParam(defaultValue = "") String maxPlayers,
            @RequestParam(defaultValue = "") String whitelist,
            @RequestParam(defaultValue = "") String ops,
            @RequestParam(defaultValue = "true") String onlineMode,
            Model model,
            RedirectAttributes redirectAttributes) {
        var form = formMap(id, name, host, port, minecraft, loaderType, loaderVersion, memory, motd, maxPlayers,
                whitelist, ops, onlineMode);

        try {
            var server = buildServer(id, form, List.of(), Map.of());
            if (serverService.exists(server.id())) {
                throw new IllegalArgumentException("Сервер с ID «" + server.id() + "» уже существует");
            }

            serverService.create(server);
            redirectAttributes.addFlashAttribute("message", "Сервер «" + server.name() + "» создан");
            return "redirect:/";
        } catch (IllegalArgumentException e) {
            addFormModel(model, form, false, null, List.of(), "", List.of());
            model.addAttribute("pageTitle", "Новый сервер");
            model.addAttribute("kicker", "Создание");
            model.addAttribute("subtitle", "Основные параметры будущего Minecraft-сервера");
            model.addAttribute("formAction", "/servers");
            model.addAttribute("submitLabel", "Создать сервер");
            model.addAttribute("error", validationMessage(e.getMessage()));
            return "server-form";
        }
    }

    @PostMapping("/servers/{id}")
    String updateServer(
            @PathVariable String id,
            @RequestParam(defaultValue = "") String name,
            @RequestParam(defaultValue = "") String host,
            @RequestParam(defaultValue = "") String port,
            @RequestParam(defaultValue = "") String minecraft,
            @RequestParam(defaultValue = "") String loaderType,
            @RequestParam(defaultValue = "") String loaderVersion,
            @RequestParam(defaultValue = "") String memory,
            @RequestParam(defaultValue = "") String motd,
            @RequestParam(defaultValue = "") String maxPlayers,
            @RequestParam(defaultValue = "") String whitelist,
            @RequestParam(defaultValue = "") String ops,
            @RequestParam(defaultValue = "true") String onlineMode,
            Model model,
            RedirectAttributes redirectAttributes) {
        var form = formMap(id, name, host, port, minecraft, loaderType, loaderVersion, memory, motd, maxPlayers,
                whitelist, ops, onlineMode);

        try {
            var existing = serverService.get(id);
            var server = buildServer(id, form, existing.mods(), existing.serverProperties());
            serverService.update(server);
            redirectAttributes.addFlashAttribute("message", "Сервер «" + server.name() + "» сохранён");
            return "redirect:/servers/" + id + "/edit";
        } catch (IllegalArgumentException e) {
            var mods = List.<ModEntry>of();
            try {
                mods = serverService.get(id).mods();
            } catch (RuntimeException ignored) {
            }
            addFormModel(model, form, true, id, mods, "", List.of());
            model.addAttribute("pageTitle", "Настройки сервера");
            model.addAttribute("kicker", "Редактирование");
            model.addAttribute("subtitle", "Параметры, моды и удаление сервера");
            model.addAttribute("formAction", "/servers/" + id);
            model.addAttribute("submitLabel", "Сохранить изменения");
            model.addAttribute("error", validationMessage(e.getMessage()));
            return "server-form";
        }
    }

    @PostMapping("/servers/{id}/delete")
    String deleteServer(@PathVariable String id, RedirectAttributes redirectAttributes) {
        try {
            var server = serverService.get(id);
            serverService.delete(id);
            redirectAttributes.addFlashAttribute("message", "Сервер «" + server.name() + "» удалён");
        } catch (RuntimeException e) {
            log.warn("delete server {} failed: {}", id, e.getMessage());
            redirectAttributes.addFlashAttribute("error", "Не удалось удалить сервер");
        }
        return "redirect:/";
    }

    @GetMapping("/servers/{id}/mods/search")
    String searchMods(
            @PathVariable String id,
            @RequestParam(defaultValue = "") String query,
            Model model) {
        var results = List.<ModSearchResult>of();
        try {
            var server = serverService.get(id);
            if (!query.isBlank()) {
                results = modrinthClient.search(query, server.minecraft(), server.loader().type());
            }
        } catch (RuntimeException e) {
            model.addAttribute("searchError",
                    e instanceof ServerNotFoundException ? "Сервер не найден" : e.getMessage());
        }

        model.addAttribute("serverId", id);
        model.addAttribute("searchQuery", query);
        model.addAttribute("searchResults", results);
        return "server-form :: mod-search-results";
    }

    @PostMapping("/servers/{id}/mods")
    String addMod(
            @PathVariable String id,
            @RequestParam(defaultValue = "") String slug,
            @RequestParam(defaultValue = "") String query,
            RedirectAttributes redirectAttributes) {
        try {
            var server = serverService.get(id);
            var slugValue = slug.trim();
            if (slugValue.isEmpty()) {
                throw new IllegalArgumentException("Не указан мод");
            }
            if (server.mods().stream().anyMatch(mod -> mod.slug().equals(slugValue))) {
                throw new IllegalArgumentException("Мод «" + slugValue + "» уже добавлен");
            }

            var version = modrinthClient.findCompatibleVersion(slugValue, server.minecraft(), server.loader().type());
            var mods = new ArrayList<>(server.mods());
            mods.add(new ModEntry(slugValue, version.side(), version.version()));
            serverService.update(withMods(server, mods));

            if (version.side().name().equals("CLIENT")) {
                redirectAttributes.addFlashAttribute("message",
                        "Мод «" + slugValue + "» добавлен как клиентский и не будет установлен на сервер");
            } else {
                redirectAttributes.addFlashAttribute("message", "Мод «" + slugValue + "» добавлен");
            }
        } catch (RuntimeException e) {
            log.warn("add mod {} to server {} failed: {}", slug, id, e.getMessage());
            redirectAttributes.addFlashAttribute("error", e.getMessage());
        }

        if (query != null && !query.isBlank()) {
            redirectAttributes.addAttribute("query", query);
        }
        return "redirect:/servers/" + id + "/edit";
    }

    @PostMapping("/servers/{id}/mods/{slug}/delete")
    String removeMod(
            @PathVariable String id,
            @PathVariable String slug,
            RedirectAttributes redirectAttributes) {
        try {
            var server = serverService.get(id);
            var mods = server.mods().stream()
                    .filter(mod -> !mod.slug().equals(slug))
                    .toList();
            serverService.update(withMods(server, mods));
            redirectAttributes.addFlashAttribute("message", "Мод «" + slug + "» убран");
        } catch (RuntimeException e) {
            log.warn("remove mod {} from server {} failed: {}", slug, id, e.getMessage());
            redirectAttributes.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/servers/" + id + "/edit";
    }

    @PostMapping("/servers/{id}/deploy")
    String deploy(@PathVariable String id, RedirectAttributes redirectAttributes) {
        try {
            deploymentService.deploy(id);
            redirectAttributes.addFlashAttribute("message", "Сервер развёрнут");
        } catch (RuntimeException e) {
            log.warn("deploy server {} failed: {}", id, e.getMessage());
            redirectAttributes.addFlashAttribute("error", errorMessage(e));
        }
        return "redirect:/";
    }

    @PostMapping(value = "/servers/{id}/deploy", headers = "HX-Request=true")
    @ResponseBody
    ResponseEntity<String> deployHtmx(@PathVariable String id) {
        try {
            deploymentService.deploy(id);
            return noticeResponse("cp-notice-success", "Сервер развёрнут");
        } catch (RuntimeException e) {
            log.warn("deploy server {} failed: {}", id, e.getMessage());
            return errorResponse(e);
        }
    }

    @PostMapping("/servers/{id}/restart")
    String restart(@PathVariable String id, RedirectAttributes redirectAttributes) {
        try {
            deploymentService.restart(id);
            redirectAttributes.addFlashAttribute("message", "Сервер перезапущен");
        } catch (RuntimeException e) {
            log.warn("restart server {} failed: {}", id, e.getMessage());
            redirectAttributes.addFlashAttribute("error", errorMessage(e));
        }
        return "redirect:/";
    }

    @PostMapping(value = "/servers/{id}/restart", headers = "HX-Request=true")
    @ResponseBody
    ResponseEntity<String> restartHtmx(@PathVariable String id) {
        try {
            deploymentService.restart(id);
            return noticeResponse("cp-notice-success", "Сервер перезапущен");
        } catch (RuntimeException e) {
            log.warn("restart server {} failed: {}", id, e.getMessage());
            return errorResponse(e);
        }
    }

    @PostMapping("/servers/{id}/stop")
    String stop(@PathVariable String id, RedirectAttributes redirectAttributes) {
        try {
            deploymentService.stop(id);
            redirectAttributes.addFlashAttribute("message", "Сервер остановлен");
        } catch (RuntimeException e) {
            log.warn("stop server {} failed: {}", id, e.getMessage());
            redirectAttributes.addFlashAttribute("error", errorMessage(e));
        }
        return "redirect:/";
    }

    @PostMapping(value = "/servers/{id}/stop", headers = "HX-Request=true")
    @ResponseBody
    ResponseEntity<String> stopHtmx(@PathVariable String id) {
        try {
            deploymentService.stop(id);
            return noticeResponse("cp-notice-success", "Сервер остановлен");
        } catch (RuntimeException e) {
            log.warn("stop server {} failed: {}", id, e.getMessage());
            return errorResponse(e);
        }
    }

    @GetMapping("/servers/{id}/logs")
    String logs(@PathVariable String id, Model model) {
        var server = serverService.get(id);
        var status = status(id);
        var hasContainer = status == ContainerStatus.RUNNING
                || status == ContainerStatus.STARTING
                || status == ContainerStatus.UNHEALTHY
                || status == ContainerStatus.EXITED;
        var logs = "";

        if (hasContainer) {
            try {
                logs = deploymentService.logs(id, 200);
            } catch (RuntimeException e) {
                log.warn("logs server {} failed: {}", id, e.getMessage());
                logs = "Не удалось получить логи";
            }
        }

        model.addAttribute("server", server);
        model.addAttribute("status", status);
        model.addAttribute("hasContainer", hasContainer);
        model.addAttribute("logs", logs);
        return "logs";
    }

    @GetMapping(value = "/servers/{id}/logs/content", produces = "text/plain;charset=UTF-8")
    @ResponseBody
    String logsContent(@PathVariable String id) {
        try {
            return deploymentService.logs(id, 200);
        } catch (RuntimeException e) {
            log.warn("logs server {} failed: {}", id, e.getMessage());
            return "Не удалось получить логи";
        }
    }

    private ServerDefinition buildServer(
            String id,
            Map<String, String> form,
            List<ModEntry> mods,
            Map<String, Object> serverProperties) {
        var parsedPort = parseNumber(form.get("port"), "Порт");
        var parsedMaxPlayers = parseNumber(form.get("maxPlayers"), "Максимум игроков");
        LoaderType parsedLoaderType;
        try {
            parsedLoaderType = LoaderType.valueOf(form.get("loaderType").trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("Выбери загрузчик");
        }

        var loaderVersion = form.get("loaderVersion");
        var properties = new LinkedHashMap<String, Object>(serverProperties);
        properties.put("online-mode", !"false".equalsIgnoreCase(form.get("onlineMode")));
        return new ServerDefinition(
                id.trim(),
                form.get("name").trim(),
                form.get("host").trim(),
                parsedPort,
                form.get("minecraft").trim(),
                new Loader(parsedLoaderType, loaderVersion.isBlank() ? null : loaderVersion.trim()),
                form.get("memory").trim(),
                form.get("motd").trim(),
                parsedMaxPlayers,
                parseList(form.get("whitelist")),
                parseList(form.get("ops")),
                mods,
                properties);
    }

    private ServerDefinition withMods(ServerDefinition server, List<ModEntry> mods) {
        return new ServerDefinition(
                server.id(),
                server.name(),
                server.host(),
                server.port(),
                server.minecraft(),
                server.loader(),
                server.memory(),
                server.motd(),
                server.maxPlayers(),
                server.whitelist(),
                server.ops(),
                mods,
                server.serverProperties());
    }

    private void addFormModel(
            Model model,
            Map<String, String> form,
            boolean editing,
            String serverId,
            List<ModEntry> mods,
            String searchQuery,
            List<ModSearchResult> searchResults) {
        model.addAttribute("form", form);
        model.addAttribute("editing", editing);
        model.addAttribute("serverId", serverId);
        model.addAttribute("mods", mods);
        model.addAttribute("searchQuery", searchQuery);
        model.addAttribute("searchResults", searchResults);
    }

    private Map<String, String> formMap(
            String id,
            String name,
            String host,
            String port,
            String minecraft,
            String loaderType,
            String loaderVersion,
            String memory,
            String motd,
            String maxPlayers,
            String whitelist,
            String ops,
            String onlineMode) {
        var form = new LinkedHashMap<String, String>();
        form.put("id", id);
        form.put("name", name);
        form.put("host", host);
        form.put("port", port);
        form.put("minecraft", minecraft);
        form.put("loaderType", loaderType);
        form.put("loaderVersion", loaderVersion);
        form.put("memory", memory);
        form.put("motd", motd);
        form.put("maxPlayers", maxPlayers);
        form.put("whitelist", whitelist);
        form.put("ops", ops);
        form.put("onlineMode", onlineMode);
        return form;
    }

    private Map<String, String> formFromServer(ServerDefinition server) {
        return formMap(
                server.id(),
                server.name(),
                server.host(),
                String.valueOf(server.port()),
                server.minecraft(),
                server.loader().type().name(),
                server.loader().version() == null ? "" : server.loader().version(),
                server.memory(),
                server.motd(),
                String.valueOf(server.maxPlayers()),
                String.join("\n", server.whitelist()),
                String.join("\n", server.ops()),
                server.onlineMode() ? "true" : "false");
    }

    private ContainerStatus status(String id) {
        try {
            return deploymentService.status(id);
        } catch (RuntimeException e) {
            log.warn("status server {} failed: {}", id, e.getMessage());
            return ContainerStatus.UNKNOWN;
        }
    }

    private Map<String, String> defaultForm() {
        return formMap("", "", "main", "25565", "1.21.1", "FABRIC", "", "2G", "", "10", "", "", "true");
    }

    private int parseNumber(String value, String field) {
        try {
            return Integer.parseInt(value.trim());
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("Поле «" + field + "» должно быть числом");
        }
    }

    private List<String> parseList(String value) {
        if (value == null || value.isBlank()) {
            return List.of();
        }
        return Arrays.stream(value.split("[,\\n]"))
                .map(String::trim)
                .filter(item -> !item.isEmpty())
                .toList();
    }

    private String validationMessage(String message) {
        if (message == null) {
            return "Проверь поля формы";
        }
        if (message.contains("server id")) {
            return "ID: от 1 до 32 символов, только строчные латинские буквы, цифры и дефис";
        }
        if (message.contains("server name")) {
            return "Укажи название сервера";
        }
        if (message.contains("server host")) {
            return "Укажи хост";
        }
        if (message.contains("port")) {
            return "Порт должен быть от 1 до 65535";
        }
        if (message.contains("minecraft")) {
            return "Укажи версию Minecraft";
        }
        if (message.contains("loader")) {
            return "Проверь загрузчик и его версию";
        }
        if (message.contains("memory")) {
            return "Укажи память, например 2G";
        }
        if (message.contains("maxPlayers")) {
            return "Количество игроков должно быть больше 0";
        }
        if (message.contains("vanilla server cannot have mods")) {
            return "У Vanilla-сервера не может быть модов. Сначала смени загрузчик";
        }
        return message;
    }

    private ResponseEntity<String> errorResponse(RuntimeException e) {
        var notice = "<div class=\"cp-notice cp-notice-error\">"
                + HtmlUtils.htmlEscape(errorMessage(e))
                + "</div>";
        return ResponseEntity.ok()
                .contentType(MediaType.TEXT_HTML)
                .body(notice);
    }

    private String errorMessage(RuntimeException e) {
        if (e instanceof DeploymentInProgressException) {
            return "Операция уже выполняется";
        }
        if (e instanceof ServerNotFoundException) {
            return "Сервер не найден";
        }
        if (e instanceof DockerException) {
            return "Не удалось выполнить операцию Docker";
        }
        return "Не удалось выполнить операцию";
    }

    private ResponseEntity<String> noticeResponse(String cssClass, String message) {
        var notice = "<div class=\"cp-notice " + cssClass + "\">"
                + HtmlUtils.htmlEscape(message)
                + "</div>";
        return ResponseEntity.ok()
                .contentType(MediaType.TEXT_HTML)
                .header("HX-Trigger", "refresh-servers")
                .body(notice);
    }
}
