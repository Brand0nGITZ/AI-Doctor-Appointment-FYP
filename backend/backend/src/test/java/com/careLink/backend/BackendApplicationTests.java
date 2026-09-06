package com.careLink.backend;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

@SpringBootTest(properties = {"google.ai.api-key=test-key", "spring.flyway.enabled=false",
		"spring.jpa.hibernate.ddl-auto=create-drop"})
@ActiveProfiles("prototype")
class BackendApplicationTests {

	@Test
	void contextLoads() {
	}

}
