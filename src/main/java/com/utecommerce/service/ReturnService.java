package com.utecommerce.service;

import com.utecommerce.dto.returns.EligibleReturnOrderDTO;
import com.utecommerce.dto.returns.ReturnRequestResponse;
import com.utecommerce.dto.returns.ReturnStatisticsResponse;
import com.utecommerce.entity.ReturnStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

public interface ReturnService {

    ReturnRequestResponse createReturn(
            Long userId,
            Long orderId,
            String reason,
            List<MultipartFile> evidenceFiles);

    List<ReturnRequestResponse> getMyReturns(Long userId);

    ReturnRequestResponse getMyReturnById(Long userId, Long returnId);

    ReturnRequestResponse getMyReturnByOrderId(Long userId, Long orderId);

    List<EligibleReturnOrderDTO> getEligibleOrdersForReturn(Long userId);

    Page<ReturnRequestResponse> getAdminReturns(ReturnStatus status, Pageable pageable);

    Page<ReturnRequestResponse> getVendorReturns(Long vendorUserId, ReturnStatus status, Pageable pageable);

    ReturnRequestResponse getAdminReturnById(Long returnId);

    ReturnStatisticsResponse getStatistics();

    ReturnRequestResponse approve(Long returnId, Long adminUserId, String adminNote);

    ReturnRequestResponse reject(Long returnId, Long adminUserId, String decisionNote);

    ReturnRequestResponse approveByVendor(Long returnId, Long vendorUserId, String vendorNote);

    ReturnRequestResponse rejectByVendor(Long returnId, Long vendorUserId, String decisionNote);

    int getReturnWindowDays();
}
