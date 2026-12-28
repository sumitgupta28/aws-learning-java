package com.example.kubernetesprobs.service;

import com.example.kubernetesprobs.dto.HelloResponse;
import org.springframework.stereotype.Service;

/**
 * Provides the normal application traffic use case.
 */
@Service
public class HelloService {

    /**
     * Builds a greeting without coupling normal traffic to the database.
     *
     * @return greeting response
     */
    public HelloResponse hello() {
        return new HelloResponse("Hello from Kubernetes probes");
    }
}
