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
        lenient().when(blocked.keySet()).thenAnswer(invocation -> items.keySet());
        lenient().when(blocked.readAllMap()).thenAnswer(invocation -> Map.copyOf(items));
        lenient().when(blocked.containsKey(anyString())).thenAnswer(invocation -> items.containsKey(invocation.getArgument(0)));
        lenient().when(blocked.putIfAbsent(anyString(), anyString())).thenAnswer(invocation ->
                items.putIfAbsent(invocation.getArgument(0), invocation.getArgument(1)));
        service = new FintechScreeningService(1000, 0.01, new FintechSeedProperties(
                List.of("merchant:merchant-fraud-001", "card:custom-card")), redisson, "test");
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
        ScreenResponse result = service.screen("MERCHANT-FRAUD-001", "safe-card");

        assertThat(result.authorized()).isFalse();
        assertThat(result.reason()).isEqualTo("BANNED_MERCHANT");
    }

    @Test
    void configuredSeedsAreScreenedAndReported() {
        assertThat(service.screen("safe-merchant", "custom-card").reason()).isEqualTo("BANNED_CARD");
        assertThat(service.status().seededItems())
                .containsExactly("card:custom-card", "merchant:merchant-fraud-001");
    }

    @Test
    void authoritativeListRejectsEvenIfBloomFilterIsIncomplete() {
        when(bloom.contains("merchant:merchant-fraud-001")).thenReturn(false);
        assertThat(service.screen("merchant-fraud-001", "safe").reason()).isEqualTo("BANNED_MERCHANT");
    }

    @Test
    void redisErrorsAreNotTreatedAsAuthorization() {
        when(bloom.contains("merchant:safe")).thenThrow(new IllegalStateException("Redis unavailable"));
        assertThatThrownBy(() -> service.screen("safe", "safe-card"))
                .isInstanceOf(IllegalStateException.class).hasMessage("Redis unavailable");
    }

    @Test
    void newlyBlockedCardIsRejectedAndReported() {
        service.block(null, "card-hash-new");

        assertThat(service.screen("safe-merchant", "CARD-HASH-NEW").reason()).isEqualTo("BANNED_CARD");
        assertThat(service.status().addedItems()).containsExactly("card:card-hash-new");
        assertThat(service.status().approximateElementCount()).isPositive();
    }

    @Test
    void unknownRequestIsAuthorized() {
        ScreenResponse result = service.screen("safe-merchant", "safe-card");

        assertThat(result.authorized()).isTrue();
        assertThat(result.reason()).isEqualTo("AUTHORIZED");
    }

    @Test
    void blockRequiresAtLeastOneItem() {
        assertThatThrownBy(() -> service.block(" ", null)).isInstanceOf(InvalidRequestException.class);
    }
}
