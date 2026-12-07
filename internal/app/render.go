package app

import (
	"bytes"
	"fmt"
	"slices"
	"strconv"
	"strings"

	"gopkg.in/yaml.v3"
)

type composeFile struct {
	Services map[string]composeService `yaml:"services"`
}

type composeService struct {
	Image         string            `yaml:"image"`
	ContainerName string            `yaml:"container_name"`
	Restart       string            `yaml:"restart"`
	Ports         []string          `yaml:"ports"`
	Environment   map[string]string `yaml:"environment"`
	Volumes       []string          `yaml:"volumes"`
}

func RenderCompose(server Server) (string, error) {
	javaTag, err := javaImageTag(server.Minecraft)
	if err != nil {
		return "", fmt.Errorf("server %q: %w", server.ID, err)
	}

	env := map[string]string{
		"EULA":    "TRUE",
		"TYPE":    strings.ToUpper(string(server.Loader.Type)),
		"VERSION": server.Minecraft,
		"MEMORY":  server.Memory,
	}

	if len(server.Whitelist) > 0 {
		env["WHITELIST"] = strings.Join(server.Whitelist, ",")
	}
	if len(server.Ops) > 0 {
		env["OPS"] = strings.Join(server.Ops, ",")
	}

	if server.Loader.Version != "" {
		switch server.Loader.Type {
		case LoaderFabric:
			env["FABRIC_LOADER_VERSION"] = server.Loader.Version
		case LoaderNeoForge:
			env["NEOFORGE_VERSION"] = server.Loader.Version
		case LoaderForge:
			env["FORGE_VERSION"] = server.Loader.Version
		}
	}

	compose := composeFile{
		Services: map[string]composeService{
			"minecraft": {
				Image:         "itzg/minecraft-server:" + javaTag,
				ContainerName: "craftport-" + server.ID,
				Restart:       "unless-stopped",
				Ports:         []string{fmt.Sprintf("%d:25565", server.Port)},
				Environment:   env,
				Volumes:       []string{"../data:/data"},
			},
		},
	}

	buf := bytes.Buffer{}
	enc := yaml.NewEncoder(&buf)
	enc.SetIndent(2)
	if err := enc.Encode(&compose); err != nil {
		return "", fmt.Errorf("render compose for %q: %w", server.ID, err)
	}

	return buf.String(), nil
}

func RenderServerProperties(server Server) string {
	props := map[string]string{}

	if strings.TrimSpace(server.MOTD) != "" {
		props["motd"] = server.MOTD
	}

	props["max-players"] = strconv.Itoa(server.MaxPlayers)

	if len(server.Whitelist) > 0 {
		props["white-list"] = "true"
	} else {
		props["white-list"] = "false"
	}

	for key, value := range server.ServerProperties {
		props[key] = fmt.Sprint(value)
	}

	keys := make([]string, 0, len(props))
	for key := range props {
		keys = append(keys, key)
	}
	slices.Sort(keys)

	var b strings.Builder
	for _, key := range keys {
		fmt.Fprintf(&b, "%s=%s\n", key, props[key])
	}

	return b.String()
}

func javaImageTag(minecraft string) (string, error) {
	parts := strings.Split(minecraft, ".")
	if len(parts) < 2 {
		return "", fmt.Errorf("unsupported minecraft version %q: %w", minecraft, ErrInvalid)
	}

	major, err := strconv.Atoi(parts[0])
	if err != nil {
		return "", fmt.Errorf("unsupported minecraft version %q: %w", minecraft, ErrInvalid)
	}

	minor, err := strconv.Atoi(parts[1])
	if err != nil {
		return "", fmt.Errorf("unsupported minecraft version %q: %w", minecraft, ErrInvalid)
	}

	patch := 0
	if len(parts) > 2 {
		patch, err = strconv.Atoi(parts[2])
		if err != nil {
			return "", fmt.Errorf("unsupported minecraft version %q: %w", minecraft, ErrInvalid)
		}
	}

	if major != 1 {
		return "", fmt.Errorf("unsupported minecraft version %q: %w", minecraft, ErrInvalid)
	}

	if minor > 20 || (minor == 20 && patch >= 5) {
		return "java21", nil
	}

	if minor >= 17 {
		return "java17", nil
	}

	return "", fmt.Errorf("minecraft %q is not supported (requires 1.17+): %w", minecraft, ErrInvalid)
}
