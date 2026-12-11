package com.utecommerce.service.impl;

import com.utecommerce.dto.media.CloudinaryUploadResult;
import com.utecommerce.dto.product.ProductImageDTO;
import com.utecommerce.entity.Product;
import com.utecommerce.entity.ProductImage;
import com.utecommerce.exception.BusinessException;
import com.utecommerce.exception.ResourceNotFoundException;
import com.utecommerce.repository.ProductImageRepository;
import com.utecommerce.repository.ProductRepository;
import com.utecommerce.service.CloudinaryService;
import com.utecommerce.service.ProductImageService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.multipart.MultipartFile;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class ProductImageServiceImpl implements ProductImageService {

    private static final String CLOUDINARY_PRODUCT_FOLDER_PREFIX = "utecommerce/products/";

    private final ProductRepository productRepository;
    private final ProductImageRepository productImageRepository;
    private final CloudinaryService cloudinaryService;
    private final TransactionTemplate transactionTemplate;

    @Override
    @Transactional(readOnly = true)
    public List<ProductImageDTO> getImagesByProductId(Long productId) {
        return productImageRepository.findByProductIdOrderBySortOrderAscIdAsc(productId).stream()
                .map(this::mapToDTO)
                .collect(Collectors.toList());
    }

    @Override
    @Transactional(readOnly = true)
    public Page<ProductImageDTO> getAllImages(Pageable pageable) {
        return productImageRepository.findAllActiveProductImages(pageable)
                .map(this::mapToDTO);
    }

    @Override
    public List<ProductImageDTO> uploadProductImages(Long productId, List<MultipartFile> files, String altText) {
        if (files == null || files.isEmpty()) {
            throw new BusinessException("INVALID_FILE", "Vui lòng chọn ít nhất một tệp ảnh để tải lên.");
        }

        List<MultipartFile> nonEmptyFiles = files.stream()
                .filter(f -> f != null && !f.isEmpty())
                .collect(Collectors.toList());
        if (nonEmptyFiles.isEmpty()) {
            throw new BusinessException("INVALID_FILE", "Vui lòng chọn ít nhất một tệp ảnh hợp lệ.");
        }

        // Bước 1: Kiểm tra sản phẩm tồn tại và validate toàn bộ file trước khi gọi Cloudinary
        String productName = transactionTemplate.execute(status -> {
            Product product = productRepository.findByIdAndDeletedAtIsNull(productId)
                    .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy sản phẩm với ID: " + productId));
            return product.getName();
        });

        for (MultipartFile file : nonEmptyFiles) {
            cloudinaryService.validateImageFile(file);
        }

        // Bước 2: Upload lên Cloudinary NGOÀI DB transaction (tránh giữ DB connection khi gọi mạng)
        String folder = CLOUDINARY_PRODUCT_FOLDER_PREFIX + productId;
        List<CloudinaryUploadResult> uploadedResults = new ArrayList<>();
        try {
            for (MultipartFile file : nonEmptyFiles) {
                uploadedResults.add(cloudinaryService.uploadMedia(file, folder));
            }
        } catch (RuntimeException ex) {
            // Bù trừ xóa các ảnh đã upload thành công trước đó trong cùng batch
            cleanupCloudinaryAssets(uploadedResults);
            throw ex;
        }

        // Bước 3: Lưu metadata vào DB trong transaction ngắn; nếu lỗi DB thì bù trừ xóa trên Cloudinary
        try {
            return transactionTemplate.execute(status -> {
                Product product = productRepository.findByIdAndDeletedAtIsNull(productId)
                        .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy sản phẩm với ID: " + productId));

                boolean hasPrimary = productImageRepository.existsByProductIdAndIsPrimaryTrue(productId);
                Integer maxSort = productImageRepository.findMaxSortOrderByProductId(productId);
                int nextSort = (maxSort != null ? maxSort : 0) + 1;

                String resolvedAlt = (altText != null && !altText.isBlank()) ? altText.trim() : productName;
                List<ProductImage> toSave = new ArrayList<>();

                for (int i = 0; i < uploadedResults.size(); i++) {
                    CloudinaryUploadResult upload = uploadedResults.get(i);
                    boolean makePrimary = !hasPrimary && i == 0;

                    ProductImage image = ProductImage.builder()
                            .product(product)
                            .cloudinaryPublicId(upload.getPublicId())
                            .secureUrl(upload.getSecureUrl())
                            .altText(resolvedAlt)
                            .sortOrder(nextSort + i)
                            .isPrimary(makePrimary)
                            .build();
                    toSave.add(image);
                }

                List<ProductImage> saved = productImageRepository.saveAll(toSave);
                return saved.stream().map(this::mapToDTO).collect(Collectors.toList());
            });
        } catch (RuntimeException ex) {
            log.error("Failed to persist ProductImage metadata for productId={}; compensating Cloudinary uploads.", productId, ex);
            cleanupCloudinaryAssets(uploadedResults);
            throw ex;
        }
    }

    @Override
    @Transactional
    public void setPrimaryImage(Long productId, Long imageId) {
        ProductImage target = productImageRepository.findByIdAndProductId(imageId, productId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy ảnh sản phẩm với ID: " + imageId));

        productImageRepository.clearPrimaryForProduct(productId);
        // Load lại sau clearAutomatically để tránh detached entity
        ProductImage refreshed = productImageRepository.findByIdAndProductId(target.getId(), productId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy ảnh sản phẩm với ID: " + imageId));
        refreshed.setIsPrimary(true);
        productImageRepository.save(refreshed);
    }

    @Override
    @Transactional
    public void updateImageMetadata(Long productId, Long imageId, String altText, Integer sortOrder) {
        ProductImage image = productImageRepository.findByIdAndProductId(imageId, productId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy ảnh sản phẩm với ID: " + imageId));

        if (altText != null) {
            image.setAltText(altText.trim());
        }
        if (sortOrder != null && sortOrder >= 0) {
            image.setSortOrder(sortOrder);
        }
        productImageRepository.save(image);
    }

    @Override
    public void deleteProductImage(Long productId, Long imageId) {
        String publicIdToDelete = transactionTemplate.execute(status -> {
            ProductImage image = productImageRepository.findByIdAndProductId(imageId, productId)
                    .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy ảnh sản phẩm với ID: " + imageId));

            String publicId = image.getCloudinaryPublicId();
            boolean wasPrimary = Boolean.TRUE.equals(image.getIsPrimary());

            productImageRepository.delete(image);
            productImageRepository.flush();

            if (wasPrimary) {
                List<ProductImage> remaining = productImageRepository.findByProductIdOrderBySortOrderAscIdAsc(productId);
                if (!remaining.isEmpty()) {
                    ProductImage nextPrimary = remaining.get(0);
                    nextPrimary.setIsPrimary(true);
                    productImageRepository.save(nextPrimary);
                }
            }
            return publicId;
        });

        // Xóa asset trên Cloudinary sau khi DB transaction đã commit
        if (publicIdToDelete != null && !publicIdToDelete.isBlank()) {
            cloudinaryService.deleteImage(publicIdToDelete);
        }
    }

    private void cleanupCloudinaryAssets(List<CloudinaryUploadResult> uploadedResults) {
        for (CloudinaryUploadResult result : uploadedResults) {
            if (result != null && result.getPublicId() != null) {
                cloudinaryService.deleteImage(result.getPublicId());
            }
        }
    }

    private ProductImageDTO mapToDTO(ProductImage img) {
        Product product = img.getProduct();
        return ProductImageDTO.builder()
                .id(img.getId())
                .productId(product != null ? product.getId() : null)
                .productName(product != null ? product.getName() : null)
                .productSlug(product != null ? product.getSlug() : null)
                .cloudinaryPublicId(img.getCloudinaryPublicId())
                .secureUrl(img.getSecureUrl())
                .altText(img.getAltText())
                .sortOrder(img.getSortOrder())
                .isPrimary(img.getIsPrimary())
                .build();
    }
}
