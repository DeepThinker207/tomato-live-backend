package com.deepesh.tomatolive;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc
@SpringBootTest(properties = "app.dispatch.worker-enabled=false")
class TomatoLiveBackendApplicationTests {

	@Test
	void publicDocsAndHealth(@org.springframework.beans.factory.annotation.Autowired
			org.springframework.test.web.servlet.MockMvc mvc) throws Exception {
		mvc.perform(get("/docs")).andExpect(status().is3xxRedirection());
		mvc.perform(get("/swagger-ui/index.html")).andExpect(status().isOk());
		mvc.perform(get("/v3/api-docs")).andExpect(status().isOk())
				.andExpect(jsonPath("$.components.securitySchemes.bearer.scheme").value("bearer"))
				.andExpect(jsonPath("$.paths['/api/orders'].post.security").isArray());
		mvc.perform(get("/actuator/health")).andExpect(status().isOk())
				.andExpect(jsonPath("$.components").doesNotExist());
	}

	@Test
	void contextLoads() {
	}

}
