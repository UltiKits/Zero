---
title: "Configuration"
description: "Design a typed config, validate it, add converters and reload it without losing comments."
---

Declare the paths, defaults and constraints for one YAML file on a `ConfigModel`.
The binder validates the complete set of entries before it updates the fields or adds missing
keys to the file. This guide adds a shop limit, a list of worlds and a custom money converter.

## 1. The smallest configuration

```java
import com.ultikits.zero.kernel.config.ConfigFile;
import com.ultikits.zero.kernel.config.ConfigModel;
import com.ultikits.zero.kernel.config.Entry;
import com.ultikits.zero.kernel.config.Range;

@ConfigFile("config.yml")
public final class ShopConfig extends ConfigModel {

    @Entry(path = "shop.enabled", comment = "Enable the shop.")
    private boolean enabled = true;

    @Entry(path = "shop.max-items", comment = "Maximum items in one purchase.")
    @Range(min = 1, max = 64)
    private int maxItems = 16;
}
```

On first start the binder creates `plugins/UltiShop/config.yml`:

```yaml
shop:
  # Enable the shop.
  enabled: true
  # Maximum items in one purchase.
  max-items: 16
```

Initializers supply values for a new file. Annotations supply paths, comments and constraints.
Use one owner for this file and let Zero manage its contents.

Extend `ConfigModel` and mark the class with `@ConfigFile`. Keep `@Component` off this class.
Use an ordinary concrete class with a no-argument constructor for simple defaults.

- For constructor injection, place it under the default scan prefix of `ZeroPlugin`, add a
  scan prefix, or register `builder.config(ShopConfig.class)` before enabling.
- For an occasional lookup without injection, call `zero.config(ShopConfig.class)` on the
  global thread. Zero binds an undeclared model on the first call and includes it in future
  reloads. A later lookup returns the same model.

## 2. How binding works

For each binding, Zero performs the following steps.

1. Flatten the YAML mapping into dotted paths.
2. Read every `@Entry` field in the class hierarchy.
3. Convert each present value to the field type and run the constraints.
4. Collect conversion and constraint errors by field.
5. After successful validation, add missing keys with their comments and install the values.
6. Attach the reload and save actions and run `onBound()` on the first bind.

Two consequences are worth remembering:

- **A failed validation changes nothing.** The fields keep their previous values, and the exception
  carries one diagnostic per path.
- **Missing keys use the current field value.** A fresh model starts with its initializer.
  During a reload the field may already hold an operator edit, so deleting a key and reloading
  can write that edit back. Set the desired value explicitly to reset it.

Existing comments, unknown keys and key order are preserved. The binder only replaces values and
appends missing entries; it does not rewrite the file from a map.

## 3. Fields, paths and nesting

`path` is a dotted YAML path. An empty path falls back to the Java field name.

```java
@Entry(path = "shop.limits.max-items")
private int maxItems = 16;
```

Both nested YAML and flat dotted keys are accepted:

```yaml
shop:
  limits:
    max-items: 16
```

```yaml
shop.limits.max-items: 16
```

One path may not be declared both ways in the same document; that is a duplicate-key error. Two
fields may not bind the same path either. Path segments accept letters, digits, `_` and `-`.

Fields are usually `private`. The binder accesses fields directly. Use writable instance fields and avoid
static fields, which fail binding. Add getters for your own code when a field is read from another class.

## 4. Supported field types

| Kind | Types | YAML text example |
| --- | --- | --- |
| Text | `String` | `A shop` |
| Booleans | `boolean`, `Boolean` | `true` |
| Numbers | `int`, `long`, `double`, `float` and wrappers | `64` |
| Enum | any enum | `DIAMOND` |
| UUID | `UUID` | `6c1e…` |
| Duration | `Duration` | `30s`, `5m`, `2h`, `3d`, `100ms` |
| Bukkit | `Material`, `NamespacedKey`, `World` | `DIAMOND`, `ultishop:shop`, `world` |
| Collections | `List<T>`, `Set<T>` of the scalar types above | a YAML list |

A `List`/`Set` is converted element by element with the same rules and returned as an immutable
copy. `Map` fields are not supported; model fixed keys as fields instead.

The `World` conversion looks the world up at binding time. On a server where the world is not loaded
yet, that field fails validation; bind a string and resolve the world later if the config must load
before worlds do.

## 5. Constraints

| Annotation | Applies to | Meaning |
| --- | --- | --- |
| `@Range(min, max)` | numeric fields | Inclusive bounds |
| `@Size(min, max)` | `String`, `List`, `Set` | Inclusive length/size |
| `@NotEmpty` | `String`, `List`, `Set` | Rejects empty |
| `@Pattern("regex")` | `String` | Full-string match |

Constraints run on the converted value. A failure is reported with `<file>:<path>` and the reason,
together with every other failure:

```text
2 declaration error(s):
ZERO-2102 plugins/UltiShop/config.yml:shop.max-items: expected 1..64, got 128
ZERO-2102 plugins/UltiShop/config.yml:shop.name: must not be empty
```

Use a converter to validate a compound value before installation. The hooks `onBound()` and
`onReload()` run after the values are installed, so a hook cannot veto a field update.

