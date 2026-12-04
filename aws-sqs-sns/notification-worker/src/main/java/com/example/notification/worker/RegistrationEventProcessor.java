package com.example.notification.worker;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.Map;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import software.amazon.awssdk.services.sns.SnsClient;
import software.amazon.awssdk.services.sns.model.MessageAttributeValue;
import software.amazon.awssdk.services.sqs.SqsClient;
import software.amazon.awssdk.services.sqs.model.Message;

/**
 * Handles one SQS message: parse, publish the welcome notification to SNS, then delete. The delete happens only
 * after SNS accepted the message; on any failure the message stays on the queue, becomes visible again after the
 * visibility timeout and moves to the DLQ after 3 receives (redrive policy in Terraform).
 */
@Slf4j
@Component
public class RegistrationEventProcessor {

    private final SqsClient sqsClient;
    private final SnsClient snsClient;
    private final ObjectMapper objectMapper;
    private final WelcomeMessageFormatter formatter;

    public RegistrationEventProcessor(SqsClient sqsClient, SnsClient snsClient, ObjectMapper objectMapper,
                                      WelcomeMessageFormatter formatter) {
        this.sqsClient = sqsClient;
        this.snsClient = snsClient;
        this.objectMapper = objectMapper;
        this.formatter = formatter;
    }

    /** @return true if the message was published and deleted */
    public boolean process(String queueUrl, String topicArn, Message message) {
        try {
            UserRegisteredEvent event = objectMapper.readValue(message.body(), UserRegisteredEvent.class);
            log.info("Received UserRegisteredEvent {} for user {} <{}> (SQS message {}, receive count {})",
                    event.eventId(), event.userId(), event.email(), message.messageId(),
                    message.attributesAsStrings().getOrDefault("ApproximateReceiveCount", "?"));

            String snsMessageId = snsClient.publish(b -> b
                            .topicArn(topicArn)
                            .subject(WelcomeMessageFormatter.SUBJECT)
                            .message(formatter.body(event))
                            .messageAttributes(Map.of(
                                    "eventId", stringAttribute(String.valueOf(event.eventId())),
                                    "email", stringAttribute(event.email()))))
                    .messageId();

            sqsClient.deleteMessage(b -> b.queueUrl(queueUrl).receiptHandle(message.receiptHandle()));
            log.info("Published welcome notification {} for user {} and deleted SQS message {}",
                    snsMessageId, event.userId(), message.messageId());
            return true;
        } catch (Exception e) {
            log.error("Failed to process SQS message {}; it will be retried and dead-lettered after 3 receives",
                    message.messageId(), e);
            return false;
        }
    }

    private static MessageAttributeValue stringAttribute(String value) {
        return MessageAttributeValue.builder().dataType("String").stringValue(value).build();
    }
}
