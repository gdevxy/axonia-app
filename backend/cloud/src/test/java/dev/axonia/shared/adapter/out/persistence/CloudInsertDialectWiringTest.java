package dev.axonia.shared.adapter.out.persistence;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.data.jdbc.core.convert.DataAccessStrategy;
import org.springframework.data.jdbc.core.dialect.JdbcDialect;
import org.springframework.test.context.ActiveProfiles;

import dev.axonia.JdbcTestSupport;

import static org.assertj.core.api.Assertions.assertThat;

/** Every Cloud context inserts through {@link KeyReturningPostgresDialect}, not the dialect Spring Boot resolves. */
class CloudInsertDialectWiringTest {

    @Nested
    class AJdbcSlice extends JdbcTestSupport {

        @Autowired
        private ApplicationContext context;

        @Test
        void insertsThroughTheKeyReturningDialect() {

            // when
            var actual = context.getBean(DataAccessStrategy.class).getDialect();

            // then
            assertThat(context.getBeansOfType(JdbcDialect.class)).hasSize(1);
            assertThat(actual).isInstanceOf(KeyReturningPostgresDialect.class);
        }
    }

    @Nested
    @SpringBootTest
    @ActiveProfiles("DEV")
    class TheApplication {

        @Autowired
        private ApplicationContext context;

        @Test
        void insertsThroughTheKeyReturningDialect() {

            // when
            var actual = context.getBean(DataAccessStrategy.class).getDialect();

            // then
            assertThat(context.getBeansOfType(JdbcDialect.class)).hasSize(1);
            assertThat(actual).isInstanceOf(KeyReturningPostgresDialect.class);
        }
    }
}
