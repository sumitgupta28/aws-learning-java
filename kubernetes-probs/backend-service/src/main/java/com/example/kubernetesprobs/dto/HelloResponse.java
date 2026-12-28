package com.example.kubernetesprobs.dto;

/**
 * Response returned by the normal application traffic endpoint.
 *
 * @param message human-readable greeting
 */
public record HelloResponse(String message) {
}
