package com.amienigma.hub.config;

import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

import static org.assertj.core.api.Assertions.assertThat;

class DatabaseUrlEnvironmentPostProcessorTest {

    @Test
    void neonStyleUrlBecomesJdbcWithCredentialsSplitOut() {
        var p = DatabaseUrlEnvironmentPostProcessor.toJdbc(
                "postgresql://hub_owner:p%40ss%2Fw0rd@ep-cool-name-123456.us-east-1.aws.neon.tech/neondb?sslmode=require&channel_binding=require");
        assertThat(p).containsEntry("spring.datasource.url",
                "jdbc:postgresql://ep-cool-name-123456.us-east-1.aws.neon.tech/neondb?sslmode=require");
        assertThat(p).containsEntry("spring.datasource.username", "hub_owner");
        assertThat(p).containsEntry("spring.datasource.password", "p@ss/w0rd");
    }

    @Test
    void addsSslForRemoteHostsKeepsPortAndIgnoresNonPostgres() {
        assertThat(DatabaseUrlEnvironmentPostProcessor.toJdbc("postgres://u:p@db.example.com:6543/app"))
                .containsEntry("spring.datasource.url", "jdbc:postgresql://db.example.com:6543/app?sslmode=require");
        assertThat(DatabaseUrlEnvironmentPostProcessor.toJdbc("postgres://u:p@localhost:5432/hub"))
                .containsEntry("spring.datasource.url", "jdbc:postgresql://localhost:5432/hub");
        assertThat(DatabaseUrlEnvironmentPostProcessor.toJdbc("mysql://u:p@h/db")).isNull();
        assertThat(DatabaseUrlEnvironmentPostProcessor.toJdbc("not a url")).isNull();
    }

    @Test
    void prefersPooledRuntimeUrlAndKeepsFlywayOnTheDirectEndpoint() {
        var env = new MockEnvironment()
                .withProperty("DATABASE_URL", "postgres://u:p@ep-cool-pooler.example.com/db")
                .withProperty("DATABASE_URL_UNPOOLED", "postgres://u:p@ep-cool.example.com/db");
        new DatabaseUrlEnvironmentPostProcessor().postProcessEnvironment(env, null);
        assertThat(env.getProperty("spring.datasource.url"))
                .isEqualTo("jdbc:postgresql://ep-cool-pooler.example.com/db?sslmode=require&prepareThreshold=0");
        assertThat(env.getProperty("spring.flyway.url"))
                .isEqualTo("jdbc:postgresql://ep-cool.example.com/db?sslmode=require");

        var explicit = new MockEnvironment()
                .withProperty("HUB_DB_URL", "jdbc:postgresql://mine/db")
                .withProperty("DATABASE_URL", "postgres://u:p@other.example.com/db");
        new DatabaseUrlEnvironmentPostProcessor().postProcessEnvironment(explicit, null);
        assertThat(explicit.getProperty("spring.datasource.url")).isNull();
    }

    @Test
    void fallsBackToTheDirectUrlWhenNoPooledUrlExists() {
        var env = new MockEnvironment()
                .withProperty("DATABASE_URL_UNPOOLED", "postgres://u:p@direct.example.com/db");
        new DatabaseUrlEnvironmentPostProcessor().postProcessEnvironment(env, null);
        assertThat(env.getProperty("spring.datasource.url")).isEqualTo("jdbc:postgresql://direct.example.com/db?sslmode=require");
        assertThat(env.getProperty("spring.flyway.url")).isNull();
    }
}
