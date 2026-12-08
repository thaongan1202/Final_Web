package com.utecommerce.dto.media;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Kết quả trả về sau khi upload ảnh thành công lên Cloudinary.
 * Chứa đầy đủ public_id (để xóa/quản lý) và secure_url (HTTPS để hiển thị).
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CloudinaryUploadResult {
    private String publicId;
    private String secureUrl;
    private String format;
    private Long bytes;
    private Integer width;
    private Integer height;
    private String originalFilename;
}
