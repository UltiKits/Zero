---
title: "Next steps"
description: "Where to read next, depending on whether you are writing a plugin or working on Zero itself."
---

After `/hello Alex` prints the greeting from [your first plugin](./first-plugin.md),
try one change at a time. If the command is missing, start with [Troubleshooting](./troubleshooting.md).

## Extend HelloZero

| Change | Check the result | Guide |
| --- | --- | --- |
| Add `suggest = "players"` to the name argument | Tab completion offers matching online players. A typed string still accepts offline names. | [Commands](../guides/commands.md) |
| Add a second catalog to the server's `messages/` directory | Players with different client locales receive the same key in different languages. | [Messages](../guides/messages.md) |
| Store a setting in a validated model | Invalid input reports the field path and leaves the previous values in place. | [Configuration](../guides/configuration.md) |
| Send a delayed greeting on join | Check the player is still online when the scheduled action runs. | [Scheduling](../guides/scheduling.md) |
| Save preferences and reopen them | Stop and restart the server, then read the stored row. | [Data](../guides/data.md) |

## Try a complete feature

- [Zero Plain](../cookbook/plain-plugin-sample.md) keeps an ordinary `JavaPlugin`, declares a
  command and configuration explicitly and closes Zero on disable.
- [Zero Demo](../cookbook/sample-plugin.md) combines saved homes with a menu, item
  persistence, a paginated shop and a console smoke check. Try [Items](../guides/items.md)
  alongside [Menus and dialogs](../guides/menus-and-dialogs.md).
- [Signals](../guides/signals.md) shows how to derive and observe values. [Selection](../guides/selection.md)
  explains the difference between live server queries and snapshots.

## Prepare to ship

Review [class loading](../core-concepts/platform-and-access-modes.md) and
[thread requirements](../core-concepts/runtime-and-threading.md). Test a cold start with only the
files you intend to distribute. Check a normal shutdown, then restart with the previous data files
and confirm the expected state survives.

For an existing codebase, read [Incremental adoption](./progressive-adoption.md) or
[Migrating from UltiTools](../guides/migration-from-ultitools.md). To contribute a change to Zero itself,
start with [Development](../../development/index.md) and [Contributing](../../development/contributing.md).
