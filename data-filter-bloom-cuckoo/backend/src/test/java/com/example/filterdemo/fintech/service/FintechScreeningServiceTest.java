package com.example.filterdemo.fintech.service;

import com.example.filterdemo.exception.InvalidRequestException;
import com.example.filterdemo.fintech.config.FintechSeedProperties;
import com.example.filterdemo.fintech.dto.ScreenResponse;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.redisson.api.RBloomFilter;
import org.redisson.api.RMap;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.junit.jupiter.api.extension.ExtendWith;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class FintechScreeningServiceTest {

    private FintechScreeningService service;
    @Mock private RedissonClient redisson;
    @Mock private RBloomFilter<String> bloom;
    @Mock private RMap<String, String> blocked;
    @Mock private RLock lock;

    @BeforeEach
    void setUp() {
        final Set<String> bloomItems = ConcurrentHashMap.newKeySet();
        final Map<String, String> items = new ConcurrentHashMap<>();
        when(redisson.<String>getBloomFilter("test:bloom")).thenReturn(bloom);
        when(redisson.<String, String>getMap("test:blocked")).thenReturn(blocked);
        when(redisson.getLock("test:initialization-lock")).thenReturn(lock);
        when(bloom.tryInit(1000, 0.01)).thenReturn(true);
        lenient().when(bloom.add(anyString())).thenAnswer(invocation -> bloomItems.add(invocation.getArgument(0)));
        lenient().when(bloom.contains(anyString())).thenAnswer(invocation -> bloomItems.contains(invocation.getArgument(0)));
        lenient().when(bloom.count()).thenAnswer(invocation -> (long) bloomItems.size());
        lenient().when(bloom.delete()).thenAnswer(invocation -> {
            bloomItems.clear();
            return true;
        });
        lenient().when(blocked.keySet()).thenAnswer(invocation -> items.keySet());
        lenient().when(blocked.readAllMap()).thenAnswer(invocation -> Map.copyOf(items));
        lenient().when(blocked.containsKey(anyString())).thenAnswer(invocation -> items.containsKey(invocation.getArgument(0)));
        lenient().when(blocked.get(anyString())).thenAnswer(invocation -> items.get(invocation.getArgument(0)));
        lenient().when(blocked.putIfAbsent(anyString(), anyString())).thenAnswer(invocation ->
                items.putIfAbsent(invocation.getArgument(0), invocation.getArgument(1)));
        lenient().when(blocked.put(anyString(), anyString())).thenAnswer(invocation ->
                items.put(invocation.getArgument(0), invocation.getArgument(1)));
        service = new FintechScreeningService(1000, 0.01, new FintechSeedProperties(
                List.of("merchant:merchant-fraud-001", "card:4242424242424242")), redisson, "test");
        service.initializeSeedData();
    }

    @Test
    void redisStateExposesBloomParametersAndBlockList() {
        final var views = service.redisState();

        assertThat(views).extracting(com.example.filterdemo.common.RedisKeyView::key)
                .containsExactly("test:bloom", "test:blocked");
        assertThat(views.get(0).properties()).containsKey("approximateCount");
        assertThat(views.get(1).entries()).containsEntry("merchant:merchant-fraud-001", "seed");
    }

    @Test
    void seededMerchantIsRejected() {
        ScreenResponse result = service.screen("MERCHANT-FRAUD-001", "4111111111111111");

        assertThat(result.authorized()).isFalse();
        assertThat(result.reason()).isEqualTo("BANNED_MERCHANT");
    }

    @Test
    void configuredSeedsAreScreenedAndReported() {
        assertThat(service.screen("safe-merchant", "4242424242424242").reason()).isEqualTo("BANNED_CARD");
        assertThat(service.status().seededItems())
                .containsExactly("card:4242424242424242", "merchant:merchant-fraud-001");
    }

    @Test
    void authoritativeListRejectsEvenIfBloomFilterIsIncomplete() {
        when(bloom.contains("merchant:merchant-fraud-001")).thenReturn(false);
        assertThat(service.screen("merchant-fraud-001", "4111111111111111").reason()).isEqualTo("BANNED_MERCHANT");
    }

    @Test
    void redisErrorsAreNotTreatedAsAuthorization() {
        when(bloom.contains("merchant:safe")).thenThrow(new IllegalStateException("Redis unavailable"));
        assertThatThrownBy(() -> service.screen("safe", "4111111111111111"))
                .isInstanceOf(IllegalStateException.class).hasMessage("Redis unavailable");
    }

    @Test
    void newlyBlockedCardIsRejectedAndReported() {
        service.block(null, "5555 5555 5555 4444");

        assertThat(service.screen("safe-merchant", "5555555555554444").reason()).isEqualTo("BANNED_CARD");
        assertThat(service.status().addedItems()).containsExactly("card:5555555555554444");
        assertThat(service.status().approximateElementCount()).isPositive();
    }

    @Test
    void removedItemIsAuthorizedAndRebuiltFromRemainingEntries() {
        service.block(null, "5555555555554444");

        assertThat(service.remove(null, "5555 5555 5555 4444").removed()).isTrue();
        assertThat(service.screen("safe-merchant", "5555555555554444").authorized()).isTrue();
        assertThat(service.status().addedItems()).isEmpty();
        assertThat(service.status().approximateElementCount()).isEqualTo(2);
    }

    @Test
    void removedSeedStaysRemovedDuringInitialization() {
        assertThat(service.remove("merchant-fraud-001", null).removed()).isTrue();

        service.initializeSeedData();

        assertThat(service.screen("merchant-fraud-001", "4111111111111111").authorized()).isTrue();
        assertThat(service.status().seededItems()).doesNotContain("merchant:merchant-fraud-001");
    }

    @Test
    void removeReportsFalseWhenItemIsAlreadyAbsent() {
        assertThat(service.remove("unknown-merchant", null).removed()).isFalse();
    }

    @Test
    void unknownRequestIsAuthorized() {
        ScreenResponse result = service.screen("safe-merchant", "4111111111111111");

        assertThat(result.authorized()).isTrue();
        assertThat(result.reason()).isEqualTo("AUTHORIZED");
    }

    @Test
    void blockRequiresAtLeastOneItem() {
        assertThatThrownBy(() -> service.block(" ", null)).isInstanceOf(InvalidRequestException.class);
    }

    @Test
    void cardNumberMustPassLuhnCheck() {
        assertThatThrownBy(() -> service.screen("safe-merchant", "4242424242424241"))
                .isInstanceOf(InvalidRequestException.class)
                .hasMessageContaining("Luhn");
    }
}
