package com.example.payment.grpc;

import io.grpc.Metadata;
import io.grpc.ServerCall;
import io.grpc.ServerCallHandler;
import io.grpc.ServerInterceptor;
import lombok.extern.slf4j.Slf4j;
import net.devh.boot.grpc.server.interceptor.GrpcGlobalServerInterceptor;

/**
 * Makes the client's retry policy visible: grpc-java sets {@code grpc-previous-rpc-attempts} on every
 * retried attempt, so a SIMULATE_UNAVAILABLE order shows up here three times with 0, 1 and 2.
 */
@Slf4j
@GrpcGlobalServerInterceptor
public class RetryAttemptLoggingInterceptor implements ServerInterceptor {

    static final Metadata.Key<String> PREVIOUS_ATTEMPTS =
            Metadata.Key.of("grpc-previous-rpc-attempts", Metadata.ASCII_STRING_MARSHALLER);

    @Override
    public <ReqT, RespT> ServerCall.Listener<ReqT> interceptCall(
            ServerCall<ReqT, RespT> call, Metadata headers, ServerCallHandler<ReqT, RespT> next) {
        String previous = headers.get(PREVIOUS_ATTEMPTS);
        log.info("gRPC {} attempt={}", call.getMethodDescriptor().getFullMethodName(),
                previous == null ? 1 : Integer.parseInt(previous) + 1);
        return next.startCall(call, headers);
    }
}
