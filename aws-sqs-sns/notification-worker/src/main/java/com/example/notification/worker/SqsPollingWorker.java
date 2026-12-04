package com.example.notification.worker;

import com.example.notification.config.WorkerProperties;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.SmartLifecycle;
import org.springframework.stereotype.Component;
import software.amazon.awssdk.services.sqs.SqsClient;
import software.amazon.awssdk.services.sqs.model.Message;
import software.amazon.awssdk.services.sqs.model.MessageSystemAttributeName;
import software.amazon.awssdk.services.sqs.model.QueueDoesNotExistException;

/**
 * Single background thread that long-polls the registration queue (WaitTimeSeconds = 20) for the whole application
 * lifetime. Started/stopped by Spring so shutdown waits for the current batch.
 */
@Slf4j
@Component
public class SqsPollingWorker implements SmartLifecycle {

    private static final Duration ERROR_BACKOFF = Duration.ofSeconds(5);

    private final SqsClient sqsClient;
    private final RegistrationEventProcessor processor;
    private final WorkerProperties properties;
    private final Clock clock;

    private volatile boolean running;
    private volatile Thread thread;
    private volatile String queueUrl;
    private volatile Instant lastPollAt;
    private volatile String lastError;

    public SqsPollingWorker(SqsClient sqsClient, RegistrationEventProcessor processor,
                            WorkerProperties properties, Clock clock) {
        this.sqsClient = sqsClient;
        this.processor = processor;
        this.properties = properties;
        this.clock = clock;
    }

    @Override
    public void start() {
        running = true;
        thread = Thread.ofPlatform().name("sqs-poller").daemon(true).start(this::pollLoop);
        log.info("SQS polling worker started");
    }

    @Override
    public void stop() {
        running = false;
        Thread current = thread;
        if (current != null) {
            try {
                // A long poll returns within wait-time-seconds; allow a little extra for the batch.
                current.join(Duration.ofSeconds(properties.sqs().waitTimeSeconds() + 5L));
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
        log.info("SQS polling worker stopped");
    }

    @Override
    public boolean isRunning() {
        return running;
    }

    public boolean isPollerAlive() {
        Thread current = thread;
        return running && current != null && current.isAlive();
    }

    public Instant lastPollAt() {
        return lastPollAt;
    }

    public String lastError() {
        return lastError;
    }

    private void pollLoop() {
        while (running) {
            try {
                pollOnce();
                lastError = null;
            } catch (QueueDoesNotExistException e) {
                queueUrl = null;
                lastError = "Queue " + properties.sqs().queueName() + " does not exist yet (run terraform apply)";
                log.warn(lastError);
                sleep(ERROR_BACKOFF);
            } catch (Exception e) {
                lastError = e.getClass().getSimpleName() + ": " + e.getMessage();
                log.error("SQS poll failed, retrying in {}s", ERROR_BACKOFF.toSeconds(), e);
                sleep(ERROR_BACKOFF);
            }
        }
    }

    void pollOnce() {
        String url = queueUrl();
        List<Message> messages = sqsClient.receiveMessage(b -> b
                        .queueUrl(url)
                        .waitTimeSeconds(properties.sqs().waitTimeSeconds())
                        .maxNumberOfMessages(properties.sqs().maxMessages())
                        .messageSystemAttributeNames(MessageSystemAttributeName.APPROXIMATE_RECEIVE_COUNT))
                .messages();
        lastPollAt = clock.instant();
        for (Message message : messages) {
            processor.process(url, properties.sns().topicArn(), message);
        }
    }

    private String queueUrl() {
        String url = queueUrl;
        if (url == null) {
            String configured = properties.sqs().queueUrl();
            url = configured != null && !configured.isBlank()
                    ? configured
                    : sqsClient.getQueueUrl(b -> b.queueName(properties.sqs().queueName())).queueUrl();
            queueUrl = url;
            log.info("Polling {}", url);
        }
        return url;
    }

    private static void sleep(Duration duration) {
        try {
            Thread.sleep(duration);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
