package com.utecommerce.catalog;

import com.cloudinary.Cloudinary;
import com.cloudinary.Uploader;
import com.cloudinary.utils.ObjectUtils;
import com.utecommerce.dto.media.CloudinaryUploadResult;
import com.utecommerce.exception.BusinessException;
import com.utecommerce.service.CloudinaryService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockMultipartFile;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CloudinaryServiceTest {

    @Mock
    private Cloudinary cloudinary;

    @Mock
    private Uploader uploader;

    private CloudinaryService cloudinaryService;

    @BeforeEach
    void setUp() {
        cloudinaryService = new CloudinaryService(cloudinary);
    }

    @Test
    @DisplayName("Upload ảnh hợp lệ trả về đầy đủ publicId và secureUrl HTTPS")
    void uploadValidImageReturnsPublicIdAndSecureUrl() throws Exception {
        when(cloudinary.uploader()).thenReturn(uploader);
        when(uploader.upload(any(byte[].class), anyMap())).thenReturn(Map.of(
                "public_id", "utecommerce/products/1/abc123",
                "secure_url", "https://res.cloudinary.com/demo/image/upload/v1/utecommerce/products/1/abc123.webp",
                "format", "webp",
                "bytes", 12345,
                "width", 800,
                "height", 800
        ));

        MockMultipartFile file = new MockMultipartFile("file", "shirt.webp", "image/webp", "fake-webp-bytes".getBytes());
        CloudinaryUploadResult result = cloudinaryService.uploadMedia(file, "utecommerce/products/1");

        assertThat(result.getPublicId()).isEqualTo("utecommerce/products/1/abc123");
        assertThat(result.getSecureUrl()).startsWith("https://");
        assertThat(result.getFormat()).isEqualTo("webp");
        assertThat(result.getBytes()).isEqualTo(12345L);
    }

    @Test
    @DisplayName("Từ chối định dạng file không phải ảnh và file vượt quá 5MB")
    void rejectUnsupportedContentTypeAndOversizedFile() {
        MockMultipartFile pdf = new MockMultipartFile("file", "doc.pdf", "application/pdf", "pdf-bytes".getBytes());
        assertThatThrownBy(() -> cloudinaryService.uploadMedia(pdf, "utecommerce/products/1"))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo("INVALID_FILE_TYPE");

        byte[] oversized = new byte[(int) (CloudinaryService.MAX_IMAGE_SIZE_BYTES + 1)];
        MockMultipartFile huge = new MockMultipartFile("file", "huge.jpg", "image/jpeg", oversized);
        assertThatThrownBy(() -> cloudinaryService.uploadMedia(huge, "utecommerce/products/1"))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo("FILE_TOO_LARGE");
    }

    @Test
    @DisplayName("Chặn upload khi chưa cấu hình credential Cloudinary thật")
    void rejectPlaceholderCloudinaryConfig() {
        Cloudinary unconfigured = new Cloudinary(ObjectUtils.asMap(
                "cloud_name", "your_cloud_name",
                "api_key", "your_api_key",
                "api_secret", "your_api_secret"
        ));
        CloudinaryService serviceWithPlaceholder = new CloudinaryService(unconfigured);

        MockMultipartFile img = new MockMultipartFile("file", "ok.png", "image/png", "png-data".getBytes());
        assertThatThrownBy(() -> serviceWithPlaceholder.uploadMedia(img, "utecommerce/products/1"))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo("CLOUDINARY_NOT_CONFIGURED");
    }

    @Test
    @DisplayName("deleteImage gọi đúng uploader.destroy theo publicId")
    void deleteImageInvokesDestroy() throws Exception {
        when(cloudinary.uploader()).thenReturn(uploader);
        when(uploader.destroy(eq("utecommerce/products/1/old"), anyMap())).thenReturn(Map.of("result", "ok"));

        cloudinaryService.deleteImage("utecommerce/products/1/old");

        verify(uploader).destroy(eq("utecommerce/products/1/old"), anyMap());
    }
}
