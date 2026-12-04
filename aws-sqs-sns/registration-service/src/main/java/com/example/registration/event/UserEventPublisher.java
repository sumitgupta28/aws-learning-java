package com.example.registration.event;

import com.example.registration.config.AppProperties;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.Map;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import software.amazon.awssdk.services.sqs.SqsClient;
import software.amazon.awssdk.services.sqs.model.MessageAttributeValue;

@Slf4j
@Component
public class UserEventPublisher {

    private final SqsClient sqsClient;
    private final ObjectMapper objectMapper;
    private final AppProperties.Sqs sqsProperties;
    private volatile String queueUrl;

    public UserEventPublisher(SqsClient sqsClient, ObjectMapper objectMapper, AppProperties properties) {
        this.sqsClient = sqsClient;
        this.objectMapper = objectMapper;
        this.sqsProperties = properties.sqs();
    }

    public void publish(UserRegisteredEvent event) {
        String messageId = sqsClient.sendMessage(b -> b
                        .queueUrl(queueUrl())
                        .messageBody(toJson(event))
                        .messageAttributes(Map.of("eventType", MessageAttributeValue.builder()
                                .dataType("String").stringValue("UserRegistered").build())))
                .messageId();
        log.info("Published UserRegisteredEvent {} for user {} as SQS message {}",
                event.eventId(), event.userId(), messageId);
    }

    /** Resolved lazily so the service can start before Terraform has created the queue. */
    private String queueUrl() {
        String url = queueUrl;
        if (url == null) {
            String configured = sqsProperties.queueUrl();
            url = configured != null && !configured.isBlank()
                    ? configured
                    : sqsClient.getQueueUrl(b -> b.queueName(sqsProperties.queueName())).queueUrl();
            queueUrl = url;
        }
        return url;
    }

    private String toJson(UserRegisteredEvent event) {
        try {
            return objectMapper.writeValueAsString(event);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Cannot serialize " + event, e);
        }
    }
}
