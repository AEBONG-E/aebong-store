package com.aebong.store.service.product;

import com.aebong.store.common.enums.CustomErrorType;
import com.aebong.store.common.enums.product.ContentType;
import com.aebong.store.common.enums.product.DiscountType;
import com.aebong.store.common.enums.product.ImageType;
import com.aebong.store.common.enums.product.ProductType;
import com.aebong.store.common.exceptions.ProductApplicationException;
import com.aebong.store.controller.product.req.ProductImageRequest;
import com.aebong.store.controller.product.req.ProductModifyRequest;
import com.aebong.store.controller.product.req.ProductPriceRequest;
import com.aebong.store.controller.product.req.ProductRegisterRequest;
import com.aebong.store.domain.entity.product.ProductEntity;
import com.aebong.store.domain.repository.product.ProductRepository;
import com.aebong.store.service.product.dto.ProductGetInfo;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 상품 소프트 삭제 통합 테스트 (#39).
 * repository 를 mock 하지 않고 H2(test 프로필) 에 실제로 저장해 삭제 후 조회/수정 동작을 확인한다.
 * #62 이후 관리자 목록/단건 조회는 삭제 상품도 isDeleted=true 로 반환하고, 수정/삭제는 계속 거절한다.
 */
@ActiveProfiles("test")
@Transactional
@SpringBootTest
class ProductDeleteIntegrationTest {

    @Autowired private ProductService service;
    @Autowired private ProductRepository productRepository;
    @Autowired private EntityManager em;

    @Test
    void 상품삭제_정상_행은_남고_삭제여부만_Y로_바뀐다() {

        // given
        Long productId = register("DEL0000001", "삭제테스트_상품_1");

        // when
        service.deleteProduct(productId);
        flushAndClear();

        // then
        ProductEntity product = productRepository.findById(productId).orElseThrow();
        assertThat(product.getIsDeleted()).isTrue();

    }

    @Test
    void 상품삭제_후_단건조회는_삭제여부_true로_반환된다() {

        // given
        Long productId = register("DEL0000002", "삭제테스트_상품_2");

        // when
        service.deleteProduct(productId);
        flushAndClear();

        // then (#62: 관리자 조회는 삭제 상품도 반환한다)
        ProductGetInfo product = service.getProduct(productId);
        assertThat(product.getProductId()).isEqualTo(productId);
        assertThat(product.getIsDeleted()).isTrue();

    }

    @Test
    void 삭제안된_상품_단건조회는_삭제여부_false() {

        // given
        Long productId = register("DEL0000008", "삭제테스트_상품_8");

        // when
        ProductGetInfo product = service.getProduct(productId);

        // then
        assertThat(product.getIsDeleted()).isFalse();

    }

    @Test
    void 없는상품_단건조회는_상품없음_오류() {
        assertNotFound(() -> service.getProduct(999_999L));
    }

    @Test
    void 상품삭제_후_목록조회에_삭제여부_true로_포함된다() {

        // given
        Long deletedId = register("DEL0000003", "삭제테스트_상품_3");
        Long aliveId = register("DEL0000004", "삭제테스트_상품_4");

        // when
        service.deleteProduct(deletedId);
        flushAndClear();

        // then (#62: 관리자 목록은 삭제 상품도 삭제 여부와 함께 보여 준다)
        Map<Long, Boolean> deletedById = service.getProducts(PageRequest.of(0, 20)).getContent().stream()
                .collect(Collectors.toMap(ProductGetInfo::getProductId, ProductGetInfo::getIsDeleted, (a, b) -> a));
        assertThat(deletedById).containsEntry(deletedId, Boolean.TRUE);
        assertThat(deletedById).containsEntry(aliveId, Boolean.FALSE);

    }

    @Test
    void 상품삭제_후_수정은_상품없음_오류() {

        // given
        Long productId = register("DEL0000005", "삭제테스트_상품_5");
        Long priceId = productRepository.findById(productId).orElseThrow().getPrices().get(0).getId();
        flushAndClear();

        // when
        service.deleteProduct(productId);
        flushAndClear();

        // then
        assertNotFound(() -> service.modifyProduct(productId, modifyRequest(productId, priceId)));

    }

    @Test
    void 상품삭제_반복요청은_상품없음_오류() {

        // given
        Long productId = register("DEL0000006", "삭제테스트_상품_6");
        service.deleteProduct(productId);
        flushAndClear();

        // when & then
        assertNotFound(() -> service.deleteProduct(productId));

    }

    @Test
    void 상품삭제_없는상품은_상품없음_오류() {
        assertNotFound(() -> service.deleteProduct(999_999L));
    }

    @Test
    void 상품삭제_후_같은_상품코드로_재등록은_중복_오류() {

        // given
        Long productId = register("DEL0000007", "삭제테스트_상품_7");
        service.deleteProduct(productId);
        flushAndClear();

        // when & then
        assertThatThrownBy(() -> service.registerProduct(registerRequest("DEL0000007", "삭제테스트_상품_7_재등록")))
                .isInstanceOf(ProductApplicationException.class)
                .hasMessage("DEL0000007 already exists productCode");

    }

    private void assertNotFound(Runnable action) {
        assertThatThrownBy(action::run)
                .isInstanceOf(ProductApplicationException.class)
                .hasMessage(CustomErrorType.NOT_FOUND_PRODUCT.getMessage())
                .extracting("errorType")
                .isEqualTo(CustomErrorType.NOT_FOUND_PRODUCT);
        // NOT_FOUND_PRODUCT 는 409 CONFLICT 로 응답된다
        assertThat(CustomErrorType.NOT_FOUND_PRODUCT.getStatus()).isEqualTo(HttpStatus.CONFLICT);
    }

    private void flushAndClear() {
        em.flush();
        em.clear();
    }

    private Long register(String productCode, String productName) {
        service.registerProduct(registerRequest(productCode, productName));
        flushAndClear();
        return productRepository.findAll().stream()
                .filter(p -> productCode.equals(p.getProductCode()))
                .findFirst()
                .orElseThrow()
                .getId();
    }

    private ProductRegisterRequest registerRequest(String productCode, String productName) {
        return ProductRegisterRequest.builder()
                .productCode(productCode)
                .productType(ProductType.STANDARD)
                .productName(productName)
                .productEnglishName("DELETE_TEST")
                .productShortName("DELETE_TEST")
                .basicDescription("삭제 테스트 상품입니다.")
                .detailDescription("삭제 테스트 상품입니다.")
                .manufacturerCountry("대한민국")
                .releaseDatetime(LocalDateTime.now())
                .price(priceRequest(null))
                .imageList(List.of(imageRequest(null)))
                .build();
    }

    private ProductModifyRequest modifyRequest(Long productId, Long priceId) {
        return ProductModifyRequest.builder()
                .productId(productId)
                .productDetailId(0L)
                .productCode("DEL9999999")
                .productType(ProductType.STANDARD)
                .productName("삭제테스트_수정")
                .productEnglishName("DELETE_TEST")
                .productShortName("DELETE_TEST")
                .basicDescription("삭제 테스트 상품입니다.")
                .detailDescription("삭제 테스트 상품입니다.")
                .manufacturerCountry("대한민국")
                .releaseDatetime(LocalDateTime.now())
                .price(priceRequest(priceId))
                .imageList(List.of(imageRequest(0L)))
                .build();
    }

    private ProductPriceRequest priceRequest(Long priceId) {
        return ProductPriceRequest.builder()
                .priceId(priceId)
                .applyStartDate(LocalDate.now())
                .applyEndDate(LocalDate.of(9999, 12, 31))
                .salesAmount(BigDecimal.valueOf(10000))
                .purchaseAmount(BigDecimal.valueOf(9000))
                .discountType(DiscountType.NONE)
                .discountAmount(BigDecimal.ZERO)
                .discount(0L)
                .build();
    }

    private ProductImageRequest imageRequest(Long imageId) {
        return ProductImageRequest.builder()
                .imageId(imageId)
                .adminImageFileName("DELETE_TEST.png")
                .originalImageFileName("DELETE_TEST.png")
                .imageFileName("DELETE_TEST.png")
                .imageFileUrl("/static/images/DELETE_TEST.png")
                .imageType(ImageType.FILE)
                .contentType(ContentType.IMAGE)
                .width(500)
                .height(500)
                .fileSize(1024)
                .build();
    }

}
