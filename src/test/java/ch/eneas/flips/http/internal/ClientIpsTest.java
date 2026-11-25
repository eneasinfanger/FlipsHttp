package ch.eneas.flips.http.internal;

import com.google.common.net.InetAddresses;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class ClientIpsTest {
    private static final Set<String> TRUSTED = Set.of("127.0.0.1", "::1");

    private static String resolve(String remote, String... forwardedFor) {
        return ClientIps.resolve(InetAddresses.forString(remote), List.of(forwardedFor), TRUSTED);
    }

    @Test
    void resolve_whenUntrustedRemote_thenIgnoresHeader() {
        // arrange, act
        String ip = resolve("203.0.113.5", "1.2.3.4");
        // assert
        assertThat(ip).isEqualTo("203.0.113.5");
    }

    @Test
    void resolve_whenTrustedRemote_thenUsesForwardedAddress() {
        // arrange, act
        String ip = resolve("127.0.0.1", "198.51.100.7");
        // assert
        assertThat(ip).isEqualTo("198.51.100.7");
    }

    @Test
    void resolve_whenClientSpoofsHeader_thenUsesRightmostUntrusted() {
        // arrange, act
        String ip = resolve("127.0.0.1", "6.6.6.6, 198.51.100.7");
        // assert
        assertThat(ip).isEqualTo("198.51.100.7");
    }

    @Test
    void resolve_whenGarbageOrMissingHeader_thenUsesRemote() {
        // arrange, act
        String garbage = resolve("127.0.0.1", "not-an-ip");
        String missing = resolve("127.0.0.1");
        // assert
        assertThat(garbage).isEqualTo("127.0.0.1");
        assertThat(missing).isEqualTo("127.0.0.1");
    }
}
