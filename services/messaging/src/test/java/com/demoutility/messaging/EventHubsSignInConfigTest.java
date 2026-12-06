package com.demoutility.messaging;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.HashMap;
import java.util.Map;
import org.apache.kafka.clients.producer.ProducerConfig;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.autoconfigure.kafka.KafkaAutoConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.core.env.StandardEnvironment;
import org.springframework.core.env.SystemEnvironmentPropertySource;
import org.springframework.kafka.core.DefaultKafkaConsumerFactory;
import org.springframework.kafka.core.DefaultKafkaProducerFactory;
import org.springframework.kafka.core.KafkaAdmin;
import org.springframework.kafka.core.KafkaTemplate;

/**
 * NIS-60: the configuration path. The Azure env, given exactly as Bicep sets it (env-var names, through a
 * system-environment property source, so Spring's relaxed binding is exercised, not assumed), must reach
 * the producer, the consumer and the admin client that Spring Boot builds, and the KafkaTemplate the
 * dead-letter recoverer uses. Without that env, none of it is set (the local stack). Config maps only:
 * nothing here builds a client, so no real Azure credential is ever created.
 */
class EventHubsSignInConfigTest {

    /** The literal Bicep holds; a rename of the class must fail here, not silently on Azure. */
    static final String HANDLER_CLASS = "com.demoutility.messaging.EntraOAuthBearerLoginCallbackHandler";
    static final String JAAS = "org.apache.kafka.common.security.oauthbearer.OAuthBearerLoginModule required;";

    static Map<String, Object> azureEnv() {
        Map<String, Object> env = new HashMap<>();
        env.put("SPRING_KAFKA_BOOTSTRAP_SERVERS", "evhns-demo.servicebus.windows.net:9093");
        env.put("SPRING_KAFKA_PROPERTIES_SECURITY_PROTOCOL", "SASL_SSL");
        env.put("SPRING_KAFKA_PROPERTIES_SASL_MECHANISM", "OAUTHBEARER");
        env.put("SPRING_KAFKA_PROPERTIES_SASL_JAAS_CONFIG", JAAS);
        env.put("SPRING_KAFKA_PROPERTIES_SASL_LOGIN_CALLBACK_HANDLER_CLASS", HANDLER_CLASS);
        return env;
    }

    private static ApplicationContextRunner runner(Map<String, Object> env) {
        return new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(KafkaAutoConfiguration.class))
                .withInitializer(ctx -> ctx.getEnvironment().getPropertySources().addFirst(
                        new SystemEnvironmentPropertySource(StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME, env)));
    }

    private static void assertSignIn(Map<String, Object> config) {
        assertThat(config)
                .containsEntry("security.protocol", "SASL_SSL")
                .containsEntry("sasl.mechanism", "OAUTHBEARER")
                .containsEntry("sasl.jaas.config", JAAS)
                .containsEntry("sasl.login.callback.handler.class", HANDLER_CLASS);
    }

    @Test
    void theAzureEnvReachesProducerConsumerAdminAndTheTemplate() {
        runner(azureEnv()).run(ctx -> {
            assertSignIn(((DefaultKafkaProducerFactory<?, ?>) ctx.getBean(DefaultKafkaProducerFactory.class))
                    .getConfigurationProperties());
            assertSignIn(ctx.getBean(DefaultKafkaConsumerFactory.class).getConfigurationProperties());
            assertSignIn(ctx.getBean(KafkaAdmin.class).getConfigurationProperties());
            assertSignIn(ctx.getBean(KafkaTemplate.class).getProducerFactory().getConfigurationProperties());
        });
    }

    @Test
    void kafkaResolvesTheHandlerClassNamedInTheEnv() {
        runner(azureEnv()).run(ctx -> {
            Map<String, Object> config = new HashMap<>(
                    ctx.getBean(DefaultKafkaProducerFactory.class).getConfigurationProperties());
            config.put("key.serializer", "org.apache.kafka.common.serialization.StringSerializer");
            config.put("value.serializer", "org.apache.kafka.common.serialization.StringSerializer");

            ProducerConfig parsed = new ProducerConfig(config);

            assertThat(parsed.getClass("sasl.login.callback.handler.class"))
                    .isEqualTo(EntraOAuthBearerLoginCallbackHandler.class);
        });
    }

    @Test
    void withoutTheAzureEnvNothingChanges() {
        Map<String, Object> local = Map.of("SPRING_KAFKA_BOOTSTRAP_SERVERS", "kafka:9092");
        runner(local).run(ctx -> {
            for (Map<String, Object> config : new Map[] {
                    ctx.getBean(DefaultKafkaProducerFactory.class).getConfigurationProperties(),
                    ctx.getBean(DefaultKafkaConsumerFactory.class).getConfigurationProperties(),
                    ctx.getBean(KafkaAdmin.class).getConfigurationProperties()}) {
                assertThat(config).doesNotContainKeys("security.protocol", "sasl.mechanism", "sasl.jaas.config",
                        "sasl.login.callback.handler.class");
            }
        });
    }
}
