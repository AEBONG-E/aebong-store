/** product-modify.html */

$(document).ready(function () {

    const productId = $("#productModifyView").data("product-id");

    // 수정 API 는 imageList 가 비어 있으면 400 으로 응답하므로, 조회한 기존 이미지 정보를 그대로 다시 보낸다
    let loadedImageList = [];

    // 삭제된 상품이면 저장을 막는다 (#62)
    let isDeletedProduct = false;

    if (!productId) {
        showError("상품 ID가 없어 수정을 진행할 수 없습니다.");
        return;
    }

    loadProduct(productId);

    // ------------------- load product info -------------------

    function loadProduct(productId) {
        $.ajax({
            type: "GET",
            url: `/api/v1/products/${productId}`,
            contentType: "application/json; charset=utf-8",
            success: function (response) {
                if (response.code !== "SUCCESS" || !response.data) {
                    showError(response.message || "상품 조회 응답이 올바르지 않습니다.");
                    return;
                }
                // 삭제된 상품은 수정 API 가 거절하므로 폼을 보여 주지 않고 안내만 한다 (#62)
                if (response.data.isDeleted === true) {
                    isDeletedProduct = true;
                    showError("삭제된 상품은 수정할 수 없습니다.");
                    return;
                }
                renderForm(response.data);
                $("#form").removeClass("d-none");
            },
            error: function (jqXHR) {
                // 없는 상품은 NOT_FOUND_PRODUCT 로 응답하며, 이때는 폼을 보여 주지 않는다
                showError(resolveErrorMessage(jqXHR, "상품 조회 중 오류가 발생했습니다."));
            }
        });
    }

    function renderForm(info) {
        $("#productId").val(info.productId);
        $("#productDetailId").val(info.productDetailId);
        $("#productCode").val(info.productCode);
        $("#productType").val(info.productType);
        $("#productName").val(info.productName);
        $("#productEnglishName").val(info.productEnglishName);
        $("#productShortName").val(info.productShortName);
        $("#basicDescription").val(info.basicDescription);
        $("#detailDescription").val(info.detailDescription);
        $("#manufacturerCountry").val(info.manufacturerCountry);
        $("#releaseDatetime").val(toDatetimeLocal(info.releaseDatetime));

        // 수정 API 는 priceId 하나만 받으므로 첫 번째 가격 정보를 수정 대상으로 한다
        const price = (info.priceList && info.priceList.length > 0) ? info.priceList[0] : {};
        $("#price\\.priceId").val(price.priceId);
        $("#price\\.applyStartDate").val(price.applyStartDate);
        $("#price\\.applyEndDate").val(price.applyEndDate);
        $("#price\\.salesAmount").val(price.salesAmount);
        $("#price\\.purchaseAmount").val(price.purchaseAmount);
        $("#price\\.discountType").val(price.discountType || "NONE");
        $("#price\\.discountAmount").val(price.discountAmount);
        $("#price\\.discount").val(price.discount);

        loadedImageList = info.imageList || [];
        renderImageGallery(loadedImageList);
    }

    function renderImageGallery(imageList) {
        const $gallery = $("#imageGallery");
        $gallery.empty();

        if (imageList.length === 0) {
            $gallery.append('<div class="col-12 text-center text-muted py-4">등록된 이미지가 없습니다.</div>');
            return;
        }

        imageList.forEach(function (image) {
            const $img = $('<img class="image-thumbnail card-img-top">')
                .attr("src", image.imageFileUrl || "")
                .attr("alt", image.imageFileName || "");
            const $name = $('<p class="card-text small text-truncate mb-1"></p>').text(image.originalImageFileName || "-");
            const $type = $('<span class="badge bg-info"></span>').text(image.imageType || "-");
            const $card = $('<div class="card" style="width: 150px;"></div>')
                .append($img)
                .append($('<div class="card-body p-2"></div>').append($name).append($type));
            $gallery.append($('<div class="col-auto"></div>').append($card));
        });
    }

    // ------------------- load product info -------------------

    // ------------------- product modify form submit -------------------

    $("#btnForm").click(function (e) {
        e.preventDefault(); // 폼 기본 전송 막기

        if (isDeletedProduct) {
            showError("삭제된 상품은 수정할 수 없습니다.");
            return;
        }

        hideError();

        const requestData = {
            productId: $("#productId").val() || null,
            productDetailId: $("#productDetailId").val() || null,
            productCode: $("#productCode").val(),
            productType: $("#productType").val(),
            productName: $("#productName").val(),
            productEnglishName: $("#productEnglishName").val(),
            productShortName: $("#productShortName").val(),
            basicDescription: $("#basicDescription").val(),
            detailDescription: $("#detailDescription").val(),
            manufacturerCountry: $("#manufacturerCountry").val(),
            releaseDatetime: $("#releaseDatetime").val() || null,
            price: {
                priceId: $("#price\\.priceId").val() || null,
                applyStartDate: $("#price\\.applyStartDate").val() || null,
                applyEndDate: $("#price\\.applyEndDate").val() || null,
                salesAmount: $("#price\\.salesAmount").val() || null,
                purchaseAmount: $("#price\\.purchaseAmount").val() || null,
                discountType: $("#price\\.discountType").val() || "NONE",
                discountAmount: $("#price\\.discountAmount").val() || null,
                discount: $("#price\\.discount").val() || null
            },
            imageList: loadedImageList
        };

        $.ajax({
            type: "PATCH",
            url: `/api/v1/products/${productId}`,
            contentType: "application/json; charset=utf-8",
            data: JSON.stringify(requestData),
            success: function (response) {
                if (response.code !== "SUCCESS") {
                    showError(response.message || "상품 수정 응답이 올바르지 않습니다.");
                    return;
                }
                alert("상품이 수정되었습니다!");

                // product get view redirect
                window.location.href = `/products/info/${productId}`;
            },
            error: function (jqXHR) {
                showError(resolveErrorMessage(jqXHR, "상품 수정 중 오류가 발생했습니다."));
            }
        });
    });

    // ------------------- product modify form submit -------------------

    // 서버 응답 { code, message, data } 의 message 를 그대로 보여 준다
    function resolveErrorMessage(jqXHR, fallbackMessage) {
        try {
            const errorResponse = JSON.parse(jqXHR.responseText);
            return (errorResponse && errorResponse.message) || fallbackMessage;
        } catch (e) {
            return fallbackMessage;
        }
    }

    // LocalDateTime 문자열(yyyy-MM-ddTHH:mm:ss) -> datetime-local 입력값(yyyy-MM-ddTHH:mm)
    function toDatetimeLocal(value) {
        if (!value || typeof value !== "string") {
            return "";
        }
        return value.substring(0, 16);
    }

    function showError(message) {
        $("#errorBox").removeClass("d-none").text(message);
        window.scrollTo(0, 0);
    }

    function hideError() {
        $("#errorBox").addClass("d-none").text("");
    }

});
