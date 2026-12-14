package dev.craftport.store;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import dev.craftport.domain.Loader;
import dev.craftport.domain.ModEntry;
import dev.craftport.domain.ServerDefinition;
import dev.craftport.store.jpa.ModEntity;
import dev.craftport.store.jpa.ServerEntity;
import dev.craftport.store.jpa.ServerJpaRepository;

@Repository
public class ServerRepository {
    private final ServerJpaRepository jpa;

    public ServerRepository(ServerJpaRepository jpa) {
        this.jpa = jpa;
    }

    @Transactional(readOnly = true)
    public Optional<ServerDefinition> find(String id) {
        return jpa.findById(id).map(this::toDomain);
    }

    @Transactional(readOnly = true)
    public List<ServerDefinition> findAll() {
        return jpa.findAll(Sort.by("id")).stream()
                .map(this::toDomain)
                .toList();
    }

    @Transactional
    public void save(ServerDefinition server) {
        var entity = jpa.findById(server.id())
                .orElseGet(() -> new ServerEntity(server.id()));

        entity.setName(server.name());
        entity.setHost(server.host());
        entity.setPort(server.port());
        entity.setMinecraft(server.minecraft());
        entity.setLoaderType(server.loader().type());
        entity.setLoaderVersion(server.loader().version());
        entity.setMemory(server.memory());
        entity.setMotd(server.motd());
        entity.setMaxPlayers(server.maxPlayers());
        entity.setWhitelist(new ArrayList<>(server.whitelist()));
        entity.setOps(new ArrayList<>(server.ops()));
        entity.setServerProperties(new LinkedHashMap<>(server.serverProperties()));

        entity.getMods().clear();
        jpa.flush();

        for (var mod : server.mods()) {
            var modEntity = new ModEntity();
            modEntity.setServer(entity);
            modEntity.setSlug(mod.slug());
            modEntity.setSide(mod.side());
            modEntity.setVersion(mod.version());
            entity.getMods().add(modEntity);
        }

        jpa.save(entity);
    }

    @Transactional
    public void delete(String id) {
        jpa.deleteById(id);
    }

    @Transactional(readOnly = true)
    public long count() {
        return jpa.count();
    }

    private ServerDefinition toDomain(ServerEntity e) {
        var loader = new Loader(e.getLoaderType(), e.getLoaderVersion());
        var mods = e.getMods().stream()
                .map(m -> new ModEntry(m.getSlug(), m.getSide(), m.getVersion()))
                .toList();

        return new ServerDefinition(
                e.getId(), e.getName(), e.getHost(), e.getPort(),
                e.getMinecraft(), loader, e.getMemory(), e.getMotd(),
                e.getMaxPlayers(), e.getWhitelist(), e.getOps(), mods,
                e.getServerProperties());
    }
}
