package ch.eneas.flips.http.internal;

import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class HttpConfigTest {
    @Test
    void from_whenEmpty_thenUsesSafeDefaults() {
        // arrange
        YamlConfiguration yaml = new YamlConfiguration();
        // act
        HttpConfig config = HttpConfig.from(yaml);
        // assert
        assertThat(config.bindAddress()).isEqualTo("127.0.0.1");
        assertThat(config.isLoopback()).isTrue();
        assertThat(config.port()).isEqualTo(8080);
    }

    @Test
    void from_whenTrustedProxies_thenNormalizesAddresses() throws Exception {
        // arrange
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.loadFromString("trusted-proxies: ['0:0:0:0:0:0:0:1', 10.0.0.1]");
        // act
        HttpConfig config = HttpConfig.from(yaml);
        // assert
        assertThat(config.trustedProxies()).containsExactlyInAnyOrder("::1", "10.0.0.1");
    }

    @Test
    void from_whenInvalidValues_thenThrows() throws Exception {
        // arrange
        YamlConfiguration hostname = new YamlConfiguration();
        hostname.loadFromString("bind-address: example.com");
        YamlConfiguration port = new YamlConfiguration();
        port.loadFromString("port: 70000");
        YamlConfiguration proxy = new YamlConfiguration();
        proxy.loadFromString("trusted-proxies: [nope]");
        // act, assert
        assertThatThrownBy(() -> HttpConfig.from(hostname)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> HttpConfig.from(port)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> HttpConfig.from(proxy)).isInstanceOf(IllegalArgumentException.class);
    }
}
