package com.bprr.lms;

import com.bprr.lms.support.IntegrationTest;
import com.bprr.lms.support.TestJwt;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;
import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@IntegrationTest
class SmokeIT {
    @Autowired MockMvc mvc;

    @Test
    void meRequiresAuthenticationAndProvisionsUser() throws Exception {
        mvc.perform(get("/api/v1/me")).andExpect(status().isUnauthorized());
        String sub = UUID.randomUUID().toString();
        String token = TestJwt.token(sub, sub + "@example.com", "Smoke User", List.of(), false);
        mvc.perform(get("/api/v1/me").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.displayName").value("Smoke User"))
                .andExpect(jsonPath("$.roles[0]").value("LEARNER"))
                .andExpect(header().exists("X-Correlation-Id"));
    }
}
