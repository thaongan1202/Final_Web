package com.utecommerce.dto.returns;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ReturnEvidenceResponse {
    private Long id;
    private String cloudinaryPublicId;
    private String secureUrl;
    private String mediaType;
}
