package dev.devpath.platform;

import static org.assertj.core.api.Assertions.assertThat;

import dev.devpath.platform.web.RequestIdFilter;
import jakarta.servlet.ServletException;
import java.io.IOException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.slf4j.MDC;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

class RequestIdFilterTest {

    private final RequestIdFilter filter = new RequestIdFilter();

    private String idFor(String incoming) throws ServletException, IOException {
        var request = new MockHttpServletRequest();
        if (incoming != null) {
            request.addHeader(RequestIdFilter.HEADER, incoming);
        }
        var response = new MockHttpServletResponse();
        filter.doFilter(request, response, new MockFilterChain());
        return response.getHeader(RequestIdFilter.HEADER);
    }

    @Test
    void keepsAWellFormedIncomingId() throws Exception {
        assertThat(idFor("abc-12345678")).isEqualTo("abc-12345678");
        assertThat(MDC.get("requestId")).isNull();
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "short", "has spaces in it", "line\nbreak-injection", "<script>alert(1)</script>"})
    void replacesMalformedIds(String incoming) throws Exception {
        assertThat(idFor(incoming)).isNotEqualTo(incoming).hasSize(36);
    }

    @Test
    void replacesHugeIdsAndGeneratesMissingOnes() throws Exception {
        assertThat(idFor("a".repeat(10_000))).hasSize(36);
        assertThat(idFor(null)).hasSize(36).isNotEqualTo(idFor(null));
    }
}
