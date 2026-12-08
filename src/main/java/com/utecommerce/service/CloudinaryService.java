package com.utecommerce.service;

import com.cloudinary.Cloudinary;
import com.cloudinary.utils.ObjectUtils;
import com.utecommerce.dto.media.CloudinaryUploadResult;
import com.utecommerce.exception.BusinessException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

@Service
@RequiredArgsConstructor
@Slf4j
public class CloudinaryService {

    public static final long MAX_IMAGE_SIZE_BYTES = 5L * 1024 * 1024; // 5MB
    private static final Set<String> ALLOWED_CONTENT_TYPES = Set.of(
            "image/jpeg",
            "image/jpg",
            "image/png",
            "image/webp",
            "image/gif"
    );

    private final Cloudinary cloudinary;

    /**
     * Giữ tương thích ngược: upload ảnh lên Cloudinary và chỉ trả về secure_url.
     */
    public String uploadImage(MultipartFile file, String folder) throws IOException {
        return uploadMedia(file, folder).getSecureUrl();
    }

    /**
     * Upload ảnh chuẩn M2: validate loại/dung lượng file, upload server-side lên Cloudinary
     * và trả về đầy đủ public_id + secure_url để lưu metadata và hỗ trợ xóa/bù trừ.
     */
    public CloudinaryUploadResult uploadMedia(MultipartFile file, String folder) {
        validateImageFile(file);
        ensureCloudinaryConfigured();

        try {
            Map<?, ?> uploadResult = cloudinary.uploader().upload(
                    file.getBytes(),
                    ObjectUtils.asMap(
                            "folder", folder,
                            "resource_type", "image",
                            "unique_filename", true
                    )
            );

            String publicId = uploadResult != null ? asString(uploadResult.get("public_id")) : null;
            String secureUrl = uploadResult != null ? asString(uploadResult.get("secure_url")) : null;

            if (publicId == null || publicId.isBlank() || secureUrl == null || !secureUrl.startsWith("https://")) {
                throw new BusinessException("CLOUDINARY_INVALID_RESPONSE",
                        "Cloudinary trả về dữ liệu ảnh không hợp lệ (thiếu public_id hoặc secure_url HTTPS).");
            }

            CloudinaryUploadResult result = CloudinaryUploadResult.builder()
                    .publicId(publicId)
                    .secureUrl(secureUrl)
                    .format(asString(uploadResult.get("format")))
                    .bytes(asLong(uploadResult.get("bytes")))
                    .width(asInteger(uploadResult.get("width")))
                    .height(asInteger(uploadResult.get("height")))
                    .originalFilename(file.getOriginalFilename())
                    .build();

            log.info("Uploaded image to Cloudinary successfully (folder={}, publicId={})", folder, publicId);
            return result;
        } catch (BusinessException e) {
            throw e;
        } catch (IOException | RuntimeException e) {
            log.error("Failed to upload image to Cloudinary (folder={}): {}", folder, e.getMessage());
            throw new BusinessException("CLOUDINARY_UPLOAD_FAILED",
                    "Không thể tải ảnh lên Cloudinary. Vui lòng kiểm tra cấu hình hoặc thử lại sau.", e);
        }
    }

    /**
     * Upload ảnh hoặc video (resource_type = auto) cho Review và Đổi trả.
     */
    public com.utecommerce.dto.common.CloudinaryUploadResult uploadMediaAsset(MultipartFile file, String folder) throws IOException {
        if (file == null || file.isEmpty()) {
            throw new IllegalArgumentException("File không được để trống!");
        }
        ensureCloudinaryConfigured();

        Map<?, ?> uploadResult = cloudinary.uploader().upload(
                file.getBytes(),
                ObjectUtils.asMap(
                        "folder", folder,
                        "resource_type", "auto"
                )
        );
        String publicId = uploadResult != null ? asString(uploadResult.get("public_id")) : null;
        String secureUrl = uploadResult != null ? asString(uploadResult.get("secure_url")) : null;
        String resourceType = uploadResult != null && uploadResult.get("resource_type") != null
                ? uploadResult.get("resource_type").toString().toUpperCase()
                : "IMAGE";
        log.info("Uploaded media asset successfully: publicId={}, type={}", publicId, resourceType);
        return new com.utecommerce.dto.common.CloudinaryUploadResult(publicId, secureUrl, resourceType);
    }

    /**
     * Xóa ảnh trên Cloudinary theo public_id (an toàn nếu public_id rỗng hoặc ảnh không tồn tại).
     */
    public void deleteImage(String publicId) {
        if (publicId == null || publicId.isBlank()) {
            return;
        }
        try {
            Map<?, ?> result = cloudinary.uploader().destroy(
                    publicId,
                    ObjectUtils.asMap("resource_type", "image", "invalidate", true)
            );
            log.info("Requested Cloudinary image deletion (publicId={}, result={})",
                    publicId, result != null ? result.get("result") : "null");
        } catch (Exception e) {
            log.warn("Failed to delete Cloudinary asset (publicId={}): {}", publicId, e.getMessage());
        }
    }

    public void validateImageFile(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new BusinessException("INVALID_FILE", "Vui lòng chọn tệp hình ảnh hợp lệ (không được rỗng).");
        }
        if (file.getSize() > MAX_IMAGE_SIZE_BYTES) {
            throw new BusinessException("FILE_TOO_LARGE", "Kích thước mỗi ảnh không được vượt quá 5MB.");
        }
        String contentType = file.getContentType();
        if (contentType == null || !ALLOWED_CONTENT_TYPES.contains(contentType.toLowerCase(Locale.ROOT))) {
            throw new BusinessException("INVALID_FILE_TYPE",
                    "Định dạng ảnh không được hỗ trợ. Chỉ chấp nhận JPG, PNG, WEBP hoặc GIF.");
        }
    }

    private void ensureCloudinaryConfigured() {
        if (cloudinary != null && cloudinary.config != null) {
            String cloudName = cloudinary.config.cloudName;
            if (cloudName != null && (cloudName.isBlank() || "your_cloud_name".equalsIgnoreCase(cloudName))) {
                throw new BusinessException("CLOUDINARY_NOT_CONFIGURED",
                        "Chưa cấu hình tài khoản Cloudinary trong application-secret.yml hoặc biến môi trường.");
            }
        }
    }

    private String asString(Object value) {
        return value != null ? value.toString() : null;
    }

    private Long asLong(Object value) {
        if (value instanceof Number number) {
            return number.longValue();
        }
        return null;
    }

    private Integer asInteger(Object value) {
        if (value instanceof Number number) {
            return number.intValue();
        }
        return null;
    }
}
