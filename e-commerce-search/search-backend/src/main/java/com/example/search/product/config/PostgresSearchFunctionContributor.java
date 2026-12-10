package com.example.search.product.config;

import org.hibernate.boot.model.FunctionContributions;
import org.hibernate.boot.model.FunctionContributor;
import org.hibernate.type.BasicType;
import org.hibernate.type.StandardBasicTypes;

/** Registers PostgreSQL GIN-friendly operators as Hibernate functions usable from the Criteria API. */
public class PostgresSearchFunctionContributor implements FunctionContributor {

    public static final String TAGS_CONTAIN = "pg_array_contains";
    public static final String JSONB_CONTAINS = "pg_jsonb_contains";
    public static final String TS_MATCH = "pg_ts_match";
    public static final String TS_RANK = "pg_ts_rank";

    @Override
    public void contributeFunctions(final FunctionContributions contributions) {
        final var registry = contributions.getFunctionRegistry();
        final var types = contributions.getTypeConfiguration().getBasicTypeRegistry();
        final BasicType<Boolean> bool = types.resolve(StandardBasicTypes.BOOLEAN);
        final BasicType<Float> real = types.resolve(StandardBasicTypes.FLOAT);

        registry.patternDescriptorBuilder(TAGS_CONTAIN, "(?1 @> CAST(?2 AS text[]))")
                .setInvariantType(bool).setExactArgumentCount(2).register();
        registry.patternDescriptorBuilder(JSONB_CONTAINS, "(?1 @> CAST(?2 AS jsonb))")
                .setInvariantType(bool).setExactArgumentCount(2).register();
        registry.patternDescriptorBuilder(TS_MATCH, "(search_vector @@ websearch_to_tsquery('english', ?1))")
                .setInvariantType(bool).setExactArgumentCount(1).register();
        registry.patternDescriptorBuilder(TS_RANK,
                        "ts_rank(search_vector, websearch_to_tsquery('english', ?1))")
                .setInvariantType(real).setExactArgumentCount(1).register();
    }
}
