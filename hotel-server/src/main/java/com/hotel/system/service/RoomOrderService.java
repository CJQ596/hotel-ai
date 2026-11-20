package com.hotel.system.service;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.IService;
import com.hotel.system.dto.OrderCreateDTO;
import com.hotel.system.entity.RoomOrder;
import com.hotel.system.vo.OrderDetailVO;
import com.hotel.system.vo.OrderVO;

public interface RoomOrderService extends IService<RoomOrder> {

    String createOrder(Long userId, OrderCreateDTO dto);

    void payOrder(Long orderId);

    void payOrder(Long orderId, Long userId);

    void payOrderWithPoints(Long orderId, Integer usePoints);

    void payOrderWithPoints(Long orderId, Long userId, Integer usePoints);

    void cancelOrder(Long orderId);

    void cancelOrder(Long orderId, Long userId);

    void cancelOrder(String orderNo);

    void checkInOrder(Long orderId);

    void finishOrder(Long orderId);

    Page<OrderVO> pageUserOrders(Long userId, int pageNum, int pageSize, Integer orderStatus);

    Page<OrderVO> pageAllOrders(int pageNum, int pageSize, Integer orderStatus, String orderNo);

    OrderDetailVO getOrderDetail(Long orderId);

    OrderDetailVO getOrderDetail(Long orderId, Long userId);

    void initRoomStock(Long roomTypeId);

    void processTimeoutOrders();
}
