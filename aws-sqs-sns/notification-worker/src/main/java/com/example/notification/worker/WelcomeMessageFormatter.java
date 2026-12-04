package com.example.notification.worker;

import org.springframework.stereotype.Component;

@Component
public class WelcomeMessageFormatter {

    public static final String SUBJECT = "Welcome to aws-sqs-sns!";

    public String body(UserRegisteredEvent event) {
        return """
                Hi %s,

                Thanks for registering with %s. Your account (user id %s) is pending verification;
                we will let you know as soon as it is active.

                -- The aws-sqs-sns team
                """.formatted(event.fullName(), event.email(), event.userId());
    }
}
