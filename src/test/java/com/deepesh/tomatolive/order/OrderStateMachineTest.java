package com.deepesh.tomatolive.order;

import com.deepesh.tomatolive.order.enums.OrderStatus;
import com.deepesh.tomatolive.order.service.OrderStateMachine;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class OrderStateMachineTest {

    @Test
    void allowsOnlyDocumentedForwardTransitionsAndCancellations() {
        assertThat(OrderStateMachine.canTransition(OrderStatus.PAYMENT_PENDING, OrderStatus.PLACED)).isTrue();
        assertThat(OrderStateMachine.canTransition(OrderStatus.PLACED, OrderStatus.ACCEPTED)).isTrue();
        assertThat(OrderStateMachine.canTransition(OrderStatus.ACCEPTED, OrderStatus.READY)).isTrue();
        assertThat(OrderStateMachine.canTransition(OrderStatus.READY, OrderStatus.PICKED_UP)).isTrue();
        assertThat(OrderStateMachine.canTransition(OrderStatus.PICKED_UP, OrderStatus.DELIVERED)).isTrue();

        assertThat(OrderStateMachine.canTransition(OrderStatus.PAYMENT_PENDING, OrderStatus.CANCELLED)).isTrue();
        assertThat(OrderStateMachine.canTransition(OrderStatus.PLACED, OrderStatus.CANCELLED)).isTrue();
        assertThat(OrderStateMachine.canTransition(OrderStatus.ACCEPTED, OrderStatus.CANCELLED)).isTrue();
        assertThat(OrderStateMachine.canTransition(OrderStatus.READY, OrderStatus.CANCELLED)).isTrue();

        assertThat(OrderStateMachine.canTransition(OrderStatus.PAYMENT_PENDING, OrderStatus.ACCEPTED)).isFalse();
        assertThat(OrderStateMachine.canTransition(OrderStatus.PLACED, OrderStatus.READY)).isFalse();
        assertThat(OrderStateMachine.canTransition(OrderStatus.READY, OrderStatus.ACCEPTED)).isFalse();
        assertThat(OrderStateMachine.canTransition(OrderStatus.PICKED_UP, OrderStatus.CANCELLED)).isFalse();
        assertThat(OrderStateMachine.canTransition(OrderStatus.DELIVERED, OrderStatus.CANCELLED)).isFalse();
        assertThat(OrderStateMachine.canTransition(OrderStatus.CANCELLED, OrderStatus.PLACED)).isFalse();
        assertThat(OrderStateMachine.canTransition(OrderStatus.DELIVERED, OrderStatus.PICKED_UP)).isFalse();
        assertThat(OrderStateMachine.canTransition(OrderStatus.PLACED, OrderStatus.PLACED)).isFalse();
    }
}
