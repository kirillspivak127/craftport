package app

import (
	"cmp"
	"errors"
	"fmt"
	"os"
	"path/filepath"
	"slices"

	"gopkg.in/yaml.v3"
)

var ErrNotFound = errors.New("server not found")

type Store struct {
	dataRoot string
}

func NewStore(dataRoot string) *Store {
	return &Store{
		dataRoot: dataRoot,
	}
}

func (s *Store) serverPath(id string) (string, error) {
	if err := ValidateServerID(id); err != nil {
		return "", err
	}

	return filepath.Join(s.dataRoot, id, "server.yaml"), nil
}

func (s *Store) Load(id string) (Server, error) {
	path, err := s.serverPath(id)
	if err != nil {
		return Server{}, err
	}

	data, err := os.ReadFile(path)
	if errors.Is(err, os.ErrNotExist) {
		return Server{}, fmt.Errorf("server %q: %w", id, ErrNotFound)
	}
	if err != nil {
		return Server{}, fmt.Errorf("read server %q: %w", id, err)
	}

	var server Server
	if err := yaml.Unmarshal(data, &server); err != nil {
		return Server{}, fmt.Errorf("parse server %q: %w", id, err)
	}

	if server.ID != id {
		return Server{}, fmt.Errorf(
			"server id mismatch: directory %q, config %q: %w",
			id, server.ID, ErrInvalid,
		)
	}

	if err := server.Validate(); err != nil {
		return Server{}, fmt.Errorf("validate server %q: %w", id, err)
	}

	return server, nil
}

func (s *Store) List() ([]Server, error) {
	entries, err := os.ReadDir(s.dataRoot)
	if errors.Is(err, os.ErrNotExist) {
		return []Server{}, nil
	}
	if err != nil {
		return nil, fmt.Errorf("list servers in %q: %w", s.dataRoot, err)
	}

	servers := make([]Server, 0, len(entries))

	for _, entry := range entries {
		if !entry.IsDir() {
			continue
		}

		server, err := s.Load(entry.Name())
		if errors.Is(err, ErrNotFound) {
			continue
		}
		if err != nil {
			return nil, err
		}

		servers = append(servers, server)
	}

	slices.SortFunc(servers, func(a, b Server) int {
		return cmp.Compare(a.ID, b.ID)
	})

	return servers, nil
}
