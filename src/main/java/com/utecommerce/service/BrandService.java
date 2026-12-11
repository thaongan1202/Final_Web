package com.utecommerce.service;

import com.utecommerce.dto.product.BrandDTO;
import com.utecommerce.dto.product.BrandFormRequest;
import com.utecommerce.entity.Brand;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.Optional;

public interface BrandService {

    List<BrandDTO> getAllActiveBrands();

    List<BrandDTO> getAllBrandsForAdmin();

    Optional<Brand> findBySlug(String slug);

    BrandFormRequest getBrandFormById(Long id);

    BrandDTO createBrand(BrandFormRequest request, MultipartFile logoFile);

    BrandDTO updateBrand(Long id, BrandFormRequest request, MultipartFile logoFile);

    void softDeleteBrand(Long id);
}
