package com.hotel.system.service;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.IService;
import com.hotel.system.entity.HotelCustomer;

/**
 * 入住顾客业务接口
 * 定义核心业务：办理入住、办理退房、查询房间在住顾客
 */
public interface HotelCustomerService extends IService<HotelCustomer> {

    /**
     * 根据房间号查询当前在住顾客
     * @param roomNum 房间号
     * @return 在住顾客信息，无则返回null
     */
    HotelCustomer getCurrentLiveCustomerByRoom(String roomNum);

    Page<HotelCustomer> pageList(Page<HotelCustomer> page, HotelCustomer hotelCustomer);
}
