package com.tidemall.app.mobile.web;

import com.tidemall.merchant.api.MerchantApi;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MerchantApplicationControllerTest {

    private static final UUID USER_ID = UUID.randomUUID();

    @Mock
    private MerchantApi merchantApi;

    private MerchantApplicationController controller;

    @BeforeEach
    void setUp() {
        controller = new MerchantApplicationController(merchantApi);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(USER_ID.toString(), "", List.of()));
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void returnsNullWhenUserHasNoApplication() {
        when(merchantApi.findByOwner(USER_ID)).thenReturn(Optional.empty());

        assertThat(controller.mine().data()).isNull();
    }

    @Test
    void mapsApplicationRequestToMerchantCommand() {
        MerchantApi.MerchantView view = new MerchantApi.MerchantView(UUID.randomUUID(), USER_ID, "Tide Shop",
                "tide-shop", "INDIVIDUAL", "PENDING", 500,
                "0x0000000000000000000000000000000000000001", "Alice", "10086", null,
                Instant.now(), Instant.now());
        when(merchantApi.apply(eq(USER_ID), any())).thenReturn(view);

        MerchantApplicationController.ApplyRequest request = new MerchantApplicationController.ApplyRequest(
                "Tide Shop", "tide-shop", "INDIVIDUAL",
                "0x0000000000000000000000000000000000000001", "Alice", "10086", Map.of("licenseNo", "X1"));

        assertThat(controller.apply(request).data()).isEqualTo(view);

        ArgumentCaptor<MerchantApi.ApplyCommand> command = ArgumentCaptor.forClass(MerchantApi.ApplyCommand.class);
        verify(merchantApi).apply(eq(USER_ID), command.capture());
        assertThat(command.getValue().name()).isEqualTo("Tide Shop");
        assertThat(command.getValue().kyc()).containsEntry("licenseNo", "X1");
    }
}
