package com.socialhub.notification;

import static org.assertj.core.api.Assertions.assertThat;

import com.socialhub.platform.common.web.CorrelationIdFilter;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;

@SpringBootTest(properties = {
    "spring.datasource.url=jdbc:h2:mem:notification_test;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DB_CLOSE_ON_EXIT=FALSE",
    "spring.datasource.driver-class-name=org.h2.Driver",
    "spring.datasource.username=sa",
    "spring.datasource.password=",
    "spring.jpa.hibernate.ddl-auto=none",
    "spring.flyway.enabled=false"
})
class NotificationServiceApplicationTests {

    @Autowired
    private ApplicationContext context;

    @Test
    void contextLoadsWithCorrelationFilter() {
        assertThat(context.getBean(CorrelationIdFilter.class)).isNotNull();
    }
}
