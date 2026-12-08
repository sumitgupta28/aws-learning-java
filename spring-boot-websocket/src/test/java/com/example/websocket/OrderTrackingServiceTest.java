package com.example.websocket;

import com.example.websocket.order.domain.OrderStatus;
import com.example.websocket.order.service.OrderTrackingService;
import org.junit.jupiter.api.Test;
import org.springframework.messaging.simp.SimpMessagingTemplate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

class OrderTrackingServiceTest {

    @Test
    void createsAndUpdatesAnOrder() {
        OrderTrackingService service = new OrderTrackingService(mock(SimpMessagingTemplate.class));

        var created = service.create("Jordan Lee", "Mission District");

        assertThat(created.getStatus()).isEqualTo(OrderStatus.PREPARING);
        assertThat(created.getProgress()).isZero();

        var delivered = service.updateStatus(created.getId(), OrderStatus.DELIVERED);

        assertThat(delivered.getStatus()).isEqualTo(OrderStatus.DELIVERED);
        assertThat(delivered.getProgress()).isEqualTo(100);
    }
}
