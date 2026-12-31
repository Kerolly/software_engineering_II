package com.ttvz.kodeling.openapi;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.support.PropertiesLoaderUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

/** Production runs without the local profile, so with the values of application.properties. */
@SpringBootTest(properties = {
    "FIREBASE_PROJECT_ID=demo-kodeling",
    "springdoc.api-docs.enabled=false",
    "springdoc.swagger-ui.enabled=false"
})
class ApiDocsInProductionTest {

    @Test
    void areOffByDefault() throws Exception {
        var defaults = PropertiesLoaderUtils.loadProperties(new ClassPathResource("application.properties"));
        assertThat(defaults).containsEntry("springdoc.api-docs.enabled", "false")
            .containsEntry("springdoc.swagger-ui.enabled", "false");
    }

    @Test
    void areNotReachable(@Autowired WebApplicationContext context) throws Exception {
        MockMvc mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        for (String path : new String[]{"/v3/api-docs", "/v3/api-docs.yaml", "/v3/api-docs/swagger-config",
            "/swagger-ui.html", "/swagger-ui/index.html"}) {
            mvc.perform(get(path)).andExpect(status().isUnauthorized());
        }
        mvc.perform(get("/healthz")).andExpect(status().isOk());
    }
}
