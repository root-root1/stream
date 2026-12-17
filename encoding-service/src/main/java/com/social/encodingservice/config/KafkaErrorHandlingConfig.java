package com.social.encodingservice.config;

import org.apache.kafka.clients.producer.ProducerConfig;
import org.apache.kafka.common.TopicPartition;
import org.apache.kafka.common.serialization.ByteArraySerializer;
import org.apache.kafka.common.serialization.StringSerializer;
import org.springframework.boot.kafka.autoconfigure.KafkaProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.core.DefaultKafkaProducerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.listener.DeadLetterPublishingRecoverer;
import org.springframework.kafka.listener.DefaultErrorHandler;
import com.social.encodingservice.event.VideoEncodedEvent;
import org.springframework.kafka.support.serializer.JacksonJsonSerializer;
import org.springframework.util.backoff.ExponentialBackOff;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Retry policy and dead-letter routing for this service's Kafka listeners.
 *
 * Without this, Spring Kafka's default is nine immediate retries and then the
 * record is discarded: an event that can never succeed is hammered at the
 * database for a few seconds and then lost silently. Here, retries are spaced
 * out and anything still failing is republished to <topic>.DLT so it can be
 * inspected and replayed.
 */
@Configuration
public class KafkaErrorHandlingConfig {

    private static final String DLT_SUFFIX = ".DLT";

    /**
     * This service publishes video.encoded. Spring Boot auto-configures a
     * KafkaTemplate only when no KafkaTemplate bean exists at all, and the
     * dead-letter templates below are such beans - so the producer's template
     * has to be declared explicitly here. Serializers come from
     * spring.kafka.producer.* in application.properties.
     */
    @Bean
    public KafkaTemplate<String, VideoEncodedEvent> videoEncodedKafkaTemplate(KafkaProperties properties) {
        return new KafkaTemplate<>(
                new DefaultKafkaProducerFactory<>(properties.buildProducerProperties()));
    }

    /** Values are POJOs or maps, so the dead-letter copy is written as JSON. */
    @Bean
    public KafkaTemplate<Object, Object> deadLetterJsonTemplate(KafkaProperties properties) {
        Map<String, Object> config = properties.buildProducerProperties();
        config.put(ProducerConfig.KEY_SERIALIZER_CLASS_CONFIG, StringSerializer.class);
        config.put(ProducerConfig.VALUE_SERIALIZER_CLASS_CONFIG, JacksonJsonSerializer.class);
        return new KafkaTemplate<>(new DefaultKafkaProducerFactory<>(config));
    }

    /**
     * A record that failed to deserialize never became an object, so the raw
     * bytes are forwarded instead - that payload is usually the only clue as to
     * why it failed.
     */
    @Bean
    public KafkaTemplate<Object, Object> deadLetterBytesTemplate(KafkaProperties properties) {
        Map<String, Object> config = properties.buildProducerProperties();
        config.put(ProducerConfig.KEY_SERIALIZER_CLASS_CONFIG, StringSerializer.class);
        config.put(ProducerConfig.VALUE_SERIALIZER_CLASS_CONFIG, ByteArraySerializer.class);
        return new KafkaTemplate<>(new DefaultKafkaProducerFactory<>(config));
    }

    @Bean
    public DefaultErrorHandler kafkaErrorHandler(
            KafkaTemplate<Object, Object> deadLetterJsonTemplate,
            KafkaTemplate<Object, Object> deadLetterBytesTemplate) {

        Map<Class<?>, KafkaTemplate<?, ?>> templates = new LinkedHashMap<>();
        templates.put(byte[].class, deadLetterBytesTemplate);
        templates.put(Object.class, deadLetterJsonTemplate);

        DeadLetterPublishingRecoverer recoverer = new DeadLetterPublishingRecoverer(
                templates,
                // Partition -1 lets the broker choose: the dead-letter topic may
                // have fewer partitions than the one the record came from.
                (record, exception) -> new TopicPartition(record.topic() + DLT_SUFFIX, -1));

        // 1s, 2s, 4s, 8s, then give up and dead-letter: enough to ride out a
        // restart or a row that has not been committed yet, without spinning.
        ExponentialBackOff backOff = new ExponentialBackOff(1000L, 2.0);
        backOff.setMaxElapsedTime(15_000L);

        return new DefaultErrorHandler(recoverer, backOff);
    }
}
