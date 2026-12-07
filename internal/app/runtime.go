package app

import (
	"context"
	"errors"
	"fmt"
	"os"
	"os/exec"
	"path/filepath"
	"strings"
	"sync"
	"time"
)

type DockerRuntime struct {
	dataRoot  string
	dockerBin string

	mu    sync.Mutex
	locks map[string]*sync.Mutex
}

func NewDockerRuntime(dataRoot string) *DockerRuntime {
	return &DockerRuntime{
		dataRoot:  dataRoot,
		dockerBin: "docker",
		locks:     make(map[string]*sync.Mutex),
	}
}

func (r *DockerRuntime) Deploy(ctx context.Context, server Server) error {
	lock, err := r.lock(server.ID)
	if err != nil {
		return err
	}
	defer lock.Unlock()

	ctx, cancel := context.WithTimeout(ctx, 10*time.Minute)
	defer cancel()

	if err := r.syncArtifacts(server); err != nil {
		return err
	}

	_, err = r.runDocker(ctx, r.artifactsDir(server.ID),
		"compose", "-p", "craftport-"+server.ID,
		"up", "-d", "--remove-orphans",
	)
	return err
}

func (r *DockerRuntime) Stop(ctx context.Context, id string) error {
	lock, err := r.lock(id)
	if err != nil {
		return err
	}
	defer lock.Unlock()

	ctx, cancel := context.WithTimeout(ctx, 2*time.Minute)
	defer cancel()

	_, err = r.runDocker(ctx, r.artifactsDir(id),
		"compose", "-p", "craftport-"+id, "down",
	)
	return err
}

func (r *DockerRuntime) syncArtifacts(server Server) error {
	serverDir := filepath.Join(r.dataRoot, server.ID)
	artifactsDir := filepath.Join(serverDir, "artifacts")
	dataDir := filepath.Join(serverDir, "data")

	if err := os.MkdirAll(artifactsDir, 0o755); err != nil {
		return fmt.Errorf("create artifacts dir for %q: %w", server.ID, err)
	}
	if err := os.MkdirAll(dataDir, 0o755); err != nil {
		return fmt.Errorf("create data dir for %q: %w", server.ID, err)
	}

	compose, err := RenderCompose(server)
	if err != nil {
		return fmt.Errorf("sync server %q: %w", server.ID, err)
	}

	props := RenderServerProperties(server)

	if err := writeFileAtomic(filepath.Join(artifactsDir, "docker-compose.yaml"), []byte(compose), 0o644); err != nil {
		return fmt.Errorf("write compose for %q: %w", server.ID, err)
	}
	if err := writeFileAtomic(filepath.Join(dataDir, "server.properties"), []byte(props), 0o644); err != nil {
		return fmt.Errorf("write properties for %q: %w", server.ID, err)
	}

	return nil
}

func writeFileAtomic(path string, data []byte, perm os.FileMode) error {
	dir := filepath.Dir(path)

	f, err := os.CreateTemp(dir, ".tmp-*")
	if err != nil {
		return err
	}
	tmp := f.Name()
	defer os.Remove(tmp)

	if _, err := f.Write(data); err != nil {
		f.Close()
		return err
	}
	if err := f.Chmod(perm); err != nil {
		f.Close()
		return err
	}
	if err := f.Close(); err != nil {
		return err
	}

	return os.Rename(tmp, path)
}

func (r *DockerRuntime) runDocker(ctx context.Context, dir string, args ...string) ([]byte, error) {
	cmd := exec.CommandContext(ctx, r.dockerBin, args...)
	cmd.Dir = dir

	out, err := cmd.CombinedOutput()
	if err != nil {
		return out, fmt.Errorf(
			"docker %s: %w: %s",
			strings.Join(args, " "),
			err,
			strings.TrimSpace(string(out)),
		)
	}

	return out, nil
}

var ErrBusy = errors.New("deployment already in progress")

func (r *DockerRuntime) lock(id string) (*sync.Mutex, error) {
	if err := ValidateServerID(id); err != nil {
		return nil, err
	}

	r.mu.Lock()
	lock := r.locks[id]
	if lock == nil {
		lock = &sync.Mutex{}
		r.locks[id] = lock
	}
	r.mu.Unlock()

	if !lock.TryLock() {
		return nil, fmt.Errorf("server %q: %w", id, ErrBusy)
	}

	return lock, nil
}

func (r *DockerRuntime) artifactsDir(id string) string {
	return filepath.Join(r.dataRoot, id, "artifacts")
}
