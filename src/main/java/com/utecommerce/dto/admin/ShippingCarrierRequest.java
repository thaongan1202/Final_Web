package com.utecommerce.dto.admin;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ShippingCarrierRequest {

    @NotBlank(message = "Tên nhà vận chuyển không được để trống")
    @Size(max = 100, message = "Tên nhà vận chuyển tối đa 100 ký tự")
    private String name;

    @NotNull(message = "Phí vận chuyển cơ bản không được để trống")
    @DecimalMin(value = "0", message = "Phí vận chuyển không được âm")
    private BigDecimal baseFee;

    @NotNull(message = "Số ngày giao dự kiến không được để trống")
    @Min(value = 1, message = "Thời gian giao tối thiểu 1 ngày")
    @Max(value = 30, message = "Thời gian giao tối đa 30 ngày")
    @Builder.Default
    private Integer estimatedDays = 3;

    @Size(max = 1000, message = "Mô tả tối đa 1000 ký tự")
    private String description;

    @Builder.Default
    private Boolean active = true;
}
