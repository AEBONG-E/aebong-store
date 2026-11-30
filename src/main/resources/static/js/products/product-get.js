$(document).ready(function () {
    const productId = resolveProductId();

    if (!productId) {
        showError("상품 ID가 없어 조회를 진행할 수 없습니다.");
        return;
    }

    loadProduct(productId);

    function resolveProductId() {
        const fromDom = $("#productView").data("product-id");
        if (fromDom) {
            return fromDom;
        }

        const pathParts = window.location.pathname.split("/").filter(Boolean);
        if (pathParts.length >= 3 && pathParts[0] === "products" && pathParts[1] === "info") {
            return pathParts[2];
        }

        const params = new URLSearchParams(window.location.search);
        return params.get("productId");
    }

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
                renderProduct(response.data);
                $("#productDetail").removeClass("d-none");

                // 삭제된 상품은 내용만 읽기 전용으로 보여 주고 수정/삭제 버튼을 막는다 (#62)
                if (response.data.isDeleted === true) {
                    disableModifyButton();
                    return;
                }
                $("#btnDelete").prop("disabled", false);
            },
            error: function (jqXHR) {
                // 없는 상품은 NOT_FOUND_PRODUCT 로 응답하며, 이때는 상세 정보와 삭제 버튼을 쓰지 않는다
                showError(resolveErrorMessage(jqXHR, "상품 조회 중 오류가 발생했습니다."));
            }
        });
    }

    // ------------------- product delete -------------------

    $("#btnDelete").click(function (e) {
        e.preventDefault();

        if (!confirm("상품을 삭제하시겠습니까?")) {
            return;
        }

        hideError();
        const $btnDelete = $(this).prop("disabled", true);

        $.ajax({
            type: "DELETE",
            url: `/api/v1/products/${productId}`,
            contentType: "application/json; charset=utf-8",
            success: function (response) {
                if (response.code !== "SUCCESS") {
                    showError(response.message || "상품 삭제 응답이 올바르지 않습니다.");
                    $btnDelete.prop("disabled", false);
                    return;
                }
                alert("상품이 삭제되었습니다!");

                // product list view redirect
                window.location.href = "/products/list";
            },
            error: function (jqXHR) {
                showError(resolveErrorMessage(jqXHR, "상품 삭제 중 오류가 발생했습니다."));
                $btnDelete.prop("disabled", false);
            }
        });
    });

    // ------------------- product delete -------------------

    function renderProduct(info) {
        setText("#productId", info.productId);
        setText("#productCode", info.productCode);
        setText("#productType", info.productType);
        setText("#productName", info.productName);
        setText("#productEnglishName", info.productEnglishName);
        setText("#productShortName", info.productShortName);
        setText("#manufacturerCountry", info.manufacturerCountry);
        setText("#releaseDatetime", info.releaseDatetime);
        setText("#basicDescription", info.basicDescription);
        setText("#detailDescription", info.detailDescription);
        renderStatus(info.isDeleted === true);

        renderPriceTable(info.priceList || []);
        renderImageGallery(info.imageList || []);
    }

    function renderStatus(isDeleted) {
        const $status = $("#productStatus").empty();
        if (isDeleted) {
            $status.append('<span class="badge bg-secondary">삭제됨</span>');
            return;
        }
        $status.text("정상");
    }

    function disableModifyButton() {
        $("#btnModify")
            .addClass("disabled")
            .attr("aria-disabled", "true")
            .attr("tabindex", "-1")
            .removeAttr("href");
    }

    function renderPriceTable(priceList) {
        const $tbody = $("#priceTableBody");
        $tbody.empty();

        if (priceList.length === 0) {
            $tbody.append('<tr><td colspan="8" class="text-center text-muted py-4">등록된 가격 정보가 없습니다.</td></tr>');
            return;
        }

        priceList.forEach(function (price, index) {
            const row = `
                <tr>
                    <td class="text-center">${index + 1}</td>
                    <td>${valueOrDash(price.applyStartDate)}</td>
                    <td>${valueOrDash(price.applyEndDate)}</td>
                    <td class="text-end">${formatNumber(price.salesAmount)}원</td>
                    <td class="text-end">${formatNumber(price.purchaseAmount)}원</td>
                    <td class="text-center">${valueOrDash(price.discountType)}</td>
                    <td class="text-end">${formatNumber(price.discountAmount)}원</td>
                    <td class="text-end">${valueOrDash(price.discount)}%</td>
                </tr>
            `;
            $tbody.append(row);
        });
    }

    function renderImageGallery(imageList) {
        const $gallery = $("#imageGallery");
        $gallery.empty();

        if (imageList.length === 0) {
            $gallery.append('<div class="col-12 text-center text-muted py-4">등록된 이미지가 없습니다.</div>');
            return;
        }

        imageList.forEach(function (image) {
            const imageUrl = valueOrDash(image.imageFileUrl);
            const card = `
                <div class="col-auto">
                    <div class="card" style="width: 150px;">
                        <img src="${imageUrl}" alt="${valueOrDash(image.imageFileName)}" class="image-thumbnail card-img-top">
                        <div class="card-body p-2">
                            <p class="card-text small text-truncate mb-1">${valueOrDash(image.originalImageFileName)}</p>
                            <span class="badge bg-info">${valueOrDash(image.imageType)}</span>
                        </div>
                    </div>
                </div>
            `;
            $gallery.append(card);
        });
    }

    function setText(selector, value) {
        $(selector).text(valueOrDash(value));
    }

    function valueOrDash(value) {
        if (value === null || value === undefined || value === "") {
            return "-";
        }
        return value;
    }

    function formatNumber(num) {
        if (num === null || num === undefined || num === "") {
            return "0";
        }
        return Number(num).toLocaleString("ko-KR");
    }

    // 서버 응답 { code, message, data } 의 message 를 그대로 보여 준다
    function resolveErrorMessage(jqXHR, fallbackMessage) {
        try {
            const errorResponse = JSON.parse(jqXHR.responseText);
            return (errorResponse && errorResponse.message) || fallbackMessage;
        } catch (e) {
            return fallbackMessage;
        }
    }

    function showError(message) {
        $("#errorBox").removeClass("d-none").text(message);
        window.scrollTo(0, 0);
    }

    function hideError() {
        $("#errorBox").addClass("d-none").text("");
    }
});
