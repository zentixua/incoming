# Security policy

Security fixes target the latest published Incoming release for Minecraft
1.21.1 / NeoForge. Reproduce a suspected issue on that release when possible.

Do not post exploit instructions, credentials or private logs in a public issue.
Use GitHub's **Report a vulnerability** button on the repository's
[Security page](https://github.com/zentixua/incoming/security) if it is available.
Private vulnerability reporting is not currently enabled. Until it is enabled,
open an [issue](https://github.com/zentixua/incoming/issues/new) titled
**Security contact request**, without technical or sensitive details, so the
maintainer can arrange a private channel before you share the report.

In the private report, include affected versions, reproduction steps, impact and
any workaround. No response time is guaranteed.

## Network, files and data

Incoming opens no network connection of its own: no telemetry, update check or
download. The client and the server exchange the mod's data only over the game's
own connection. Incoming itself writes only:

- its settings, `config/incoming-client.toml` and `config/incoming-server.toml`
  (or the world's own copy in its `serverconfig` folder);
- strikes, ruins and power outages, saved with the world;
- with LOD Server Support installed, the map terrain received from a server, in
  `incoming/lss-terrain/` in the game folder, in a folder named after the
  server's address. It is written every two minutes while terrain arrives and on
  leaving the server, never leaves the computer and can be deleted.

When a world from the old Airstrike mod is opened, its `data/airstrike_*.dat`
files are renamed to `incoming_*.dat`.
