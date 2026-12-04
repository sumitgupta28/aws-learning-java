package com.example.notification.worker;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import java.util.function.Consumer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import software.amazon.awssdk.services.sns.SnsClient;
import software.amazon.awssdk.services.sns.model.PublishRequest;
import software.amazon.awssdk.services.sns.model.PublishResponse;
import software.amazon.awssdk.services.sns.model.SnsException;
import software.amazon.awssdk.services.sqs.SqsClient;
import software.amazon.awssdk.services.sqs.model.DeleteMessageRequest;
import software.amazon.awssdk.services.sqs.model.Message;

@SuppressWarnings("unchecked")
class RegistrationEventProcessorTest {

    private static final String QUEUE_URL = "http://floci:4566/000000000000/aws-sqs-sns-user-registration-queue";
    private static final String TOPIC_ARN = "arn:aws:sns:us-east-1:000000000000:aws-sqs-sns-user-welcome-topic";
    private static final Message MESSAGE = Message.builder()
            .messageId("m-1")
            .receiptHandle("rh-1")
            .body("""
                    {"eventId":"7b0b1c3e-0d5e-4c2a-9f43-2d0f5f0e0b11",
                     "userId":"0f8e2b8a-5a7c-4b0e-8f0e-2c7b9c1d2e3f",
                     "email":"ada@example.com","fullName":"Ada Lovelace",
                     "timestamp":"2026-01-15T10:00:00Z"}""")
            .build();

    private SqsClient sqs;
    private SnsClient sns;
    private RegistrationEventProcessor processor;

    @BeforeEach
    void setUp() {
        sqs = mock(SqsClient.class);
        sns = mock(SnsClient.class);
        ObjectMapper objectMapper = new ObjectMapper().registerModule(new JavaTimeModule());
        processor = new RegistrationEventProcessor(sqs, sns, objectMapper, new WelcomeMessageFormatter());
    }

    @Test
    void publishesWelcomeNotificationThenDeletesMessage() {
        when(sns.publish(any(Consumer.class))).thenReturn(PublishResponse.builder().messageId("sns-1").build());

        assertThat(processor.process(QUEUE_URL, TOPIC_ARN, MESSAGE)).isTrue();

        InOrder order = inOrder(sns, sqs);
        ArgumentCaptor<Consumer<PublishRequest.Builder>> publish = ArgumentCaptor.forClass(Consumer.class);
        order.verify(sns).publish(publish.capture());
        ArgumentCaptor<Consumer<DeleteMessageRequest.Builder>> delete = ArgumentCaptor.forClass(Consumer.class);
        order.verify(sqs).deleteMessage(delete.capture());

        PublishRequest.Builder publishRequest = PublishRequest.builder();
        publish.getValue().accept(publishRequest);
        PublishRequest sent = publishRequest.build();
        assertThat(sent.topicArn()).isEqualTo(TOPIC_ARN);
        assertThat(sent.subject()).isEqualTo(WelcomeMessageFormatter.SUBJECT);
        assertThat(sent.message()).contains("Hi Ada Lovelace", "ada@example.com");
        assertThat(sent.messageAttributes().get("email").stringValue()).isEqualTo("ada@example.com");

        DeleteMessageRequest.Builder deleteRequest = DeleteMessageRequest.builder();
        delete.getValue().accept(deleteRequest);
        assertThat(deleteRequest.build().receiptHandle()).isEqualTo("rh-1");
        assertThat(deleteRequest.build().queueUrl()).isEqualTo(QUEUE_URL);
    }

    @Test
    void keepsMessageWhenSnsPublishFails() {
        when(sns.publish(any(Consumer.class))).thenThrow(SnsException.builder().message("throttled").build());

        assertThat(processor.process(QUEUE_URL, TOPIC_ARN, MESSAGE)).isFalse();

        verify(sqs, never()).deleteMessage(any(Consumer.class));
    }

    @Test
    void keepsUnparseableMessageForDeadLettering() {
        Message poison = MESSAGE.toBuilder().body("not json").build();

        assertThat(processor.process(QUEUE_URL, TOPIC_ARN, poison)).isFalse();

        verifyNoInteractions(sns, sqs);
    }
}
