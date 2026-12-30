package com.company.orderplatform.order.command;

/**
 * Encapsulates a checkout operation and its compensation.
 *
 * @param <T> execution result
 */
public interface OrderCommand<T> {

    /**
     * Executes the operation.
     *
     * @return operation result
     */
    T execute();

    /**
     * Reverses a successfully executed operation.
     */
    void undo();
}
