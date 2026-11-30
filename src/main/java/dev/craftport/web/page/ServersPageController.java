package dev.craftport.web.page;

import dev.craftport.app.ServerService;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
public class ServersPageController {
    private final ServerService serverService;

    public ServersPageController(
            ServerService serverService) {
        this.serverService = serverService;
    }

    @GetMapping("/")
    String list(Model model) {
        model.addAttribute("servers", serverService.list());
        return "servers";
    }
}
