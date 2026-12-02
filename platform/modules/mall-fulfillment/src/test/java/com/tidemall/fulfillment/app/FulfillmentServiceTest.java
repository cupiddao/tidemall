package com.tidemall.fulfillment.app;

import com.tidemall.common.core.BizException;
import com.tidemall.fulfillment.api.FulfillmentApi;
import com.tidemall.fulfillment.domain.Shipment;
import com.tidemall.fulfillment.domain.ShipmentRepository;
import com.tidemall.fulfillment.domain.ShipmentStatus;
import com.tidemall.order.api.OrderApi;
import com.tidemall.order.api.OrderErrorCode;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class FulfillmentServiceTest {

    @Mock
    private ShipmentRepository shipments;

    @Mock
    private OrderApi orderApi;

    @Test
    void shipAdvancesOrderAndPersistsTracking() {
        UUID merchantId = UUID.randomUUID();
        OrderApi.OrderView order = order("PAID");
        when(orderApi.getForMerchant(merchantId, "TM1")).thenReturn(order);
        when(shipments.findByOrderId(order.id())).thenReturn(Optional.empty());
        when(orderApi.ship(merchantId, "TM1")).thenReturn(order);
        when(shipments.save(any(Shipment.class))).thenAnswer(inv -> inv.getArgument(0));

        FulfillmentService service = new FulfillmentService(shipments, orderApi);
        var view = service.ship(merchantId, "TM1", "SF", "SF123");

        assertThat(view.status()).isEqualTo("SHIPPED");
        assertThat(view.trackingNo()).isEqualTo("SF123");
        verify(orderApi).ship(merchantId, "TM1");
    }

    @Test
    void shipIsIdempotentWhenShipmentExists() {
        UUID merchantId = UUID.randomUUID();
        OrderApi.OrderView order = order("PAID");
        Shipment existing = Shipment.create("SH1", order.id(), merchantId, "SF", "SF123");
        when(orderApi.getForMerchant(merchantId, "TM1")).thenReturn(order);
        when(shipments.findByOrderId(order.id())).thenReturn(Optional.of(existing));

        FulfillmentService service = new FulfillmentService(shipments, orderApi);
        assertThat(service.ship(merchantId, "TM1", "YTO", "YT999").shipmentNo()).isEqualTo("SH1");
        verify(orderApi, never()).ship(any(), any());
    }

    @Test
    void autoCompleteCompletesDueShipments() {
        Shipment shipment = Shipment.create("SH1", UUID.randomUUID(), UUID.randomUUID(), "SF", "SF123");
        when(shipments.findByStatusAndShippedAtBeforeOrderByShippedAtAsc(
                any(), any(), any())).thenReturn(List.of(shipment));
        when(shipments.save(any(Shipment.class))).thenAnswer(inv -> inv.getArgument(0));

        FulfillmentService service = new FulfillmentService(shipments, orderApi);
        int completed = service.autoComplete(Instant.now(), 10);

        assertThat(completed).isEqualTo(1);
        verify(orderApi).completeBySystem(shipment.getOrderId());
        assertThat(shipment.getStatus()).isEqualTo(ShipmentStatus.DELIVERED);
    }

    @Test
    void findForMerchantReturnsShipmentForOwnedOrder() {
        UUID merchantId = UUID.randomUUID();
        OrderApi.OrderView order = order("SHIPPED");
        Shipment shipment = Shipment.create("SH1", order.id(), merchantId, "SF", "SF123");
        when(orderApi.getForMerchant(merchantId, "TM1")).thenReturn(order);
        when(shipments.findByOrderId(order.id())).thenReturn(Optional.of(shipment));

        FulfillmentService service = new FulfillmentService(shipments, orderApi);
        Optional<FulfillmentApi.ShipmentView> view = service.findForMerchant(merchantId, "TM1");

        assertThat(view).isPresent();
        assertThat(view.get().trackingNo()).isEqualTo("SF123");
        assertThat(view.get().merchantId()).isEqualTo(merchantId);
    }

    @Test
    void findForMerchantIsEmptyWhenOrderNotShippedYet() {
        UUID merchantId = UUID.randomUUID();
        OrderApi.OrderView order = order("PAID");
        when(orderApi.getForMerchant(merchantId, "TM1")).thenReturn(order);
        when(shipments.findByOrderId(order.id())).thenReturn(Optional.empty());

        FulfillmentService service = new FulfillmentService(shipments, orderApi);

        assertThat(service.findForMerchant(merchantId, "TM1")).isEmpty();
    }

    @Test
    void findForMerchantHidesShipmentOfAnotherMerchant() {
        UUID merchantId = UUID.randomUUID();
        when(orderApi.getForMerchant(merchantId, "TM1"))
                .thenThrow(new BizException(OrderErrorCode.ORDER_NOT_FOUND, "order not found"));

        FulfillmentService service = new FulfillmentService(shipments, orderApi);

        assertThatThrownBy(() -> service.findForMerchant(merchantId, "TM1"))
                .isInstanceOf(BizException.class)
                .extracting(ex -> ((BizException) ex).errorCode())
                .isEqualTo(OrderErrorCode.ORDER_NOT_FOUND);
        verifyNoInteractions(shipments);
    }

    private static OrderApi.OrderView order(String status) {
        return new OrderApi.OrderView(UUID.randomUUID(), "TM1", UUID.randomUUID(), UUID.randomUUID(), status,
                "USDT", 100L, 0, 0, 100L, 5L, Map.of(), null, Instant.now().plusSeconds(900),
                null, Instant.now(), List.of());
    }
}
