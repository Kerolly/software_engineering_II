package com.ttvz.kodeling;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;

@SpringBootTest(properties = {"ADMIN_BOOTSTRAP_EMAILS=admin@example.test", "ADMIN_BOOTSTRAP_PASSWORD="})
class KodelingApplicationTests {

    @Test
    void excludesAdminBootstrapEvenWithConfiguredEmails(@Autowired ApplicationContext context) {
        assertThat(context.containsBean("adminBootstrapService")).isFalse();
    }

}
