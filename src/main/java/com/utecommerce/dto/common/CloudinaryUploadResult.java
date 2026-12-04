package com.utecommerce.dto.common;

public record CloudinaryUploadResult(
        String publicId,
        String secureUrl,
        String mediaType
) {
}
