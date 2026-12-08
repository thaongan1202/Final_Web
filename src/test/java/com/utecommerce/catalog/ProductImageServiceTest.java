package com.utecommerce.catalog;

import com.utecommerce.dto.media.CloudinaryUploadResult;
import com.utecommerce.dto.product.CategoryDTO;
import com.utecommerce.dto.product.CategoryFormRequest;
import com.utecommerce.dto.product.ProductDTO;
import com.utecommerce.dto.product.ProductFormRequest;
import com.utecommerce.dto.product.ProductImageDTO;
import com.utecommerce.entity.Product;
import com.utecommerce.exception.BusinessException;
import com.utecommerce.repository.ProductImageRepository;
import com.utecommerce.service.CategoryService;
import com.utecommerce.service.CloudinaryService;
import com.utecommerce.service.ProductImageService;
import com.utecommerce.service.ProductService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@SpringBootTest
class ProductImageServiceTest {

    @Autowired
    private ProductImageService productImageService;

    @Autowired
    private ProductService productService;

    @Autowired
    private CategoryService categoryService;

    @Autowired
    private ProductImageRepository productImageRepository;

    @MockitoBean
    private CloudinaryService cloudinaryService;

    @Test
    @DisplayName("M2-T09: Upload Cloudinary thành công lưu đủ public_id, secure_url và tự chọn ảnh chính")
    void uploadToCloudinarySuccessSavesPublicIdAndSecureUrl() {
        ProductDTO product = createSampleProduct();
        String publicId1 = "utecommerce/products/" + product.getId() + "/img_1_" + UUID.randomUUID();
        String publicId2 = "utecommerce/products/" + product.getId() + "/img_2_" + UUID.randomUUID();

        doNothing().when(cloudinaryService).validateImageFile(any());
        when(cloudinaryService.uploadMedia(any(), anyString()))
                .thenReturn(CloudinaryUploadResult.builder()
                        .publicId(publicId1)
                        .secureUrl("https://res.cloudinary.com/demo/image/upload/v1/" + publicId1 + ".jpg")
                        .build())
                .thenReturn(CloudinaryUploadResult.builder()
                        .publicId(publicId2)
                        .secureUrl("https://res.cloudinary.com/demo/image/upload/v1/" + publicId2 + ".jpg")
                        .build());

        MockMultipartFile file1 = new MockMultipartFile("files", "front.jpg", "image/jpeg", "fake-jpg-1".getBytes());
        MockMultipartFile file2 = new MockMultipartFile("files", "back.jpg", "image/jpeg", "fake-jpg-2".getBytes());

        List<ProductImageDTO> saved = productImageService.uploadProductImages(
                product.getId(), List.of(file1, file2), "Ảnh áo thun");

        assertThat(saved).hasSize(2);
        assertThat(saved.get(0).getCloudinaryPublicId()).isEqualTo(publicId1);
        assertThat(saved.get(0).getSecureUrl()).startsWith("https://");
        assertThat(saved.get(0).getIsPrimary()).isTrue();
        assertThat(saved.get(1).getIsPrimary()).isFalse();

        // Đổi ảnh chính sang ảnh 2 và xóa ảnh 2 -> tự thăng ảnh 1 lại làm ảnh chính & gọi xóa Cloudinary
        productImageService.setPrimaryImage(product.getId(), saved.get(1).getId());
        productImageService.deleteProductImage(product.getId(), saved.get(1).getId());

        verify(cloudinaryService).deleteImage(publicId2);
        List<ProductImageDTO> remaining = productImageService.getImagesByProductId(product.getId());
        assertThat(remaining).hasSize(1);
        assertThat(remaining.get(0).getIsPrimary()).isTrue();
    }

    @Test
    @DisplayName("M2-T10: Cloudinary upload thất bại KHÔNG tạo bản ghi ảnh mồ côi trong DB và bù trừ ảnh đã upload trước đó")
    void cloudinaryFailureCreatesNoOrphanDbRowsAndCompensatesPreviousUploads() {
        ProductDTO product = createSampleProduct();
        String firstPublicId = "utecommerce/products/" + product.getId() + "/partial_" + UUID.randomUUID();

        doNothing().when(cloudinaryService).validateImageFile(any());
        when(cloudinaryService.uploadMedia(any(), anyString()))
                .thenReturn(CloudinaryUploadResult.builder()
                        .publicId(firstPublicId)
                        .secureUrl("https://res.cloudinary.com/demo/image/upload/v1/" + firstPublicId + ".jpg")
                        .build())
                .thenThrow(new BusinessException("CLOUDINARY_UPLOAD_FAILED", "Lỗi kết nối Cloudinary"));

        MockMultipartFile file1 = new MockMultipartFile("files", "ok.jpg", "image/jpeg", "fake-1".getBytes());
        MockMultipartFile file2 = new MockMultipartFile("files", "fail.jpg", "image/jpeg", "fake-2".getBytes());

        assertThatThrownBy(() -> productImageService.uploadProductImages(product.getId(), List.of(file1, file2), "Test"))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo("CLOUDINARY_UPLOAD_FAILED");

        // Không có bất kỳ dòng nào được chèn vào bảng product_images
        assertThat(productImageRepository.countByProductId(product.getId())).isZero();
        // Đã gọi xóa bù trừ ảnh 1 trên Cloudinary
        verify(cloudinaryService).deleteImage(firstPublicId);
    }

    @Test
    @DisplayName("M2-T10b: File rỗng bị từ chối trước khi gọi Cloudinary")
    void emptyFileRejectedWithoutCallingCloudinary() {
        ProductDTO product = createSampleProduct();
        MockMultipartFile emptyFile = new MockMultipartFile("files", "empty.jpg", "image/jpeg", new byte[0]);

        assertThatThrownBy(() -> productImageService.uploadProductImages(product.getId(), List.of(emptyFile), "Empty"))
                .isInstanceOf(BusinessException.class);

        verify(cloudinaryService, never()).uploadMedia(any(), anyString());
        assertThat(productImageRepository.countByProductId(product.getId())).isZero();
    }

    private ProductDTO createSampleProduct() {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        CategoryDTO cat = categoryService.createCategory(
                CategoryFormRequest.builder().name("Cat Media " + suffix).active(true).build(), null);
        return productService.createProduct(ProductFormRequest.builder()
                .name("Product Media " + suffix)
                .basePrice(new BigDecimal("250000"))
                .categoryId(cat.getId())
                .status(Product.ProductStatus.ACTIVE)
                .build());
    }
}
