package com.tidemall.cart.infra;

import com.tidemall.cart.domain.CartItem;
import com.tidemall.cart.domain.CartRepository;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface JpaCartRepository extends JpaRepository<CartItem, UUID>, CartRepository {

    @Override
    List<CartItem> findByBuyerIdOrderByCreatedAtDesc(UUID buyerId);

    @Override
    Optional<CartItem> findByIdAndBuyerId(UUID id, UUID buyerId);

    @Override
    Optional<CartItem> findByBuyerIdAndSkuId(UUID buyerId, UUID skuId);
}
