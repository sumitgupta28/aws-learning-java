package com.company.orderplatform.order.visitor;

import com.company.orderplatform.order.domain.OrderBundle;
import com.company.orderplatform.order.domain.OrderLineComponent;
import com.company.orderplatform.order.domain.OrderLineItem;
import java.util.ArrayDeque;
import java.util.Collections;
import java.util.Deque;
import java.util.Iterator;
import java.util.List;
import java.util.NoSuchElementException;

/**
 * Depth-first iterator for composite order trees.
 */
public final class OrderTreeIterator implements Iterator<OrderLineComponent> {

    private final Deque<OrderLineComponent> pending = new ArrayDeque<>();

    /**
     * Creates an iterator rooted at a component.
     *
     * @param root root component
     */
    public OrderTreeIterator(final OrderLineComponent root) {
        pending.push(root);
    }

    @Override
    public boolean hasNext() {
        return !pending.isEmpty();
    }

    @Override
    public OrderLineComponent next() {
        if (!hasNext()) {
            throw new NoSuchElementException();
        }
        final OrderLineComponent component = pending.pop();
        if (component instanceof OrderBundle bundle) {
            final List<OrderLineComponent> children = bundle.children();
            for (int index = children.size() - 1; index >= 0; index--) {
                pending.push(children.get(index));
            }
        }
        return component;
    }
}
