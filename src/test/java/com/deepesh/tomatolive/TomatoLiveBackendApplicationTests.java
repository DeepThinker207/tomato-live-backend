package com.deepesh.tomatolive;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest(properties = "app.dispatch.worker-enabled=false")
class TomatoLiveBackendApplicationTests {

	@Test
	void contextLoads() {
	}

}
