package com.ultikits.zero.bukkit.runtime.selection.internal;

import com.ultikits.zero.api.runtime.execution.ExecutionService;
import com.ultikits.zero.api.runtime.selection.EntityHandle;
import com.ultikits.zero.api.runtime.selection.ReadOnlyProperty;
import com.ultikits.zero.kernel.runtime.spi.TaskHandle;
import java.util.NoSuchElementException;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Consumer;
import org.bukkit.Location;
import org.bukkit.Server;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;

/**
 * Live entity handle backed by a UUID.
 *
 * <p>Implementation package. It is public so the selection service can construct it; it is not part
 * of the public contract.
 */
public final class EntityHandleImpl implements EntityHandle {

    private final UUID uuid;
    private final Server server;
    private final Runnable guard;
    private final ExecutionService executions;

    /**
     * Creates a handle for one entity UUID.
     *
     * @param uuid entity UUID
     * @param server the server to resolve the entity from
     * @param guard pre-execution check for the server global thread
     * @param executions the execution service used by {@link #execute(Runnable)}
     */
    public EntityHandleImpl(UUID uuid, Server server, Runnable guard, ExecutionService executions) {
        this.uuid = Objects.requireNonNull(uuid, "uuid");
        this.server = server;
        this.guard = Objects.requireNonNull(guard, "guard");
        this.executions = Objects.requireNonNull(executions, "executions");
    }

    @Override
    public UUID uuid() {
        return uuid;
    }

    @Override
    public boolean isPresent() {
        return optionalEntity().isPresent();
    }

    @Override
    public Optional<Entity> toOptional() {
        return optionalEntity();
    }

    @Override
    public void ifPresent(Consumer<? super Entity> action) {
        Objects.requireNonNull(action, "action");
        optionalEntity().ifPresent(action);
    }

    @Override
    public TaskHandle execute(Runnable action) {
        Objects.requireNonNull(action, "action");
        return executions.entity(requireEntity()).execute(action);
    }

    @Override
    public ReadOnlyProperty<EntityType> type() {
        return new ReadOnlyProperty<>() {
            @Override
            public boolean isPresent() {
                return optionalEntity().isPresent();
            }

            @Override
            public EntityType get() {
                return requireEntity().getType();
            }

            @Override
            public Optional<EntityType> toOptional() {
                return optionalEntity().map(Entity::getType);
            }
        };
    }

    @Override
    public ReadOnlyProperty<Location> location() {
        return new ReadOnlyProperty<>() {
            @Override
            public boolean isPresent() {
                return optionalEntity().isPresent();
            }

            @Override
            public Location get() {
                return requireEntity().getLocation().clone();
            }

            @Override
            public Optional<Location> toOptional() {
                return optionalEntity().map(entity -> entity.getLocation().clone());
            }
        };
    }

    @Override
    public boolean isValid() {
        Optional<Entity> entity = optionalEntity();
        return entity.isPresent() && entity.get().isValid();
    }

    @Override
    public boolean teleport(Location destination) {
        Objects.requireNonNull(destination, "destination");
        Objects.requireNonNull(destination.getWorld(), "destination.world");
        return requireEntity().teleport(destination);
    }

    @Override
    public void remove() {
        requireEntity().remove();
    }

    private Optional<Entity> optionalEntity() {
        guard.run();
        return Optional.ofNullable(server.getEntity(uuid));
    }

    private Entity requireEntity() {
        return optionalEntity()
                .orElseThrow(() -> new NoSuchElementException("Entity is not loaded: " + uuid));
    }

    @Override
    public String toString() {
        return "EntityHandle[" + uuid + "]";
    }
}
