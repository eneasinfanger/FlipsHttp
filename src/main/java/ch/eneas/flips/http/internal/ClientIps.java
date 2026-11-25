package ch.eneas.flips.http.internal;

import com.google.common.net.InetAddresses;
import lombok.experimental.UtilityClass;

import java.net.InetAddress;
import java.util.Arrays;
import java.util.List;
import java.util.Set;

@UtilityClass
class ClientIps {
    /**
     * Finds the client IP. {@code X-Forwarded-For} is only read if the connection comes from a trusted proxy, and
     * then from right to left up to the first address that is not a trusted proxy.
     *
     * @param trusted the normalized addresses of the trusted proxies
     */
    static String resolve(InetAddress remote, List<String> forwardedFor, Set<String> trusted) {
        String remoteIp = InetAddresses.toAddrString(remote);
        if (!trusted.contains(remoteIp)) {
            return remoteIp;
        }
        List<String> entries = forwardedFor.stream().flatMap(h -> Arrays.stream(h.split(","))).toList();
        for (int i = entries.size() - 1; i >= 0; i--) {
            String entry = entries.get(i).trim();
            if (!InetAddresses.isInetAddress(entry)) {
                return remoteIp;
            }
            String ip = InetAddresses.toAddrString(InetAddresses.forString(entry));
            if (!trusted.contains(ip)) {
                return ip;
            }
        }
        return remoteIp;
    }
}
