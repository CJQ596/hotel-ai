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

    void payOrderWithPoints(Long orderId, Integer usePoints);

    void cancelOrder(Long orderId);

    void cancelOrder(String orderNo);

    void checkInOrder(Long orderId);

    void finishOrder(Long orderId);

    Page<OrderVO> pageUserOrders(Long userId, int pageNum, int pageSize, Integer orderStatus);

    Page<OrderVO> pageAllOrders(int pageNum, int pageSize, Integer orderStatus, String orderNo);

    OrderDetailVO getOrderDetail(Long orderId);

    void initRoomStock(Long roomTypeId);

    void processTimeoutOrders();
}
