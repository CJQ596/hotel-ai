package com.hotel.system.service.impl;

import com.hotel.system.common.BusinessException;
import com.hotel.system.entity.Room;
import com.hotel.system.entity.RoomTypeInventory;
import com.hotel.system.enums.RoomStatusEnum;
import com.hotel.system.mapper.RoomTypeInventoryMapper;
import com.hotel.system.service.RoomInventoryService;
import com.hotel.system.service.RoomService;
import com.hotel.system.vo.RoomAvailabilityVO;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
public class RoomInventoryServiceImpl implements RoomInventoryService {

    /** 前台一次最多查看的日期跨度，防止被构造超长区间拖库 */
    private static final int MAX_QUERY_DAYS = 90;

    @Autowired
    private RoomTypeInventoryMapper inventoryMapper;

    @Autowired
    private RoomService roomService;

    @Override
    public RoomAvailabilityVO availability(Long roomTypeId, LocalDate checkIn, LocalDate checkOut) {
        if (roomTypeId == null) {
            throw new BusinessException(400, "房型ID不能为空");
        }
        if (checkIn == null || checkOut == null) {
            throw new BusinessException(400, "入住/退房日期不能为空");
        }
        if (!checkOut.isAfter(checkIn)) {
            throw new BusinessException(400, "退房日期必须晚于入住日期");
        }
        long days = ChronoUnit.DAYS.between(checkIn, checkOut);
        if (days > MAX_QUERY_DAYS) {
            throw new BusinessException(400, "单次查询不能超过 " + MAX_QUERY_DAYS + " 天");
        }

        int total = countSellableRooms(roomTypeId);
        List<LocalDate> dates = checkIn.datesUntil(checkOut).collect(Collectors.toList());
        if (!dates.isEmpty()) {
            inventoryMapper.ensureRows(roomTypeId, dates, total);
        }

        List<RoomTypeInventory> rows = inventoryMapper.selectRange(roomTypeId, checkIn, checkOut);
        RoomAvailabilityVO vo = new RoomAvailabilityVO();
        vo.setRoomTypeId(roomTypeId);
        vo.setCheckIn(checkIn);
        vo.setCheckOut(checkOut);

        List<RoomAvailabilityVO.DayStock> dayStocks = new ArrayList<>(rows.size());
        int min = Integer.MAX_VALUE;
        for (RoomTypeInventory row : rows) {
            RoomAvailabilityVO.DayStock d = new RoomAvailabilityVO.DayStock();
            d.setDate(row.getBizDate());
            d.setTotal(row.getTotal());
            d.setBooked(row.getBooked());
            int available = Math.max(row.getTotal() - row.getBooked(), 0);
            d.setAvailable(available);
            dayStocks.add(d);
            min = Math.min(min, available);
        }
        vo.setDays(dayStocks);
        vo.setMinAvailable(min == Integer.MAX_VALUE ? 0 : min);
        return vo;
    }

    @Override
    public Map<Long, Integer> minRemainBatch(List<Long> roomTypeIds,
                                             LocalDate checkIn, LocalDate checkOut) {
        Map<Long, Integer> result = new HashMap<>();
        if (roomTypeIds == null || roomTypeIds.isEmpty()
                || checkIn == null || checkOut == null || !checkOut.isAfter(checkIn)) {
            return result;
        }
        List<LocalDate> dates = checkIn.datesUntil(checkOut).collect(Collectors.toList());

        // 一次查出所有房型的物理房间，按房型归并出容量，避免逐个房型 count
        Map<Long, Integer> totalMap = roomService.lambdaQuery()
                .in(Room::getRoomTypeId, roomTypeIds)
                .ne(Room::getStatus, RoomStatusEnum.REPAIR.getCode())
                .list()
                .stream()
                .collect(Collectors.toMap(Room::getRoomTypeId, r -> 1, Integer::sum));

        for (Long roomTypeId : roomTypeIds) {
            int total = totalMap.getOrDefault(roomTypeId, 0);
            inventoryMapper.ensureRows(roomTypeId, dates, total);
            Integer min = inventoryMapper.selectMinRemain(roomTypeId, checkIn, checkOut);
            result.put(roomTypeId, min == null ? 0 : min);
        }
        return result;
    }

    @Override
    public int countSellableRooms(Long roomTypeId) {
        // 与下单侧口径一致：只有维修中的房间不计入容量，在住/待清扫仍是可售资源
        long count = roomService.lambdaQuery()
                .eq(Room::getRoomTypeId, roomTypeId)
                .ne(Room::getStatus, RoomStatusEnum.REPAIR.getCode())
                .count();
        return (int) count;
    }
}
