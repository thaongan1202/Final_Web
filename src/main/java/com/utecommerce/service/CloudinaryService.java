package com.utecommerce.service;

import com.cloudinary.Cloudinary;
import com.cloudinary.utils.ObjectUtils;
import com.utecommerce.dto.common.CloudinaryUploadResult;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.Map;

@Service
@RequiredArgsConstructor
@Slf4j
public class CloudinaryService {

    private final Cloudinary cloudinary;

    /**
     * Upload an image to Cloudinary and return the public URL
     *
     * @param file   Uploaded file from form
     * @param folder Folder name on Cloudinary (e.g. "utecommerce/products", "utecommerce/avatars")
     * @return Secure URL of the uploaded image
     */
    public String uploadImage(MultipartFile file, String folder) throws IOException {
        return uploadMedia(file, folder).secureUrl();
    }

    /**
     * Upload an image or video to Cloudinary and return public_id, secure_url, and mediaType.
     */
    public CloudinaryUploadResult uploadMedia(MultipartFile file, String folder) throws IOException {
        if (file == null || file.isEmpty()) {
            throw new IllegalArgumentException("File không được để trống!");
        }

        Map<?, ?> uploadResult = cloudinary.uploader().upload(
                file.getBytes(),
                ObjectUtils.asMap(
                        "folder", folder,
                        "resource_type", "auto"
                )
        );

        String publicId = (String) uploadResult.get("public_id");
        String secureUrl = (String) uploadResult.get("secure_url");
        String resourceType = uploadResult.get("resource_type") != null
                ? uploadResult.get("resource_type").toString().toUpperCase()
                : "IMAGE";
        log.info("Uploaded media successfully: publicId={}, type={}", publicId, resourceType);
        return new CloudinaryUploadResult(publicId, secureUrl, resourceType);
    }
}

