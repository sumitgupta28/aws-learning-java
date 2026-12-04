# gRPC Load Balancing with Helm

## Overview

In this demo, `payment-service` is deployed as multiple pods, but Kubernetes does not distribute individual gRPC RPCs at the server side. Load balancing is performed by the `order-service` gRPC client.

The components form this path:

```text
browser
  -> frontend-ui
  -> order-service (REST)
  -> order-service gRPC client
  -> Kubernetes DNS + round_robin
  -> payment-service pod 1 or pod 2
  -> payment-service gRPC server on port 9090
```

The two payment pods are replicas created by the `payment-service` Helm Deployment. Kubernetes DNS identifies their addresses, and grpc-java chooses a pod for each RPC.

## Helm configuration

The default chart runs two payment replicas:

```yaml
paymentService:
  replicaCount: 2
```

The payment Service is configured as headless:

```yaml
paymentService:
  service:
    headless: true
    grpcPort: 9090
```

This produces a Kubernetes Service containing:

```yaml
spec:
  clusterIP: None
```

A normal `ClusterIP` Service exposes one virtual IP and kube-proxy usually balances at the TCP connection level. Because gRPC uses one long-lived HTTP/2 connection, that connection can remain pinned to one pod.

A headless Service has no virtual ClusterIP. Kubernetes DNS returns the pod IP addresses of ready endpoints instead.

## Order-service target address

The Helm chart creates this address in the order-service ConfigMap:

```text
dns:///rgc-rest-grpc-communication-payment-service.default.svc.cluster.local:9090
```

The ConfigMap sets:

```yaml
GRPC_CLIENT_PAYMENT_ADDRESS: dns:///rgc-rest-grpc-communication-payment-service.default.svc.cluster.local:9090
```

Spring maps that environment variable to:

```text
grpc.client.payment.address
```

Locally, the fallback address in `application.yml` is:

```yaml
grpc:
  client:
    payment:
      address: dns:///localhost:9090
      negotiation-type: plaintext
      default-load-balancing-policy: round_robin
```

The named gRPC client is `payment`.

## How client-side load balancing works

`PaymentGrpcConfig` asks the Spring gRPC channel factory to create the named channel:

```java
Channel paymentChannel(GrpcChannelFactory channelFactory) {
    return channelFactory.createChannel("payment");
}
```

The channel then follows these steps:

1. It uses DNS to discover payment pod IP addresses.
2. It creates a separate gRPC subchannel for each pod.
3. The `round_robin` policy chooses the next ready subchannel for each RPC.
4. HTTP/2 calls are multiplexed over the selected pod connection.
5. A failed `UNAVAILABLE` call can be retried by grpc-java according to the configured retry policy.

Conceptually:

```text
order-service pod
        |
        | DNS resolver
        v
payment pod IP 1 <--+--> subchannel 1 <-- HTTP/2 connection
payment pod IP 2 <--+--> subchannel 2 <-- HTTP/2 connection

RPC 1 -> pod 1
RPC 2 -> pod 2
RPC 3 -> pod 1
```

The payment server does not know or manage this distribution. Each pod independently runs `PaymentGrpcService` and processes incoming gRPC requests.

## Ready pods and endpoints

Only ready payment pods are useful client destinations. Inspect them with:

```bash
kubectl get pods -n default -l app.kubernetes.io/component=payment-service
kubectl get endpoints -n default rgc-rest-grpc-communication-payment-service
kubectl get endpointslices -n default
```

A pod must pass its startup and readiness probes before Kubernetes includes it in the headless Service endpoints.

## Verify the load distribution

Scale or install the chart with two payment replicas:

```bash
helm upgrade --install rgc helm/rest-grpc-communication \
  -f helm/rest-grpc-communication/values-local.yaml \
  --set paymentService.replicaCount=2
```

Watch logs from both payment pods:

```bash
kubectl logs -n default \
  -l app.kubernetes.io/component=payment-service \
  --prefix -f
```

Send several requests through the order service:

```bash
kubectl port-forward -n default svc/rgc-rest-grpc-communication-order-service 8094:8080

curl -s -i localhost:8094/api/v1/orders -H 'Content-Type: application/json' -d '{
  "userId":"u-1001",
  "items":[{"productId":"p-1","quantity":1,"unitPrice":19.99}],
  "totalAmount":19.99,
  "currency":"USD",
  "paymentMethodToken":"tok_visa_4242",
  "simulationMode":"APPROVE"
}'
```

Look for payment processing messages in the logs of both pods. Pods with only HTTP/2 connections and a few requests may not appear perfectly evenly distributed; the round-robin unit is RPCs across subchannels.

## Retries and load balancing

The gRPC retry policy is configured for `UNAVAILABLE` responses:

```text
maxAttempts: 3
initialBackoff: 200ms
maxBackoff: 1s
backoffMultiplier: 2
```

The overall per-call deadline is two seconds. Retries happen inside grpc-java. Depending on whether transparent retries are enabled and whether a subchannel changes, the retry may go to the same pod or another ready payment pod.

`PaymentGrpcClient` adds a stream tracer to count each non-transparent attempt, so the application can report attempt and latency information in the API response.

## DNS discovery limitations

gRPC DNS resolution does not continuously redistribute every existing call. In this demo, the DNS resolver commonly re-resolves when a connection drops or changes.

If payment pods are scaled after an order-service pod has already established connections, the order-service pod may not immediately discover every new pod. Restart order-service to force its channels to reconnect and perform DNS discovery again:

```bash
kubectl rollout restart deployment/rgc-rest-grpc-communication-order-service -n default
```

Kubernetes DNS, the headless payment Service, client-side round-robin, and connection health all work together to choose a payment pod for each gRPC call.


<img src="images/grpc-load-balancing.png" alt="gRPC Load Balancing" width="1376"/>