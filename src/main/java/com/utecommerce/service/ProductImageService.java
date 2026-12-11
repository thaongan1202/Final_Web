package com.utecommerce.service;

import com.utecommerce.dto.product.ProductImageDTO;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

public interface ProductImageService {

    List<ProductImageDTO> getImagesByProductId(Long productId);

    Page<ProductImageDTO> getAllImages(Pageable pageable);

    /**
     * Upload một hoặc nhiều ảnh sản phẩm lên Cloudinary (ngoài DB transaction), sau đó lưu metadata
     * public_id + secure_url vào DB. Nếu lỗi upload hoặc lỗi lưu DB sẽ bù trừ xóa ảnh rác trên Cloudinary.
     */
    List<ProductImageDTO> uploadProductImages(Long productId, List<MultipartFile> files, String altText);

    void setPrimaryImage(Long productId, Long imageId);

    void updateImageMetadata(Long productId, Long imageId, String altText, Integer sortOrder);

    void deleteProductImage(Long productId, Long imageId);
}
