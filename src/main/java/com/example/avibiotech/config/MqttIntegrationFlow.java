package com.example.avibiotech.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.integration.dsl.IntegrationFlow;
import org.springframework.messaging.MessageHandler;

// Connects the MQTT inbound channel to its message handler via Spring Integration DSL.
@Configuration
public class MqttIntegrationFlow {

    @Bean
    public IntegrationFlow mqttInboundFlow(
            org.springframework.messaging.MessageChannel mqttInputChannel,
            MessageHandler mqttMessageHandler) {
        return IntegrationFlow
                .from(mqttInputChannel)
                .handle(mqttMessageHandler)
                .get();
    }
}
