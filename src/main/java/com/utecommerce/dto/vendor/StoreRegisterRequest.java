package com.utecommerce.dto.vendor;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class StoreRegisterRequest {

    @NotBlank(message = "Tên cửa hàng không được để trống")
    @Size(min = 3, max = 150, message = "Tên cửa hàng từ 3 đến 150 ký tự")
    private String name;

    @Size(max = 2000, message = "Mô tả cửa hàng tối đa 2000 ký tự")
    private String description;

    @Size(max = 1000, message = "URL ảnh đại diện tối đa 1000 ký tự")
    private String avatarUrl;

    @Size(max = 1000, message = "URL ảnh bìa tối đa 1000 ký tự")
    private String coverUrl;
}
