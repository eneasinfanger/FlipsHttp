# FlipsHttp

A Java library plugin: one shared HTTP server on the JDK's `com.sun.net.httpserver` with virtual threads. Other plugins register routes through `HttpService` (Bukkit `ServicesManager`, `provided` scope, `depend: [FlipsHttp]`). `src/main/resources/README.md` is the user-facing doc and is copied to the data folder on every start. It includes the reverse proxy guide, so keep it in sync with behaviour changes. Resource filtering is on: no `${...}` or paired `@` in it.

## Structure

- `api` types (package `ch.eneas.flips.http`) may only use JDK and Bukkit types. Plugins shade their own FlipsLoader, so never expose its types.
- `WebServer` and everything else in `internal` except `HttpServerService` are free of Paper (`HttpConfig` only reads a `ConfigurationSection`), so they are tested without a server. `WebServerTest` starts a real server on a random port.
- The security limits live in `WebServer.process`/`route`: rate limit first, then the concurrency permit, then routing, then the bounded body read.
- The JDK server's timeouts and connection limit are JVM-wide system properties, read once. Don't expect a config change to apply on a reload.

## Gotchas

- Handlers run on virtual threads, not the main thread.
- `X-Forwarded-For` is only believed from `trusted-proxies`, read from right to left. Keep that logic in `ClientIps`.
