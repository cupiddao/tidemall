package com.tidemall.app.merchant.web;

import com.tidemall.common.core.PageResult;
import com.tidemall.fulfillment.api.FulfillmentApi;
import com.tidemall.order.api.OrderApi;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class OrderControllerTest {

    private static final UUID MERCHANT_ID = UUID.randomUUID();
    private static final String HEADER = MERCHANT_ID.toString();

    @Mock
    private OrderApi orderApi;

    @Mock
    private FulfillmentApi fulfillmentApi;

    @Mock
    private MerchantScope merchantScope;

    private OrderController controller;

    @BeforeEach
    void setUp() {
        controller = new OrderController(orderApi, fulfillmentApi, merchantScope);
        when(merchantScope.require(HEADER)).thenReturn(MERCHANT_ID);
    }

    @Test
    void listForwardsOrderNoAndPaging() {
        OrderApi.OrderSummary summary = new OrderApi.OrderSummary(UUID.randomUUID(), "TM123", MERCHANT_ID,
                "PAID", 1_000L, 2, Instant.now().plusSeconds(900), Instant.now());
        when(orderApi.listMerchant(MERCHANT_ID, "PAID", "TM123", 2, 10))
                .thenReturn(new PageResult<>(List.of(summary), 2, 10, 11));

        var response = controller.list(HEADER, "PAID", "TM123", 2, 10);

        assertThat(response.data().items()).singleElement()
                .extracting(OrderApi.OrderSummary::orderNo).isEqualTo("TM123");
        assertThat(response.data().page()).isEqualTo(2);
        assertThat(response.data().size()).isEqualTo(10);
    }

    @Test
    void listWithoutOrderNoStillDelegates() {
        when(orderApi.listMerchant(MERCHANT_ID, null, null, 1, 20))
                .thenReturn(new PageResult<>(List.of(), 1, 20, 0));

        assertThat(controller.list(HEADER, null, null, 1, 20).data().items()).isEmpty();
        verify(orderApi).listMerchant(MERCHANT_ID, null, null, 1, 20);
    }

    @Test
    void shipmentIsNullWhenOrderNotShippedYet() {
        when(fulfillmentApi.findForMerchant(MERCHANT_ID, "TM123")).thenReturn(Optional.empty());

        assertThat(controller.shipment(HEADER, "TM123").data()).isNull();
    }

    @Test
    void shipmentIsReturnedWhenShipped() {
        FulfillmentApi.ShipmentView view = new FulfillmentApi.ShipmentView(UUID.randomUUID(), "SH1",
                UUID.randomUUID(), MERCHANT_ID, "SF", "SF123", "SHIPPED", Instant.now(), null);
        when(fulfillmentApi.findForMerchant(MERCHANT_ID, "TM123")).thenReturn(Optional.of(view));

        assertThat(controller.shipment(HEADER, "TM123").data()).isEqualTo(view);
    }
}
