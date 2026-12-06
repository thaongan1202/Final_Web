package com.utecommerce.dto.review;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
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
public class CreateReviewRequest {

    @NotNull(message = "Vui lòng chọn đơn hàng đã nhận sản phẩm")
    private Long orderId;

    @NotNull(message = "Vui lòng chọn số sao đánh giá")
    @Min(value = 1, message = "Đánh giá tối thiểu 1 sao")
    @Max(value = 5, message = "Đánh giá tối đa 5 sao")
    private Integer rating;

    @NotBlank(message = "Vui lòng nhập nội dung đánh giá")
    @Size(min = 50, max = 2000, message = "Nội dung bình luận đánh giá phải từ 50 đến 2000 ký tự")
    private String comment;

    @Min(value = 1, message = "Đánh giá chất liệu từ 1 đến 5 sao")
    @Max(value = 5, message = "Đánh giá chất liệu từ 1 đến 5 sao")
    private Integer materialRating;

    @Min(value = 1, message = "Đánh giá form dáng từ 1 đến 5 sao")
    @Max(value = 5, message = "Đánh giá form dáng từ 1 đến 5 sao")
    private Integer fitRating;

    @Min(value = 1, message = "Đánh giá màu sắc từ 1 đến 5 sao")
    @Max(value = 5, message = "Đánh giá màu sắc từ 1 đến 5 sao")
    private Integer colorRating;
}
