package app

import (
	"errors"
	"fmt"
	"regexp"
	"strings"
)

type LoaderType string

const (
	LoaderFabric   LoaderType = "fabric"
	LoaderVanilla  LoaderType = "vanilla"
	LoaderForge    LoaderType = "forge"
	LoaderNeoForge LoaderType = "neoforge"
)

func (l LoaderType) IsValid() bool {
	switch l {
	case LoaderFabric, LoaderVanilla, LoaderForge, LoaderNeoForge:
		return true
	default:
		return false
	}
}

type Loader struct {
	Type    LoaderType `yaml:"type"`
	Version string     `yaml:"version"`
}

type Server struct {
	ID               string         `yaml:"id"`
	Name             string         `yaml:"name"`
	Host             string         `yaml:"host"`
	Port             int            `yaml:"port"`
	Minecraft        string         `yaml:"minecraft"`
	Loader           Loader         `yaml:"loader"`
	Memory           string         `yaml:"memory"`
	MOTD             string         `yaml:"motd"`
	MaxPlayers       int            `yaml:"maxPlayers"`
	Whitelist        []string       `yaml:"whitelist"`
	Ops              []string       `yaml:"ops"`
	ServerProperties map[string]any `yaml:"serverProperties"`
}

var versionRegex = regexp.MustCompile("^[0-9A-Za-z._+-]+$")

var ErrInvalid = errors.New("invalid server")

func (l Loader) Validate() error {
	if l.Version != "" && !versionRegex.MatchString(l.Version) {
		return fmt.Errorf("invalid server loader version %q: %w", l.Version, ErrInvalid)
	}
	if !l.Type.IsValid() {
		return fmt.Errorf("invalid server loader type %q: %w", l.Type, ErrInvalid)
	}
	return nil
}

var idRegex = regexp.MustCompile("^[a-z0-9]([a-z0-9-]{0,30}[a-z0-9])?$")
var memoryRegex = regexp.MustCompile("^[1-9][0-9]*[MG]$")
var minecraftRegex = regexp.MustCompile(`^[0-9]+\.[0-9]+(\.[0-9]+)?$`)
var nickRegex = regexp.MustCompile("^[A-Za-z0-9_]{3,16}$")
var serverPropertiesKeyRegex = regexp.MustCompile("^[A-Za-z0-9._-]+$")

func (s Server) Validate() error {
	if err := ValidateServerID(s.ID); err != nil {
		return err
	}
	if strings.TrimSpace(s.Name) == "" {
		return fmt.Errorf("server name must not be blank: %w", ErrInvalid)
	}
	if strings.TrimSpace(s.Host) == "" {
		return fmt.Errorf("invalid server host %q: %w", s.Host, ErrInvalid)
	}
	if s.Port <= 0 || s.Port > 65535 {
		return fmt.Errorf("invalid server port %d: %w", s.Port, ErrInvalid)
	}
	if !minecraftRegex.MatchString(s.Minecraft) {
		return fmt.Errorf("invalid server minecraft %q: %w", s.Minecraft, ErrInvalid)
	}
	if err := s.Loader.Validate(); err != nil {
		return fmt.Errorf("server %q: %w", s.ID, err)
	}
	if !memoryRegex.MatchString(s.Memory) {
		return fmt.Errorf("invalid server memory %q: %w", s.Memory, ErrInvalid)
	}
	if strings.ContainsAny(s.MOTD, "\n\r") {
		return fmt.Errorf("invalid server motd %q: %w", s.MOTD, ErrInvalid)
	}
	if s.MaxPlayers <= 0 || s.MaxPlayers > 1000 {
		return fmt.Errorf("invalid server max players %d: %w", s.MaxPlayers, ErrInvalid)
	}
	if err := validateNicks("whitelist", s.Whitelist); err != nil {
		return fmt.Errorf("server %q: %w", s.ID, err)
	}
	if err := validateNicks("ops", s.Ops); err != nil {
		return fmt.Errorf("server %q: %w", s.ID, err)
	}

	for key, value := range s.ServerProperties {
		if !serverPropertiesKeyRegex.MatchString(key) {
			return fmt.Errorf("invalid server property key %q: %w", key, ErrInvalid)
		}
		switch v := value.(type) {
		case string:
			if strings.ContainsAny(v, "\r\n") {
				return fmt.Errorf("invalid server property %q value: %w", key, ErrInvalid)
			}
		case bool, int, int64, float64:
		default:
			return fmt.Errorf("invalid server property %q value %q: %w", key, value, ErrInvalid)
		}
	}

	return nil
}

func validateNicks(field string, nicks []string) error {
	for _, nick := range nicks {
		if !nickRegex.MatchString(nick) {
			return fmt.Errorf("%s contains invalid nickname %q: %w", field, nick, ErrInvalid)
		}
	}

	return nil
}

func ValidateServerID(id string) error {
	if !idRegex.MatchString(id) {
		return fmt.Errorf("invalid server id %q: %w", id, ErrInvalid)
	}

	return nil
}
