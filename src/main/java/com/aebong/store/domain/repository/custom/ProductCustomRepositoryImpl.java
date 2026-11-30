package com.aebong.store.domain.repository.custom;

import com.aebong.store.controller.product.res.ProductImageResponse;
import com.aebong.store.controller.product.res.ProductPriceResponse;
import com.aebong.store.domain.entity.product.ProductEntity;
import com.aebong.store.service.product.dto.ProductGetInfo;
import com.querydsl.core.types.Projections;
import com.querydsl.core.types.dsl.BooleanExpression;
import com.querydsl.jpa.JPAExpressions;
import com.querydsl.jpa.impl.JPAQuery;
import com.querydsl.jpa.impl.JPAQueryFactory;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.support.PageableExecutionUtils;
import org.springframework.stereotype.Repository;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

import static com.aebong.store.domain.entity.product.QImageEntity.imageEntity;
import static com.aebong.store.domain.entity.product.QPriceEntity.priceEntity;
import static com.aebong.store.domain.entity.product.QProductDetailEntity.productDetailEntity;
import static com.aebong.store.domain.entity.product.QProductEntity.productEntity;

@RequiredArgsConstructor
@Repository
public class ProductCustomRepositoryImpl implements ProductCustomRepository {

    private final JPAQueryFactory queryFactory;

    @Override
    public Optional<ProductEntity> findByProductId(Long productId) {

        JPAQuery<ProductEntity> query = queryFactory
                .select(productEntity)
                .from(productEntity)
                .join(productEntity.productDetail, productDetailEntity).fetchJoin()
                .where(productEntity.id.eq(productId),
                       productEntity.isDeleted.eq(Boolean.FALSE));

        return Optional.ofNullable(query.fetchOne());
    }

    @Override
    public Optional<ProductEntity> findByProductIdIncludingDeleted(Long productId) {

        JPAQuery<ProductEntity> query = queryFactory
                .select(productEntity)
                .from(productEntity)
                .join(productEntity.productDetail, productDetailEntity).fetchJoin()
                .where(productEntity.id.eq(productId));

        return Optional.ofNullable(query.fetchOne());
    }

    @Override
    public Page<ProductGetInfo> findAllProducts(Pageable pageable) {

        List<ProductGetInfo> products = queryFactory
                .select(Projections.fields(ProductGetInfo.class,
                                                productEntity.id.as("productId"),
                                                productDetailEntity.id.as("productDetailId"),
                                                productEntity.productCode,
                                                productEntity.productType,
                                                productDetailEntity.productName,
                                                productDetailEntity.productEnglishName,
                                                productDetailEntity.productShortName,
                                                productDetailEntity.basicDescription,
                                                productDetailEntity.detailDescription,
                                                productDetailEntity.manufacturerCountry,
                                                productDetailEntity.releaseDatetime,
                                                productEntity.isDeleted

                ))
                .from(productEntity)
                .join(productDetailEntity).on(productDetailEntity.product.eq(productEntity))
                .where(hasPriceAndImage())
                .orderBy(productDetailEntity.releaseDatetime.desc(), productEntity.id.desc())
                .offset(pageable.getOffset())
                .limit(pageable.getPageSize())
                .fetch();

        // 가격/이미지를 같은 쿼리에서 join 하면 상품 행이 늘어나 페이지 건수가 틀어지므로 (#58) 페이지 상품 기준으로 따로 조회해 객체로 담는다 (#56)
        List<Long> productIds = products.stream().map(ProductGetInfo::getProductId).toList();
        Map<Long, List<ProductPriceResponse>> pricesByProductId = findPrices(productIds);
        Map<Long, List<ProductImageResponse>> imagesByProductId = findImages(productIds);

        List<ProductGetInfo> content = products.stream()
                .map(product -> ProductGetInfo.builder()
                        .productId(product.getProductId())
                        .productDetailId(product.getProductDetailId())
                        .productCode(product.getProductCode())
                        .productType(product.getProductType())
                        .productName(product.getProductName())
                        .productEnglishName(product.getProductEnglishName())
                        .productShortName(product.getProductShortName())
                        .basicDescription(product.getBasicDescription())
                        .detailDescription(product.getDetailDescription())
                        .manufacturerCountry(product.getManufacturerCountry())
                        .releaseDatetime(product.getReleaseDatetime())
                        .priceList(pricesByProductId.getOrDefault(product.getProductId(), new ArrayList<>()))
                        .imageList(imagesByProductId.getOrDefault(product.getProductId(), new ArrayList<>()))
                        .isDeleted(product.getIsDeleted())
                        .build())
                .toList();

        JPAQuery<Long> countQuery = queryFactory
                .select(productEntity.count())
                .from(productEntity)
                .join(productDetailEntity).on(productDetailEntity.product.eq(productEntity))
                .where(hasPriceAndImage());

        return PageableExecutionUtils.getPage(content, pageable, countQuery::fetchOne);

    }

    /** 기존 목록과 같게 가격과 이미지가 모두 있는 상품만 대상으로 한다 */
    private BooleanExpression hasPriceAndImage() {
        return JPAExpressions.selectOne().from(priceEntity).where(priceEntity.product.eq(productEntity)).exists()
                .and(JPAExpressions.selectOne().from(imageEntity).where(imageEntity.product.eq(productEntity)).exists());
    }

    private Map<Long, List<ProductPriceResponse>> findPrices(List<Long> productIds) {
        if (productIds.isEmpty()) return new HashMap<>();

        return queryFactory
                .select(priceEntity.product.id,
                        Projections.constructor(ProductPriceResponse.class,
                                                priceEntity.id,
                                                priceEntity.applyStartDate,
                                                priceEntity.applyEndDate,
                                                priceEntity.salesAmount,
                                                priceEntity.purchaseAmount,
                                                priceEntity.discountType,
                                                priceEntity.discountAmount,
                                                priceEntity.discount))
                .from(priceEntity)
                .where(priceEntity.product.id.in(productIds))
                .orderBy(priceEntity.id.asc())
                .fetch()
                .stream()
                .collect(Collectors.groupingBy(tuple -> tuple.get(0, Long.class),
                                               Collectors.mapping(tuple -> tuple.get(1, ProductPriceResponse.class), Collectors.toList())));
    }

    private Map<Long, List<ProductImageResponse>> findImages(List<Long> productIds) {
        if (productIds.isEmpty()) return new HashMap<>();

        return queryFactory
                .select(imageEntity.product.id,
                        Projections.constructor(ProductImageResponse.class,
                                                imageEntity.id,
                                                imageEntity.adminImageFileName,
                                                imageEntity.originalImageFileName,
                                                imageEntity.imageFileName,
                                                imageEntity.imageFileUrl,
                                                imageEntity.imageType,
                                                imageEntity.contentType,
                                                imageEntity.width,
                                                imageEntity.height,
                                                imageEntity.fileSize))
                .from(imageEntity)
                .where(imageEntity.product.id.in(productIds))
                .orderBy(imageEntity.id.asc())
                .fetch()
                .stream()
                .collect(Collectors.groupingBy(tuple -> tuple.get(0, Long.class),
                                               Collectors.mapping(tuple -> tuple.get(1, ProductImageResponse.class), Collectors.toList())));
    }

}
