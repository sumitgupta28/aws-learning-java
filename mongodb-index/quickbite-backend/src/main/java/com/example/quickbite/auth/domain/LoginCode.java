package com.example.quickbite.auth.domain;

import java.time.Instant;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

/** A one-time login code. The TTL index on {@code createdAt} makes MongoDB delete it after 5 minutes. */
@Document(collection = "loginCodes")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class LoginCode {

    @Id
    private String id;

    private String email;

    private String code;

    @Indexed(expireAfter = "300s")
    private Instant createdAt;
}
