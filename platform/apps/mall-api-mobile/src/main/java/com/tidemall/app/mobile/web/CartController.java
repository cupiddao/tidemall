package com.tidemall.app.mobile.web;

import com.tidemall.cart.api.CartApi;
import com.tidemall.common.security.CurrentUser;
import com.tidemall.common.web.ApiResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/app/v1/cart")
public class CartController {

    private final CartApi cartApi;

    public CartController(CartApi cartApi) {
        this.cartApi = cartApi;
    }

    @GetMapping
    public ApiResponse<CartApi.CartView> get() {
        return ApiResponse.ok(cartApi.get(CurrentUser.requireId()));
    }

    @PostMapping
    public ApiResponse<CartApi.CartView> add(@Valid @RequestBody CartApi.AddItem command) {
        return ApiResponse.ok(cartApi.add(CurrentUser.requireId(), command));
    }

    @PutMapping("/items/{itemId}")
    public ApiResponse<CartApi.CartView> updateQuantity(@PathVariable UUID itemId,
                                                        @Valid @RequestBody UpdateQuantityRequest request) {
        return ApiResponse.ok(cartApi.updateQuantity(CurrentUser.requireId(), itemId, request.qty()));
    }

    @DeleteMapping("/items/{itemId}")
    public ApiResponse<CartApi.CartView> remove(@PathVariable UUID itemId) {
        return ApiResponse.ok(cartApi.remove(CurrentUser.requireId(), itemId));
    }

    @PutMapping("/items/{itemId}/selected")
    public ApiResponse<CartApi.CartView> select(@PathVariable UUID itemId,
                                                @RequestBody SelectRequest request) {
        return ApiResponse.ok(cartApi.select(CurrentUser.requireId(), itemId, request.selected()));
    }

    public record UpdateQuantityRequest(@Min(0) int qty) {
    }

    public record SelectRequest(boolean selected) {
    }
}
