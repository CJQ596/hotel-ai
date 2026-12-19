package com.hotel.system.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.hotel.system.entity.Payment;
import com.hotel.system.common.BusinessException;
import com.hotel.system.enums.PayStatusEnum;
import com.hotel.system.mapper.PaymentMapper;
import com.hotel.system.service.PaymentService;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Service
public class PaymentServiceImpl extends ServiceImpl<PaymentMapper, Payment> implements PaymentService {

    @Override
    public void createPayment(String orderNo, Long userId, BigDecimal orderAmount,
                              BigDecimal payAmount, Integer pointsUsed) {
        Payment payment = new Payment();
        payment.setOrderNo(orderNo);
        payment.setUserId(userId);
        payment.setOrderAmount(orderAmount);
        payment.setPayAmount(payAmount);
        payment.setPointsUsed(pointsUsed != null ? pointsUsed : 0);
        payment.setPayType("SIMULATION");
        payment.setStatus(PayStatusEnum.UNPAID.getCode());
        payment.setCreateTime(LocalDateTime.now());
        save(payment);
    }

    @Override
    public Payment getByOrderNo(String orderNo) {
        LambdaQueryWrapper<Payment> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(Payment::getOrderNo, orderNo).orderByDesc(Payment::getId).last("LIMIT 1");
        return getOne(wrapper);
    }

    @Override
    public void markPaid(String orderNo, String transactionId) {
        Payment payment = getByOrderNo(orderNo);
        if (payment == null || !lambdaUpdate().eq(Payment::getId, payment.getId())
                .eq(Payment::getStatus, PayStatusEnum.UNPAID.getCode())
                .set(Payment::getStatus, PayStatusEnum.PAID.getCode())
                .set(Payment::getTransactionId, transactionId)
                .set(Payment::getPayTime, LocalDateTime.now()).update()) {
            throw new BusinessException(409, "支付流水不存在或状态异常");
        }
    }

    @Override
    public void markRefunded(String orderNo) {
        Payment payment = getByOrderNo(orderNo);
        if (payment != null) {
            payment.setStatus(PayStatusEnum.REFUNDED.getCode());
            payment.setRefundTime(LocalDateTime.now());
            updateById(payment);
        }
    }
}
