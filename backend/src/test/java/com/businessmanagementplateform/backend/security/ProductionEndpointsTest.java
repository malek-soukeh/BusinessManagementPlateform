package com.businessmanagementplateform.backend.security;

import com.businessmanagementplateform.backend.service.AuditService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.matchesPattern;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * The routes of the production setup (D53), through the real security filters. The audit trail is replaced by a
 * mock: nothing is written in the database.
 */
@SpringBootTest
@AutoConfigureMockMvc
class ProductionEndpointsTest {

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private AuditService auditService;

    @Test
    void theHealthIsOpenWithoutLoginAndShowsNoDetail() throws Exception {
        mvc.perform(get("/actuator/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"))
                .andExpect(jsonPath("$.components").doesNotExist());
    }

    @Test
    void theSixthLoginAfterFiveFailuresIsRefusedForAWhile() throws Exception {
        String body = "{\"email\":\"nobody-d53@test.tn\",\"password\":\"Wrong@123\"}";
        for (int i = 0; i < 5; i++) {
            mvc.perform(post("/api/auth/login").header("X-Real-IP", "203.0.113.53")
                            .contentType(MediaType.APPLICATION_JSON).content(body))
                    .andExpect(status().isUnauthorized());
        }

        mvc.perform(post("/api/auth/login").header("X-Real-IP", "203.0.113.53")
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().string("Retry-After", matchesPattern("89\\d|900")))
                .andExpect(jsonPath("$.code").value("TOO_MANY_LOGIN_ATTEMPTS"));
        // The same e-mail from another place is not blocked.
        mvc.perform(post("/api/auth/login").header("X-Real-IP", "198.51.100.7")
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isUnauthorized());
    }
}
