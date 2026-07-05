package com.alertService.config;

import java.util.HashMap;
import java.util.Map;

import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.annotation.EnableKafka;
import org.springframework.kafka.config.ConcurrentKafkaListenerContainerFactory;
import org.springframework.kafka.core.ConsumerFactory;
import org.springframework.kafka.core.DefaultKafkaConsumerFactory;
import org.springframework.kafka.listener.ContainerProperties;
import org.springframework.kafka.support.serializer.JsonDeserializer;

import com.alertService.dto.AiResultMessage;

@Configuration
@EnableKafka
public class KafkaInfraConfig {

    @Bean
    public ConsumerFactory<String, AiResultMessage> aiResultConsumerFactory(
            @Value("${spring.kafka.bootstrap-servers}") String bootstrap) {

        Map<String, Object> props = new HashMap<>();
        props.put(ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, bootstrap);
        props.put(ConsumerConfig.GROUP_ID_CONFIG, "alert-group");
        props.put(ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest");
        props.put(ConsumerConfig.ENABLE_AUTO_COMMIT_CONFIG, false);

        JsonDeserializer<AiResultMessage> deser = new JsonDeserializer<>(AiResultMessage.class);
        deser.addTrustedPackages("com.alertService.dto", "com.aiService.dto");
        deser.setUseTypeHeaders(false);

        return new DefaultKafkaConsumerFactory<>(props, new StringDeserializer(), deser);
    }

    @Bean(name = "aiResultKafkaListenerContainerFactory")
    public ConcurrentKafkaListenerContainerFactory<String, AiResultMessage> aiResultKafkaListenerContainerFactory(
            ConsumerFactory<String, AiResultMessage> aiResultConsumerFactory) {

        ConcurrentKafkaListenerContainerFactory<String, AiResultMessage> factory =
                new ConcurrentKafkaListenerContainerFactory<>();
        factory.setConsumerFactory(aiResultConsumerFactory);
        factory.getContainerProperties().setAckMode(ContainerProperties.AckMode.MANUAL_IMMEDIATE);
        return factory;
    }
}

