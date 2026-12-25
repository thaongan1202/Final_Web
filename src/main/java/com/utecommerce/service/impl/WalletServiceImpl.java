package com.utecommerce.service.impl;

import com.utecommerce.entity.Order;
import com.utecommerce.entity.Store;
import com.utecommerce.entity.User;
import com.utecommerce.entity.WalletTransaction;
import com.utecommerce.entity.WalletTransactionType;
import com.utecommerce.repository.WalletTransactionRepository;
import com.utecommerce.service.WalletService;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;

@Service
@RequiredArgsConstructor
@Transactional(propagation = Propagation.MANDATORY)
public class WalletServiceImpl implements WalletService {

    private final WalletTransactionRepository walletTransactionRepository;
    private final EntityManager entityManager;

    @Override
    public void refundToCustomer(Order order, BigDecimal amount, String note) {
        if (amount == null || amount.signum() <= 0) {
            return;
        }
        User user = lockFresh(User.class, order.getUser().getId());
        BigDecimal balance = orZero(user.getWalletBalance()).add(amount);
        user.setWalletBalance(balance);
        walletTransactionRepository.save(WalletTransaction.builder()
                .user(user)
                .order(order)
                .type(WalletTransactionType.RETURN_REFUND)
                .amount(amount)
                .balanceAfter(balance)
                .note(note)
                .build());
    }

    @Override
    public void settleToStore(Order order) {
        BigDecimal amount = orZero(order.getStoreNetAmount());
        if (order.getStore() == null || amount.signum() <= 0) {
            return;
        }
        Store store = lockFresh(Store.class, order.getStore().getId());
        BigDecimal balance = orZero(store.getWalletBalance()).add(amount);
        store.setWalletBalance(balance);
        walletTransactionRepository.save(WalletTransaction.builder()
                .store(store)
                .order(order)
                .type(WalletTransactionType.ORDER_SETTLEMENT)
                .amount(amount)
                .balanceAfter(balance)
                .note("Doanh thu đơn #" + order.getOrderCode() + " (đã trừ chiết khấu sàn "
                        + orZero(order.getCommissionAmount()).toBigInteger() + "đ)")
                .build());
    }

    /** Khóa dòng và đọc lại số dư mới nhất để hai giao dịch cùng lúc không ghi đè nhau. */
    private <T> T lockFresh(Class<T> type, Long id) {
        entityManager.flush();
        T entity = entityManager.find(type, id);
        entityManager.refresh(entity, LockModeType.PESSIMISTIC_WRITE);
        return entity;
    }

    private static BigDecimal orZero(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }
}
