package com.spring.temporal.activities;

import com.spring.temporal.dto.TravelRequest;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class TravelActivitiesImplTest {

    private static TravelRequest request(String userId) {
        TravelRequest request = new TravelRequest();
        request.setUserId(userId);
        request.setDestination("Paris");
        request.setTravelDate("2026-12-24");
        return request;
    }

    @Test
    void arrangeTransportFailsWhenUserIdContainsKeyword() {
        TravelActivitiesImpl activities = new TravelActivitiesImpl("failed");

        assertThatThrownBy(() -> activities.arrangeTransport(request("user-FAILED-1")))
                .isInstanceOf(RuntimeException.class)
                .hasMessageContaining("user-FAILED-1");
    }

    @Test
    void arrangeTransportSucceedsWhenUserIdDoesNotContainKeyword() {
        TravelActivitiesImpl activities = new TravelActivitiesImpl("failed");

        assertThatCode(() -> activities.arrangeTransport(request("u1"))).doesNotThrowAnyException();
    }

    @Test
    void blankKeywordDisablesFailure() {
        TravelActivitiesImpl activities = new TravelActivitiesImpl("");

        assertThatCode(() -> activities.arrangeTransport(request("failed"))).doesNotThrowAnyException();
    }
}
