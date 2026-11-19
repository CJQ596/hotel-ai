package com.hotel.system.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.hotel.system.dto.FoodOrderCreateDTO;
import com.hotel.system.entity.FoodOrder;
import com.hotel.system.vo.FoodOrderDetailVO;

public interface FoodOrderService extends IService<FoodOrder> {

    void createOrder(FoodOrderCreateDTO dto);

    void payOrder(Long id);

    void acceptOrder(Long id);

    void finishOrder(Long id);

    void cancelOrder(Long id);

    FoodOrderDetailVO getOrderDetail(Long id);
}
