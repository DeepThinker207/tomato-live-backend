package com.deepesh.tomatolive.evaluation;

import com.deepesh.tomatolive.common.enums.Role;
import com.deepesh.tomatolive.security.ActorTokenService;
import com.deepesh.tomatolive.support.PostgresIntegrationTest;
import com.deepesh.tomatolive.support.TestFixtures;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = "app.eval.enabled=false")
class EvalDisabledIntegrationTest extends PostgresIntegrationTest {

    private static final String REQUEST_BODY = """
            {
              "riders": 2,
              "restaurants": 1,
              "customers": 1,
              "near": {"lat": 26.85, "lng": 80.95},
              "rider_capacity": 2
            }
            """;

    @Autowired
    private ActorTokenService actorTokenService;

    @Test
    void rejectsEvalActorCreationWhenDisabled() throws Exception {
        long evalUsersBefore = userRepository.findAll().stream()
                .filter(user -> user.getEmail().startsWith("eval-"))
                .count();

        mockMvc.perform(post("/api/eval/actors")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(REQUEST_BODY))
                .andExpect(status().isUnauthorized());

        var customer = track(TestFixtures.createUser(userRepository, passwordEncoder, Role.CUSTOMER));
        String token = actorTokenService.issueForUser(customer.getId());

        mockMvc.perform(post("/api/eval/actors")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(REQUEST_BODY))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("EVAL_DISABLED"));

        assertThat(userRepository.findAll().stream()
                .filter(user -> user.getEmail().startsWith("eval-"))
                .count()).isEqualTo(evalUsersBefore);
    }
}
