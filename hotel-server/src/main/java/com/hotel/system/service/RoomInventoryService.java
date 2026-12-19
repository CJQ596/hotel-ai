package com.hotel.system.service;

import com.hotel.system.vo.RoomAvailabilityVO;

import java.time.LocalDate;
import java.util.List;

/**
 * 房型日库存查询与应用层入口。
 *
 * <p>读接口只读 {@code room_type_inventory}，不做扣减；扣减只发生在
 * {@link RoomOrderService#createOrder} 内，二者共用同一张表，因此前台看到的
 * 余量与下单时的判定不会出现「两套真源」。
 */
public interface RoomInventoryService {

    /**
     * 查询 [checkIn, checkOut) 的逐日库存。
     * 首次查询会按物理房间数幂等补齐库存行，避免空表导致余量显示为 0。
     */
    RoomAvailabilityVO availability(Long roomTypeId, LocalDate checkIn, LocalDate checkOut);

    /**
     * 批量查询多个房型在区间内的最小剩余量，用于列表页一次渲染所有卡片。
     *
     * @return roomTypeId -> 区间内最小剩余
     */
    java.util.Map<Long, Integer> minRemainBatch(List<Long> roomTypeIds,
                                               LocalDate checkIn, LocalDate checkOut);

    /** 该房型可售房间数（status=1 的物理房间数），也是日库存 total 的来源。 */
    int countSellableRooms(Long roomTypeId);
}
