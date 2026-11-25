package ch.eneas.flips.http.internal;

import com.google.common.net.InetAddresses;
import org.bukkit.configuration.ConfigurationSection;

import java.time.Duration;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

record HttpConfig(
    String bindAddress,
    int port,
    int maxBodyBytes,
    Duration requestTimeout,
    Duration responseTimeout,
    int maxConnections,
    int maxConcurrentRequests,
    int rateLimitRequests,
    Duration rateLimitWindow,
    Set<String> trustedProxies
) {
    HttpConfig {
        if (!InetAddresses.isInetAddress(bindAddress)) {
            throw new IllegalArgumentException("bind-address must be an IP address, got '" + bindAddress + "'");
        }
        require(port >= 0 && port <= 65535, "port must be between 0 and 65535");
        require(maxBodyBytes >= 0, "max-body-bytes must not be negative");
        require(isPositive(requestTimeout), "request-timeout-seconds must be positive");
        require(isPositive(responseTimeout), "response-timeout-seconds must be positive");
        require(maxConnections > 0, "max-connections must be positive");
        require(maxConcurrentRequests > 0, "max-concurrent-requests must be positive");
        require(rateLimitRequests > 0, "rate-limit.requests must be positive");
        require(isPositive(rateLimitWindow), "rate-limit.window-seconds must be positive");
        trustedProxies = Set.copyOf(trustedProxies);
    }

    static HttpConfig from(ConfigurationSection s) {
        return new HttpConfig(
            s.getString("bind-address", "127.0.0.1"),
            s.getInt("port", 8080),
            s.getInt("max-body-bytes", 1_048_576),
            Duration.ofSeconds(s.getLong("request-timeout-seconds", 10)),
            Duration.ofSeconds(s.getLong("response-timeout-seconds", 30)),
            s.getInt("max-connections", 256),
            s.getInt("max-concurrent-requests", 64),
            s.getInt("rate-limit.requests", 120),
            Duration.ofSeconds(s.getLong("rate-limit.window-seconds", 60)),
            normalizeAddresses(s.getStringList("trusted-proxies"))
        );
    }

    boolean isLoopback() {
        return InetAddresses.forString(bindAddress).isLoopbackAddress();
    }

    private static Set<String> normalizeAddresses(List<String> addresses) {
        Set<String> result = new LinkedHashSet<>();
        for (String address : addresses) {
            if (!InetAddresses.isInetAddress(address)) {
                throw new IllegalArgumentException("trusted-proxies must contain IP addresses, got '" + address + "'");
            }
            result.add(InetAddresses.toAddrString(InetAddresses.forString(address)));
        }
        return result;
    }

    private static boolean isPositive(Duration d) {
        return !d.isNegative() && !d.isZero();
    }

    private static void require(boolean condition, String message) {
        if (!condition) {
            throw new IllegalArgumentException(message);
        }
    }
}
