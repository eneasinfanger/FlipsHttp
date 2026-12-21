# FlipsHttp

A small, shared HTTP server for plugins, built on the JDK's `com.sun.net.httpserver`. It uses virtual threads and no
extra libraries, so it needs very little memory and CPU. Plugins register routes, FlipsHttp does the rest: limits,
timeouts, rate limiting and safe defaults.

This file is copied to the plugin folder on every start. Edit `config.yml`, not this file.

## Using it from a plugin

Add FlipsHttp with `provided` scope (available through [JitPack](https://jitpack.io/#eneasinfanger/FlipsHttp)),
declare `depend: [FlipsHttp]` in your `plugin.yml` and get the service from Bukkit's `ServicesManager`:

```xml
<repositories>
    <repository>
        <id>jitpack.io</id>
        <url>https://jitpack.io</url>
    </repository>
</repositories>

<dependency>
    <groupId>com.github.eneasinfanger</groupId>
    <artifactId>FlipsHttp</artifactId>
    <version>${flipshttp.version}</version>
    <scope>provided</scope>
</dependency>
```

```java
HttpService http = Bukkit.getServicesManager().load(HttpService.class);

http.get(this, "/hello/{name}", request -> {
    String name = request.pathParam("name").orElseThrow();
    return HttpResponse.html("<h1>Hello " + escape(name) + "</h1>");
});

http.post(this, "/api/echo", request -> HttpResponse.json(request.bodyAsString()));
```

(With FlipsLoader you can also inject `HttpService` directly.)

- Routes are removed automatically when your plugin is disabled.
- Path segments are literals, `{name}` parameters, or a trailing `*` for the rest of the path (`request.pathParam("*")`).
  Literals win over parameters.
- Handlers run on virtual threads, **not on the main thread**. Use the Bukkit scheduler to touch the world or players.
- Exceptions become a generic `500`, the details only go to the server log.
- Escape everything you put into HTML. FlipsHttp does not do it for you.
- Path parameters are percent-decoded and may contain a `/`. Never use them as file paths without checking.
- Do not trust `request.header(...)` or the body. `request.clientIp()` is safe to use, see `trusted-proxies` below.

## Configuration

See `config.yml`. The defaults are safe for a setup with a reverse proxy on the same machine.

| Key | Meaning |
|---|---|
| `bind-address` | IP address to listen on. Keep `127.0.0.1` so only the reverse proxy can connect. |
| `port` | Port to listen on. |
| `max-body-bytes` | Larger request bodies get `413`. |
| `request-timeout-seconds` | Maximum time to receive a complete request (protects against slow clients). |
| `response-timeout-seconds` | Maximum time to send a response. |
| `max-connections` | Maximum number of open connections. |
| `max-concurrent-requests` | Further requests get `503` while this many are being handled. |
| `rate-limit` | Maximum requests per client IP and window, further ones get `429`. |
| `trusted-proxies` | Proxy addresses whose `X-Forwarded-For` header is believed. |

The timeouts and the connection limit are JVM-wide settings of the JDK server. They are read once, when the first JDK
HTTP server of the process starts, so another plugin that starts one earlier wins.

Every response gets `X-Content-Type-Options: nosniff`, `X-Frame-Options: DENY` and `Referrer-Policy: no-referrer`
unless the handler sets them itself. Add a `Content-Security-Policy` in your handler or in the reverse proxy.

## Reverse proxy

FlipsHttp speaks plain HTTP. For the internet put a reverse proxy in front. It terminates TLS (HTTPS), serves static
files efficiently and absorbs bad clients before they reach Minecraft's JVM. The plugin keeps listening on
`127.0.0.1:8080`, the proxy listens on 80 and 443.

You need a domain name pointing to your server (an `A` record, and `AAAA` for IPv6). Open ports 80 and 443 in the
firewall, but **not 8080**.

### Caddy (recommended, HTTPS is automatic)

Install Caddy (see https://caddyserver.com/docs/install), then put this in `/etc/caddy/Caddyfile`:

```
example.com {
    encode zstd gzip

    # optional: static files straight from disk, no Java involved
    handle_path /static/* {
        root * /srv/www/static
        file_server
    }

    # everything else goes to FlipsHttp
    handle {
        reverse_proxy 127.0.0.1:8080
    }

    header {
        Strict-Transport-Security "max-age=31536000"
        -Server
    }

    request_body {
        max_size 1MB
    }
}
```

Apply it with `sudo systemctl reload caddy`. Caddy gets and renews the certificate on its own and sets
`X-Forwarded-For` for the upstream.

### nginx

Install nginx and certbot, then create `/etc/nginx/sites-available/flipshttp` and link it into `sites-enabled`:

```
server {
    listen 80;
    server_name example.com;
    return 301 https://$host$request_uri;
}

server {
    listen 443 ssl http2;
    server_name example.com;

    # filled in by certbot
    ssl_certificate     /etc/letsencrypt/live/example.com/fullchain.pem;
    ssl_certificate_key /etc/letsencrypt/live/example.com/privkey.pem;

    server_tokens off;
    client_max_body_size 1m;
    client_body_timeout 10s;
    client_header_timeout 10s;
    gzip on;
    gzip_types text/css application/javascript application/json;

    add_header Strict-Transport-Security "max-age=31536000" always;

    # optional: static files straight from disk, no Java involved
    location /static/ {
        alias /srv/www/static/;
        expires 1h;
    }

    # rate limiting in front of Java (also add the limit_req_zone line below to the http block)
    location / {
        limit_req zone=flipshttp burst=20 nodelay;

        proxy_pass http://127.0.0.1:8080;
        proxy_set_header Host $host;
        proxy_set_header X-Forwarded-For $remote_addr;
        proxy_set_header X-Forwarded-Proto $scheme;
        proxy_read_timeout 30s;
    }
}
```

Add this line to the `http { ... }` block of `/etc/nginx/nginx.conf`:

```
limit_req_zone $binary_remote_addr zone=flipshttp:10m rate=10r/s;
```

Then get the certificate and reload:

```
sudo certbot --nginx -d example.com
sudo nginx -t && sudo systemctl reload nginx
```

`X-Forwarded-For` is set to `$remote_addr` (not appended), so a client cannot fake its address.

### Check it

```
curl -i http://127.0.0.1:8080/hello/test      # directly, only works on the server itself
curl -i https://example.com/hello/test        # through the proxy
```

### Proxy on another machine

Set `bind-address` to the private address of the Minecraft machine, add the proxy's address to `trusted-proxies` and
restrict port 8080 in the firewall to the proxy's address. Never expose 8080 to the internet.

### Without a reverse proxy

Do not do this for anything public. There is no TLS, so passwords and tokens travel in the clear, and the JDK server
is not hardened against all kinds of slow or malformed requests the way a proxy is.
