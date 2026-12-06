package dev.devpath.identity;

import static org.assertj.core.api.Assertions.assertThat;

import dev.devpath.identity.session.DeviceLabel;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class DeviceLabelTest {

    @ParameterizedTest
    @CsvSource(
            delimiter = '|',
            value = {
                "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/130.0 Safari/537.36|Chrome on Windows",
                "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 Chrome/130.0 Safari/537.36 Edg/130.0|Edge on Windows",
                "Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:130.0) Gecko/20100101 Firefox/130.0|Firefox on Windows",
                "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/605.1.15 Version/17.0 Safari/605.1.15|Safari on macOS",
                "Mozilla/5.0 (iPhone; CPU iPhone OS 17_0 like Mac OS X) AppleWebKit/605.1.15 Version/17.0 Mobile Safari/604.1|Safari on iOS",
                "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 Chrome/130.0 Mobile Safari/537.36|Chrome on Android",
                "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 Chrome/130.0 Safari/537.36 OPR/115.0|Opera on Linux",
            })
    void recognisesCommonBrowsers(String userAgent, String expected) {
        assertThat(DeviceLabel.from(userAgent)).isEqualTo(expected);
    }

    @Test
    void unknownOrMissingHeadersGetAGenericLabel() {
        assertThat(DeviceLabel.from(null)).isEqualTo("Unknown device");
        assertThat(DeviceLabel.from("   ")).isEqualTo("Unknown device");
        assertThat(DeviceLabel.from("curl/8.0")).isEqualTo("Unknown device");
    }

    @Test
    void hugeHeadersAreCutBeforeStoring() {
        assertThat(DeviceLabel.truncate("x".repeat(5000))).hasSize(DeviceLabel.MAX_USER_AGENT_LENGTH);
        assertThat(DeviceLabel.truncate(null)).isNull();
    }
}
