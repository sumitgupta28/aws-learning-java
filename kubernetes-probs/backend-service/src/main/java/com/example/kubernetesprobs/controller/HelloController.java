package com.example.kubernetesprobs.controller;

import com.example.kubernetesprobs.dto.HelloResponse;
import com.example.kubernetesprobs.service.HelloService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Exposes an endpoint for verifying normal application traffic.
 */
@RestController
@RequestMapping("/api")
public class HelloController {

    private final HelloService helloService;

    /**
     * Creates the controller.
     *
     * @param helloService hello use case service
     */
    public HelloController(final HelloService helloService) {
        this.helloService = helloService;
    }

    /**
     * Returns a normal-traffic greeting.
     *
     * @return greeting response
     */
    @GetMapping("/hello")
    public HelloResponse hello() {
        return helloService.hello();
    }
}
