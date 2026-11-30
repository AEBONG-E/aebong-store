package com.aebong.store.service.product;

import com.aebong.store.common.enums.product.ContentType;
import com.aebong.store.common.enums.product.DiscountType;
import com.aebong.store.common.enums.product.ImageType;
import com.aebong.store.common.enums.product.ProductType;
import com.aebong.store.controller.product.req.ProductImageRequest;
import com.aebong.store.controller.product.req.ProductPriceRequest;
import com.aebong.store.controller.product.req.ProductRegisterRequest;
import com.aebong.store.controller.product.res.ProductImageResponse;
import com.aebong.store.controller.product.res.ProductPriceResponse;
import com.aebong.store.domain.entity.product.ImageEntity;
import com.aebong.store.domain.entity.product.PriceEntity;
import com.aebong.store.domain.entity.product.ProductEntity;
import com.aebong.store.domain.repository.product.ImageRepository;
import com.aebong.store.domain.repository.product.PriceRepository;
import com.aebong.store.domain.repository.product.ProductRepository;
import com.aebong.store.service.product.dto.ProductGetInfo;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 상품 목록 조회 통합 테스트 (#56, #58).
 * H2(test 프로필) 에 실제로 저장한 뒤 목록 응답의 가격/이미지 형태와 페이지 건수를 확인한다.
 */
@ActiveProfiles("test")
@Transactional
@AutoConfigureMockMvc
@SpringBootTest
class ProductListIntegrationTest {

    @Autowired private ProductService service;
    @Autowired private ProductRepository productRepository;
    @Autowired private PriceRepository priceRepository;
    @Autowired private ImageRepository imageRepository;
    @Autowired private EntityManager em;
    @Autowired private MockMvc mockMvc;

    @Test
    void 목록조회_가격과_이미지는_객체로_반환된다() {

        // given
        Long productId = register("LIST000001", "목록테스트_상품_1", LocalDateTime.now());

        // when
        ProductGetInfo product = service.getProducts(PageRequest.of(0, 20)).getContent().stream()
                .filter(p -> productId.equals(p.getProductId()))
                .findFirst()
                .orElseThrow();

        // then (#56: 값 배열이 아니라 가격/이미지 객체여야 한다)
        List<Object> prices = new ArrayList<>(product.getPriceList());
        List<Object> images = new ArrayList<>(product.getImageList());
        assertThat(prices).hasSize(1);
        assertThat(prices.get(0)).isInstanceOf(ProductPriceResponse.class);
        assertThat(((ProductPriceResponse) prices.get(0)).getSalesAmount()).isEqualByComparingTo("10000");
        assertThat(images).hasSize(1);
        assertThat(images.get(0)).isInstanceOf(ProductImageResponse.class);
        assertThat(((ProductImageResponse) images.get(0)).getImageFileName()).isEqualTo("LIST_TEST.png");

    }

    @Test
    void 목록API_판매가는_가격객체의_salesAmount로_내려간다() throws Exception {

        // given
        register("LIST000002", "목록테스트_상품_2", LocalDateTime.now());

        // when & then (#56: 화면은 priceList[0].salesAmount 를 판매가로 표시한다)
        mockMvc.perform(post("/api/v1/products/paging?page=0&size=20")
                                .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content[0].productCode").value("LIST000002"))
                .andExpect(jsonPath("$.data.content[0].priceList[0].salesAmount").value(10000))
                .andExpect(jsonPath("$.data.content[0].imageList[0].imageFileName").value("LIST_TEST.png"));

    }

    @Test
    void 목록조회_가격과_이미지가_여러건이어도_페이지_건수가_맞다() {

        // given: 3 상품 중 가장 최근 상품에 가격 2건, 이미지 2건
        LocalDateTime now = LocalDateTime.now();
        Long multiId = register("LIST000003", "목록테스트_상품_3", now);
        Long secondId = register("LIST000004", "목록테스트_상품_4", now.minusDays(1));
        Long thirdId = register("LIST000005", "목록테스트_상품_5", now.minusDays(2));
        addPriceAndImage(multiId);

        // when
        Page<ProductGetInfo> first = service.getProducts(PageRequest.of(0, 2));
        Page<ProductGetInfo> second = service.getProducts(PageRequest.of(1, 2));

        // then (#58: 상품 기준으로 offset/limit 과 count 가 적용되어야 한다)
        assertThat(first.getTotalElements()).isEqualTo(3);
        assertThat(first.getTotalPages()).isEqualTo(2);
        assertThat(first.getContent()).extracting(ProductGetInfo::getProductId).containsExactly(multiId, secondId);
        assertThat(first.getContent().get(0).getPriceList()).hasSize(2);
        assertThat(first.getContent().get(0).getImageList()).hasSize(2);

        assertThat(second.getTotalElements()).isEqualTo(3);
        assertThat(second.getContent()).extracting(ProductGetInfo::getProductId).containsExactly(thirdId);

    }

    @Test
    void 목록조회_삭제상품도_삭제여부와_함께_페이지에_포함된다() {

        // given
        LocalDateTime now = LocalDateTime.now();
        Long deletedId = register("LIST000006", "목록테스트_상품_6", now);
        Long aliveId = register("LIST000007", "목록테스트_상품_7", now.minusDays(1));
        service.deleteProduct(deletedId);
        flushAndClear();

        // when
        Page<ProductGetInfo> page = service.getProducts(PageRequest.of(0, 1));

        // then (#62 정책 유지)
        assertThat(page.getTotalElements()).isEqualTo(2);
        assertThat(page.getContent()).extracting(ProductGetInfo::getProductId).containsExactly(deletedId);
        assertThat(page.getContent().get(0).getIsDeleted()).isTrue();
        assertThat(service.getProducts(PageRequest.of(1, 1)).getContent())
                .extracting(ProductGetInfo::getProductId).containsExactly(aliveId);

    }

    private void addPriceAndImage(Long productId) {
        ProductEntity product = productRepository.findById(productId).orElseThrow();
        priceRepository.save(PriceEntity.builder()
                                     .product(product)
                                     .applyStartDate(LocalDate.now())
                                     .applyEndDate(LocalDate.of(9999, 12, 31))
                                     .salesAmount(BigDecimal.valueOf(20000))
                                     .purchaseAmount(BigDecimal.valueOf(18000))
                                     .discountType(DiscountType.NONE)
                                     .discountAmount(BigDecimal.ZERO)
                                     .discount(0L)
                                     .build());
        imageRepository.save(ImageEntity.builder()
                                     .product(product)
                                     .adminImageFileName("LIST_TEST_2.png")
                                     .originalImageFileName("LIST_TEST_2.png")
                                     .imageFileName("LIST_TEST_2.png")
                                     .imageFileUrl("/static/images/LIST_TEST_2.png")
                                     .imageType(ImageType.FILE)
                                     .contentType(ContentType.IMAGE)
                                     .width(500)
                                     .height(500)
                                     .fileSize(1024)
                                     .build());
        flushAndClear();
    }

    private void flushAndClear() {
        em.flush();
        em.clear();
    }

    private Long register(String productCode, String productName, LocalDateTime releaseDatetime) {
        service.registerProduct(registerRequest(productCode, productName, releaseDatetime));
        flushAndClear();
        return productRepository.findAll().stream()
                .filter(p -> productCode.equals(p.getProductCode()))
                .findFirst()
                .orElseThrow()
                .getId();
    }

    private ProductRegisterRequest registerRequest(String productCode, String productName, LocalDateTime releaseDatetime) {
        return ProductRegisterRequest.builder()
                .productCode(productCode)
                .productType(ProductType.STANDARD)
                .productName(productName)
                .productEnglishName("LIST_TEST")
                .productShortName("LIST_TEST")
                .basicDescription("목록 테스트 상품입니다.")
                .detailDescription("목록 테스트 상품입니다.")
                .manufacturerCountry("대한민국")
                .releaseDatetime(releaseDatetime)
                .price(ProductPriceRequest.builder()
                               .applyStartDate(LocalDate.now())
                               .applyEndDate(LocalDate.of(9999, 12, 31))
                               .salesAmount(BigDecimal.valueOf(10000))
                               .purchaseAmount(BigDecimal.valueOf(9000))
                               .discountType(DiscountType.NONE)
                               .discountAmount(BigDecimal.ZERO)
                               .discount(0L)
                               .build())
                .imageList(List.of(ProductImageRequest.builder()
                                           .adminImageFileName("LIST_TEST.png")
                                           .originalImageFileName("LIST_TEST.png")
                                           .imageFileName("LIST_TEST.png")
                                           .imageFileUrl("/static/images/LIST_TEST.png")
                                           .imageType(ImageType.FILE)
                                           .contentType(ContentType.IMAGE)
                                           .width(500)
                                           .height(500)
                                           .fileSize(1024)
                                           .build()))
                .build();
    }

}
