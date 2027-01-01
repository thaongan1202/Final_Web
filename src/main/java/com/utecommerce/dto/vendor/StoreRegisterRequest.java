package com.utecommerce.dto.vendor;

import com.utecommerce.entity.Store;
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

    @Size(max = 100, message = "Tỉnh/Thành phố tối đa 100 ký tự")
    private String city;

    @Size(max = 300, message = "Địa chỉ cửa hàng tối đa 300 ký tự")
    private String address;

    @Size(max = 30, message = "Số điện thoại cửa hàng tối đa 30 ký tự")
    private String phone;

    @Size(max = 120, message = "Giờ mở cửa tối đa 120 ký tự")
    private String openingHours;

    private Store.StoreType storeType;

    private Double latitude;

    private Double longitude;

    private Boolean supportClickCollect;

    private Boolean hasParking;

    private Boolean supportAlteration;

    private Boolean supportInStoreExchange;
}
