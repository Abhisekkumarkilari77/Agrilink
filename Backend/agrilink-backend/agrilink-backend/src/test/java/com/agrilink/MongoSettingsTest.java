package com.agrilink;

import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.mongodb.autoconfigure.MongoAutoConfiguration;
import org.springframework.boot.mongodb.autoconfigure.MongoConnectionDetails;
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import static org.assertj.core.api.Assertions.assertThat;

/** The database address in application.properties must be the one the app connects to. */
class MongoSettingsTest {

    @Test
    void connectsToTheDatabaseNamedInTheSettingsFile() {
        new ApplicationContextRunner()
                .withInitializer(new ConfigDataApplicationContextInitializer())
                .withConfiguration(AutoConfigurations.of(MongoAutoConfiguration.class))
                .run(context -> assertThat(context.getBean(MongoConnectionDetails.class).getConnectionString()
                        .getDatabase()).isEqualTo("agrilink"));
    }
}
