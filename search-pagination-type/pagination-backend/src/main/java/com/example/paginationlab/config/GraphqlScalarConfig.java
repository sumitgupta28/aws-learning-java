package com.example.paginationlab.config;

import graphql.language.FloatValue;
import graphql.language.IntValue;
import graphql.language.StringValue;
import graphql.schema.Coercing;
import graphql.schema.CoercingParseLiteralException;
import graphql.schema.CoercingParseValueException;
import graphql.schema.CoercingSerializeException;
import graphql.schema.GraphQLScalarType;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.graphql.execution.RuntimeWiringConfigurer;

import java.math.BigDecimal;
import java.time.Instant;

/** Registers scalar coercions for GraphQL decimal, timestamp, and long values. */
@Configuration
public class GraphqlScalarConfig {

    /** Registers the custom schema scalar implementations. */
    @Bean
    public RuntimeWiringConfigurer scalarConfigurer() {
        return wiring -> wiring.scalar(bigDecimalScalar()).scalar(dateTimeScalar()).scalar(longScalar());
    }

    private GraphQLScalarType bigDecimalScalar() {
        return GraphQLScalarType.newScalar().name("BigDecimal").coercing(new Coercing<BigDecimal, String>() {
            @Override
            public String serialize(final Object value) throws CoercingSerializeException {
                try {
                    return new BigDecimal(value.toString()).toPlainString();
                } catch (Exception exception) {
                    throw new CoercingSerializeException("BigDecimal value could not be serialized", exception);
                }
            }

            @Override
            public BigDecimal parseValue(final Object value) throws CoercingParseValueException {
                try {
                    return new BigDecimal(value.toString());
                } catch (Exception exception) {
                    throw new CoercingParseValueException("BigDecimal value is invalid", exception);
                }
            }

            @Override
            public BigDecimal parseLiteral(final Object value) throws CoercingParseLiteralException {
                try {
                    return switch (value) {
                        case StringValue string -> new BigDecimal(string.getValue());
                        case IntValue integer -> new BigDecimal(integer.getValue());
                        case FloatValue decimal -> decimal.getValue();
                        default -> throw new IllegalArgumentException("Expected decimal literal");
                    };
                } catch (Exception exception) {
                    throw new CoercingParseLiteralException("BigDecimal literal is invalid", exception);
                }
            }
        }).build();
    }

    private GraphQLScalarType dateTimeScalar() {
        return GraphQLScalarType.newScalar().name("DateTime").coercing(new Coercing<Instant, String>() {
            @Override
            public String serialize(final Object value) throws CoercingSerializeException {
                if (value instanceof Instant instant) {
                    return instant.toString();
                }
                try {
                    return Instant.parse(value.toString()).toString();
                } catch (Exception exception) {
                    throw new CoercingSerializeException("DateTime value could not be serialized", exception);
                }
            }

            @Override
            public Instant parseValue(final Object value) throws CoercingParseValueException {
                try {
                    return Instant.parse(value.toString());
                } catch (Exception exception) {
                    throw new CoercingParseValueException("DateTime value is invalid", exception);
                }
            }

            @Override
            public Instant parseLiteral(final Object value) throws CoercingParseLiteralException {
                if (value instanceof StringValue stringValue) {
                    try {
                        return Instant.parse(stringValue.getValue());
                    } catch (Exception exception) {
                        throw new CoercingParseLiteralException("DateTime literal is invalid", exception);
                    }
                }
                throw new CoercingParseLiteralException("DateTime literal must be a string");
            }
        }).build();
    }

    private GraphQLScalarType longScalar() {
        return GraphQLScalarType.newScalar().name("Long").coercing(new Coercing<Long, Long>() {
            @Override
            public Long serialize(final Object value) throws CoercingSerializeException {
                try {
                    return Long.valueOf(value.toString());
                } catch (Exception exception) {
                    throw new CoercingSerializeException("Long value could not be serialized", exception);
                }
            }

            @Override
            public Long parseValue(final Object value) throws CoercingParseValueException {
                try {
                    return Long.valueOf(value.toString());
                } catch (Exception exception) {
                    throw new CoercingParseValueException("Long value is invalid", exception);
                }
            }

            @Override
            public Long parseLiteral(final Object value) throws CoercingParseLiteralException {
                if (value instanceof IntValue integer) {
                    return integer.getValue().longValueExact();
                }
                throw new CoercingParseLiteralException("Long literal must be an integer");
            }
        }).build();
    }
}
