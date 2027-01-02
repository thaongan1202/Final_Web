/**
 * UTECommerce Product Detail - Interactive Variant Picker, Quantity Controls & Image Gallery
 */
document.addEventListener('DOMContentLoaded', function () {
    const mainImage = document.getElementById('mainProductImage');
    const thumbButtons = Array.from(document.querySelectorAll('.gallery-thumb-btn'));
    const selectedColorLabel = document.getElementById('selectedColorLabel');

    function swapMainImage(url, altText) {
        if (!mainImage || !url) return;
        if (mainImage.src !== url) {
            mainImage.classList.add('ute-img-swapping');
            mainImage.src = url;
            mainImage.onload = function () {
                mainImage.classList.remove('ute-img-swapping');
            };
            setTimeout(function () {
                mainImage.classList.remove('ute-img-swapping');
            }, 260);
        }
        if (altText) mainImage.alt = altText;

        thumbButtons.forEach(function (other) {
            const match = other.getAttribute('data-image-url') === url;
            other.classList.toggle('border-primary', match);
            other.classList.toggle('border-2', match);
        });
    }

    const variantItems = Array.from(document.querySelectorAll('.variant-data-item')).map(function (el) {
        return {
            id: el.getAttribute('data-id') || '',
            sku: el.getAttribute('data-sku') || '',
            size: el.getAttribute('data-size') || '',
            color: el.getAttribute('data-color') || '',
            image: (el.getAttribute('data-image') || '').trim(),
            price: Number(el.getAttribute('data-price') || 0),
            stock: Number(el.getAttribute('data-stock') || 0)
        };
    });

    const sizeButtons = Array.from(document.querySelectorAll('.size-option-btn'));
    const colorButtons = Array.from(document.querySelectorAll('.color-option-btn'));
    const variantIdInput = document.getElementById('selectedVariantId');
    const skuBadge = document.getElementById('variantSkuBadge');
    const stockBadge = document.getElementById('variantStockBadge');
    const stockText = document.getElementById('variantStockText');
    const priceDisplay = document.getElementById('variantPriceDisplay');
    const originalPriceEl = document.getElementById('variantOriginalPrice');
    const discountBadge = document.getElementById('variantDiscountBadge');
    const imageDiscountBadge = document.getElementById('imageDiscountBadge');
    const variantAlert = document.getElementById('variantAlert');
    const qtyInput = document.getElementById('quantityInput');
    const qtyDecBtn = document.getElementById('qtyDecreaseBtn');
    const qtyIncBtn = document.getElementById('qtyIncreaseBtn');
    const addToCartBtn = document.getElementById('addToCartBtn');
    const buyNowBtn = document.getElementById('buyNowBtn');
    const mobileStickyPrice = document.getElementById('mobileStickyPrice');
    const mobileAddToCartBtn = document.getElementById('mobileAddToCartBtn');
    const mobileBuyNowBtn = document.getElementById('mobileBuyNowBtn');
    const addToCartForm = document.getElementById('addToCartForm');
    const buyNowFlag = document.getElementById('buyNowFlag');

    if (variantItems.length === 0) {
        wireQuantityControls(function () { return 99; });
        return;
    }

    const vndFormatter = new Intl.NumberFormat('vi-VN');
    const initialVariant = variantItems.find(function (v) { return v.stock > 0; }) || variantItems[0];
    let selectedSize = initialVariant.size;
    let selectedColor = initialVariant.color;
    let currentVariant = initialVariant;

    function findVariant(size, color) {
        return variantItems.find(function (v) {
            return (!size || v.size === size) && (!color || v.color === color);
        });
    }

    // Giá mỗi biến thể có thể khác giá gốc của sản phẩm nên phần trăm giảm phải tính lại theo biến thể
    function updateDiscountUI(price) {
        const original = Number(originalPriceEl ? originalPriceEl.getAttribute('data-original-price') : 0);
        const percent = original > price ? Math.round((original - price) * 100 / original) : 0;
        if (originalPriceEl) originalPriceEl.classList.toggle('d-none', !(original > price));
        if (discountBadge) {
            discountBadge.textContent = 'Tiết kiệm ' + percent + '%';
            discountBadge.classList.toggle('d-none', percent <= 0);
        }
        if (imageDiscountBadge) {
            imageDiscountBadge.textContent = '-' + percent + '%';
            imageDiscountBadge.classList.toggle('d-none', percent <= 0);
        }
    }

    function updateVariantUI() {
        currentVariant = findVariant(selectedSize, selectedColor) || null;

        sizeButtons.forEach(function (btn) {
            const sz = btn.getAttribute('data-size');
            const isSelected = sz === selectedSize;
            btn.classList.toggle('btn-primary', isSelected);
            btn.classList.toggle('text-white', isSelected);
            btn.classList.toggle('btn-outline-secondary', !isSelected);

            const hasMatchInColor = variantItems.some(function (v) {
                return v.size === sz && (!selectedColor || v.color === selectedColor) && v.stock > 0;
            });
            btn.classList.toggle('opacity-50', !hasMatchInColor);
            btn.classList.toggle('text-decoration-line-through', !hasMatchInColor && !isSelected);
            btn.title = hasMatchInColor ? ('Size ' + sz + ' còn hàng') : ('Size ' + sz + ' tạm hết hàng với màu đang chọn');
        });

        colorButtons.forEach(function (btn) {
            const col = btn.getAttribute('data-color');
            const isSelected = col === selectedColor;
            btn.classList.toggle('btn-primary', isSelected);
            btn.classList.toggle('text-white', isSelected);
            btn.classList.toggle('btn-outline-secondary', !isSelected);

            const hasAnyInStockForColor = variantItems.some(function (v) {
                return v.color === col && v.stock > 0;
            });
            const hasMatchInSize = variantItems.some(function (v) {
                return (!selectedSize || v.size === selectedSize) && v.color === col && v.stock > 0;
            });
            btn.classList.toggle('opacity-50', !hasMatchInSize);
            btn.title = hasMatchInSize
                ? (col + ' còn hàng size ' + selectedSize)
                : (hasAnyInStockForColor ? (col + ' hết size ' + selectedSize + ' — bấm để chuyển sang size còn hàng') : (col + ' tạm hết hàng'));
        });

        if (selectedColorLabel && selectedColor) {
            selectedColorLabel.textContent = selectedColor;
        }

        const colorImage = (currentVariant && currentVariant.image)
            || (variantItems.find(function (v) { return v.color === selectedColor && v.image; }) || {}).image
            || '';
        if (colorImage) {
            swapMainImage(colorImage, (mainImage ? mainImage.alt : '') + ' - ' + selectedColor);
        }

        if (!currentVariant) {
            if (variantIdInput) variantIdInput.value = '';
            if (variantAlert) {
                variantAlert.textContent = 'Phân loại Size/Màu bạn chọn hiện không khả dụng. Vui lòng chọn phân loại khác.';
                variantAlert.classList.remove('d-none');
            }
            if (addToCartBtn) addToCartBtn.disabled = true;
            if (buyNowBtn) buyNowBtn.disabled = true;
            if (mobileAddToCartBtn) mobileAddToCartBtn.disabled = true;
            if (mobileBuyNowBtn) mobileBuyNowBtn.disabled = true;
            return;
        }

        if (variantAlert) {
            if (currentVariant.stock <= 0) {
                variantAlert.textContent = 'Phân loại "' + currentVariant.size + ' / ' + currentVariant.color + '" hiện tạm hết hàng.';
                variantAlert.classList.remove('d-none');
            } else {
                variantAlert.classList.add('d-none');
            }
        }

        if (variantIdInput) variantIdInput.value = currentVariant.id;
        if (skuBadge) skuBadge.textContent = 'SKU: ' + currentVariant.sku;
        if (!Number.isNaN(currentVariant.price)) {
            const formatted = vndFormatter.format(currentVariant.price) + ' đ';
            if (priceDisplay) priceDisplay.textContent = formatted;
            if (mobileStickyPrice) mobileStickyPrice.textContent = formatted;
            updateDiscountUI(currentVariant.price);
        }

        const inStock = currentVariant.stock > 0;
        if (stockBadge) {
            stockBadge.className = inStock ? 'text-success fw-semibold' : 'text-danger fw-semibold';
            const icon = stockBadge.querySelector('i');
            if (icon) icon.className = inStock ? 'bi bi-check-circle me-1' : 'bi bi-x-circle me-1';
        }
        if (stockText) {
            stockText.textContent = inStock
                ? 'Còn hàng (' + currentVariant.stock + ' sản phẩm)'
                : 'Tạm hết hàng';
        }

        if (addToCartBtn) {
            addToCartBtn.disabled = !inStock;
            const span = addToCartBtn.querySelector('span');
            if (span) span.textContent = inStock ? 'Thêm vào giỏ hàng' : 'Tạm hết hàng';
        }
        if (buyNowBtn) buyNowBtn.disabled = !inStock;
        if (mobileAddToCartBtn) mobileAddToCartBtn.disabled = !inStock;
        if (mobileBuyNowBtn) mobileBuyNowBtn.disabled = !inStock;

        if (qtyInput) {
            const maxAllowed = Math.max(1, currentVariant.stock);
            qtyInput.max = String(maxAllowed);
            const currentVal = parseInt(qtyInput.value, 10) || 1;
            qtyInput.value = String(Math.min(Math.max(1, currentVal), maxAllowed));
        }
    }

    sizeButtons.forEach(function (btn) {
        btn.addEventListener('click', function () {
            const clickedSize = btn.getAttribute('data-size');
            selectedSize = clickedSize;
            if (!findVariant(selectedSize, selectedColor)) {
                const fallback = variantItems.find(function (v) { return v.size === selectedSize && v.stock > 0; })
                    || variantItems.find(function (v) { return v.size === selectedSize; });
                if (fallback) selectedColor = fallback.color;
            }
            updateVariantUI();
        });
    });

    colorButtons.forEach(function (btn) {
        btn.addEventListener('click', function () {
            const clickedColor = btn.getAttribute('data-color');
            selectedColor = clickedColor;
            const exact = findVariant(selectedSize, selectedColor);
            if (!exact || exact.stock <= 0) {
                const fallback = variantItems.find(function (v) { return v.color === selectedColor && v.stock > 0; })
                    || variantItems.find(function (v) { return v.color === selectedColor; });
                if (fallback) selectedSize = fallback.size;
            }
            updateVariantUI();
        });
    });

    thumbButtons.forEach(function (btn) {
        btn.addEventListener('click', function () {
            const url = btn.getAttribute('data-image-url');
            const alt = btn.getAttribute('data-alt');
            const thumbColor = (btn.getAttribute('data-color') || '').trim();
            if (thumbColor && colorButtons.some(function (b) { return b.getAttribute('data-color') === thumbColor; })) {
                selectedColor = thumbColor;
                if (!findVariant(selectedSize, selectedColor)) {
                    const fallback = variantItems.find(function (v) { return v.color === selectedColor && v.stock > 0; })
                        || variantItems.find(function (v) { return v.color === selectedColor; });
                    if (fallback) selectedSize = fallback.size;
                }
                updateVariantUI();
            }
            swapMainImage(url, alt);
        });
    });

    function wireQuantityControls(getMaxStock) {
        if (!qtyInput) return;

        function clampQuantity(nextVal) {
            const maxStock = Math.max(1, getMaxStock());
            let parsed = parseInt(nextVal, 10);
            if (Number.isNaN(parsed) || parsed < 1) parsed = 1;
            if (parsed > maxStock) parsed = maxStock;
            qtyInput.value = String(parsed);
        }

        if (qtyDecBtn) {
            qtyDecBtn.addEventListener('click', function () {
                const current = parseInt(qtyInput.value, 10) || 1;
                clampQuantity(current - 1);
            });
        }
        if (qtyIncBtn) {
            qtyIncBtn.addEventListener('click', function () {
                const current = parseInt(qtyInput.value, 10) || 1;
                clampQuantity(current + 1);
            });
        }
        qtyInput.addEventListener('change', function () {
            clampQuantity(qtyInput.value);
        });
    }

    wireQuantityControls(function () {
        return currentVariant ? Math.max(1, currentVariant.stock) : 99;
    });

    if (addToCartForm && buyNowFlag) {
        if (addToCartBtn) {
            addToCartBtn.addEventListener('click', function () {
                buyNowFlag.value = 'false';
            });
        }
        if (buyNowBtn) {
            buyNowBtn.addEventListener('click', function () {
                buyNowFlag.value = 'true';
            });
        }
        if (mobileAddToCartBtn) {
            mobileAddToCartBtn.addEventListener('click', function () {
                buyNowFlag.value = 'false';
                if (typeof addToCartForm.requestSubmit === 'function') {
                    addToCartForm.requestSubmit();
                } else {
                    addToCartForm.submit();
                }
            });
        }
        if (mobileBuyNowBtn) {
            mobileBuyNowBtn.addEventListener('click', function () {
                buyNowFlag.value = 'true';
                if (typeof addToCartForm.requestSubmit === 'function') {
                    addToCartForm.requestSubmit();
                } else {
                    addToCartForm.submit();
                }
            });
        }
    }

    if (document.getElementById('uteMobileStickyBar')) {
        document.body.classList.add('has-sticky-purchase-bar');
    }

    updateVariantUI();
});
