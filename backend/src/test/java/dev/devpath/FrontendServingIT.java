package dev.devpath;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.forwardedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

@IntegrationTest
class FrontendServingIT {

    @Autowired
    MockMvc mvc;

    @Autowired
    @Qualifier("requestMappingHandlerMapping")
    RequestMappingHandlerMapping mappings;

    @Test
    void rootServesTheApp() throws Exception {
        mvc.perform(get("/")).andExpect(status().isOk()).andExpect(forwardedUrl("index.html"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"/index.html", "/projects", "/a/deep/client/route", "/apiary"})
    void pageAddressesGetTheShell(String path) throws Exception {
        mvc.perform(get(path))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("test shell")));
    }

    @Test
    void assetsAreServedAndMissingOnesAreNotFound() throws Exception {
        mvc.perform(get("/assets/app.js")).andExpect(status().isOk());
        mvc.perform(get("/assets/missing.js")).andExpect(status().isNotFound());
    }

    @ParameterizedTest
    @ValueSource(strings = {"/projects", "/", "/assets/app.js"})
    void writesOutsideTheApiStayDenied(String path) throws Exception {
        mvc.perform(post(path))
                .andExpect(status().is4xxClientError())
                .andExpect(status().is(org.hamcrest.Matchers.oneOf(401, 403)));
    }

    /** Public frontend access relies on this: a controller elsewhere would be reachable without signing in. */
    @Test
    void everyControllerIsUnderAReservedPrefix() {
        mappings.getHandlerMethods()
                .keySet()
                .forEach(mapping -> assertThat(mapping.getPatternValues())
                        .allMatch(pattern -> pattern.startsWith("/api/")
                                || pattern.startsWith("${server.error.path")
                                || pattern.equals("/error")
                                || pattern.startsWith("/v3/")));
    }
}
