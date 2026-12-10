package com.example.search.product;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.search.product.dto.ProductSearchCriteria;
import com.example.search.product.dto.SortOrder;
import com.example.search.product.repository.ProductSearchRepository;
import com.example.search.product.service.ProductSearchService;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class ProductSearchServiceTest {

    private final ProductSearchRepository repository = mock(ProductSearchRepository.class);
    private final ProductSearchService service = new ProductSearchService(repository, new ObjectMapper(), new com.example.search.product.mapper.ProductMapper());

    @Test
    void blankFiltersAreOmitted() {
        when(repository.search(any())).thenReturn(List.of());
        service.search(" ", null, null, null, List.of(" "), null, null, null);
        final ArgumentCaptor<ProductSearchCriteria> captor = ArgumentCaptor.forClass(ProductSearchCriteria.class);
        verify(repository).search(captor.capture());
        assertThat(captor.getValue().query()).isNull();
        assertThat(captor.getValue().tags()).isEmpty();
        assertThat(captor.getValue().attributesJson()).isNull();
        assertThat(captor.getValue().sort()).isEqualTo(SortOrder.RELEVANCE);
    }

    @Test
    void colorBecomesJsonContainment() {
        when(repository.search(any())).thenReturn(List.of());
        service.search("x", null, null, null, null, "Black", null, "price_asc");
        final ArgumentCaptor<ProductSearchCriteria> captor = ArgumentCaptor.forClass(ProductSearchCriteria.class);
        verify(repository).search(captor.capture());
        assertThat(captor.getValue().attributesJson()).isEqualTo("{\"color\":\"black\"}");
        assertThat(captor.getValue().sort()).isEqualTo(SortOrder.PRICE_ASC);
    }

    @Test
    void invalidPriceRangeIsRejected() {
        assertThatThrownBy(() -> service.search(null, null, BigDecimal.TEN, BigDecimal.ONE, null, null, null, null))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