## 6. Lists and sets

```java
@Entry(path = "shop.blocked-worlds")
private List<String> blockedWorlds = List.of("creative");

@Entry(path = "shop.vip-permissions")
private Set<String> vipPermissions = Set.of("shop.vip");
```

```yaml
shop:
  blocked-worlds:
    - creative
  vip-permissions:
    - shop.vip
    - shop.staff
```

Use a `Set` to remove duplicates while preserving the YAML order. The binder returns an
unmodifiable collection. Do not mutate the returned collection in place: replace the whole value or keep your
own working copy.

## 7. Custom types with `ConfigConverter`

A converter maps one YAML scalar to one Java value. Assume your plugin defines a `Money`
type with `parse`, `of` and a decimal `toString()`. Register the converter in `configure` or on
the manual builder before `enable()`.

```java
builder.converter(Money.class, new ConfigConverter<Money>() {
    @Override
    public Money read(Object raw) {
        return Money.parse(String.valueOf(raw));
    }

    @Override
    public Object write(Money value) {
        return value.toString();
    }
});
```

```java
@Entry(path = "shop.starting-balance")
private Money startingBalance = Money.of(100);
```

```yaml
shop:
  starting-balance: "100.00"
```

The converter is used for a scalar field and for each element of `List<Money>`/`Set<Money>`. Return a string, boolean, number or collection of these from `write`. Reject invalid input
with `IllegalArgumentException` in `read`. Returning `null` also fails validation.

Converters also apply when a missing key is appended, so a custom type round-trips from the first
start. Registering a second converter for one type throws `IllegalArgumentException` immediately.

## 8. Reading config in components

The bound model is registered as a bean, so a component can inject it by type:

```java
@Component
public final class ShopService {
    private final ShopConfig config;

    public ShopService(ShopConfig config) {
        this.config = config;
    }
}
```

Code without a component can use `zero.config(ShopConfig.class)`. Prefer injection: it makes the
dependency explicit and fails activation if the config is missing.

## 9. Reload and save

`ConfigModel` exposes three operations:

| Operation | What it does |
| --- | --- |
| `reload()` | Re-reads the file, validates, swaps the fields on success; keeps the previous snapshot on failure |
| `save()` | Validates the current field values, replaces values in place (comments and unknown keys survive), appends missing keys |
| `onReload()` | Hook called after a successful reload; override to invalidate caches derived from the model |

`zero.reload()` reloads the message catalog and every bound configuration in one call and returns a
`ReloadReport`:

```java
ReloadReport report = zero.reload();
if (!report.successful()) {
    report.failures().forEach(failure -> sender.sendMessage(failure.format()));
}
```

The report counts successfully reloaded models and the currently loaded message entries.
`failures()` includes config and key-bound schedule failures. Check the log separately for
catalog warnings. Validation failures keep the old values. If `onReload()` throws, the new
values remain installed and Zero reports a failure for that model.

`onBound()` runs once when the model is first bound. Use it for derived values that do not depend on
other components; use `onReload()` for caches that must be rebuilt after a reload.

## 10. Multiple files

A plugin may declare several `@ConfigFile` classes. They bind independently and reload together:

```java
@ConfigFile("shop.yml")
public final class ShopConfig extends ConfigModel { ... }

@ConfigFile("messages.yml")
public final class MessageConfig extends ConfigModel { ... }
```

Keep one concern per file. A single large model is harder to reload, harder to review and more likely
to collide on a path.

## 11. Common mistakes

| Symptom | Cause | Fix |
| --- | --- | --- |
| `ZERO-2102` on start | A value failed a constraint or could not be converted | Read the `file:path` in the diagnostic |
| `ZERO-2101` duplicate key | The same path is declared nested and flat, or by two fields | Keep one spelling |
| Config file not created | The class was not scanned, or it is not a `@ConfigFile` | Check the package and the annotation |
| Missing required config dependency | No registration before injection | Declare the model with `builder.config(...)` or scan it |
| Deleted key comes back with the previous value | Reload reused the current model | Write the desired value explicitly |
| Reload changes nothing | The command called `reload()` on the wrong model, or validation failed | Check the `ReloadReport` |
| Comment lost | The value was rewritten by an external tool | The binder preserves comments it wrote; external rewrites are out of scope |

## 12. How to verify it

1. Delete a key and restart: the key and its comment come back with the default.
2. Set an invalid value: activation fails, the message names the path, and no field changed.
3. Run the reload command: values change without a restart; a bad value keeps the old snapshot.
4. Change a list and confirm the order is preserved.
5. Add an unknown key: it survives a save/reload.
6. Remove the model from scanning and explicit declarations. A component requiring it should
   fail activation. Without that dependency, check that the first `zero.config(...)` binds it.

For a unit test, call the service with a hand-built model instead of the binder; the binder's own
tests cover YAML edge cases. If you need an integration test, load the plugin under MockBukkit with a
temporary data folder and assert the generated YAML.

## 13. Next

- [Messages](./messages.md) — the catalog is reloaded by the same `zero.reload()`.
- [Data](./data.md) — when a setting is runtime state rather than configuration.
- [Configuration API reference](../../api-reference/configuration.mdx) — every annotation and method.
