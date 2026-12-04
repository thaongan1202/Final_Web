package com.utecommerce.dto.returns;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CreateReturnRequest {

    @NotNull(message = "Vui lòng chọn đơn hàng cần đổi trả")
    private Long orderId;

    @NotBlank(message = "Vui lòng nhập lý do đổi trả")
    @Size(min = 10, max = 2000, message = "Lý do đổi trả phải từ 10 đến 2000 ký tự")
    private String reason;
}
