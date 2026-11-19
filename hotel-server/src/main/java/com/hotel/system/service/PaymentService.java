package com.hotel.system.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.hotel.system.entity.Payment;

import java.math.BigDecimal;

public interface PaymentService extends IService<Payment> {

    void createPayment(String orderNo, Long userId, BigDecimal orderAmount,
                       BigDecimal payAmount, Integer pointsUsed);

    Payment getByOrderNo(String orderNo);

    void markPaid(String orderNo, String transactionId);

    void markRefunded(String orderNo);
}
