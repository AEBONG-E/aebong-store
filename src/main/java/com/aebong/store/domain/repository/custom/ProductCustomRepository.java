package com.aebong.store.domain.repository.custom;

import com.aebong.store.domain.entity.product.ProductEntity;
import com.aebong.store.service.product.dto.ProductGetInfo;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.util.Optional;

public interface ProductCustomRepository {

    Optional<ProductEntity> findByProductId(Long productId);

    /** 관리자 조회용. 삭제(소프트 삭제)된 상품도 포함한다 (#62) */
    Optional<ProductEntity> findByProductIdIncludingDeleted(Long productId);

    Page<ProductGetInfo> findAllProducts(Pageable pageable);

}
