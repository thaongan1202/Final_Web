package com.utecommerce.dto.admin;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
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
public class CommissionRequest {

    @NotBlank(message = "Tên gói chiết khấu không được để trống")
    @Size(max = 100, message = "Tên gói chiết khấu tối đa 100 ký tự")
    private String name;

    @NotNull(message = "Tỷ lệ chiết khấu (%) không được để trống")
    @DecimalMin(value = "0.00", message = "Tỷ lệ chiết khấu không được âm")
    @DecimalMax(value = "50.00", message = "Tỷ lệ chiết khấu tối đa 50%")
    private BigDecimal ratePercent;

    @Size(max = 1000, message = "Mô tả tối đa 1000 ký tự")
    private String description;

    @Builder.Default
    private Boolean active = true;
}
