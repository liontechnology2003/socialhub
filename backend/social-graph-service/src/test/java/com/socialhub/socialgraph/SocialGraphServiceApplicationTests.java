package com.socialhub.socialgraph;

import static org.assertj.core.api.Assertions.assertThat;

import com.socialhub.platform.common.web.CorrelationIdFilter;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;

@SpringBootTest(properties = {
    "spring.datasource.url=jdbc:h2:mem:socialgraph_test;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DB_CLOSE_ON_EXIT=FALSE",
    "spring.datasource.driver-class-name=org.h2.Driver",
    "spring.datasource.username=sa",
    "spring.datasource.password=",
    "spring.jpa.hibernate.ddl-auto=create-drop",
    "spring.flyway.enabled=false",
    "socialhub.outbox.enabled=true",
    "socialhub.outbox.publisher-enabled=false",
    "spring.rabbitmq.listener.simple.auto-startup=false"
})
class SocialGraphServiceApplicationTests {

    @Autowired
    private ApplicationContext context;

    @Test
    void contextLoadsWithCorrelationFilter() {
        assertThat(context.getBean(CorrelationIdFilter.class)).isNotNull();
    }
}
