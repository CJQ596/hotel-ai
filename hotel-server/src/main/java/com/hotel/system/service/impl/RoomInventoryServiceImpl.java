package com.hotel.system.service.impl;

import com.hotel.system.booking.StayDates;
import com.hotel.system.entity.Room;
import com.hotel.system.entity.RoomTypeInventory;
import com.hotel.system.enums.RoomStatusEnum;
import com.hotel.system.mapper.RoomTypeInventoryMapper;
import com.hotel.system.service.RoomInventoryService;
import com.hotel.system.service.RoomService;
import com.hotel.system.vo.RoomAvailabilityVO;
import com.hotel.system.vo.RoomAvailabilityVO.DayStock;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class RoomInventoryServiceImpl implements RoomInventoryService {
    private final RoomTypeInventoryMapper inventory;
    private final RoomService rooms;

    @Override
    public RoomAvailabilityVO availability(Long id, LocalDate checkIn, LocalDate checkOut) {
        StayDates stay = new StayDates(checkIn, checkOut);
        int capacity = countSellableRooms(id);
        Map<LocalDate, RoomTypeInventory> rows = inventory.selectRange(List.of(id), checkIn, checkOut)
                .stream().collect(Collectors.toMap(RoomTypeInventory::getBizDate, row -> row));
        List<DayStock> days = stay.nights().stream().map(date -> {
            RoomTypeInventory row = rows.get(date);
            DayStock day = new DayStock();
            day.setDate(date);
            day.setTotal(row == null ? capacity : row.getTotal());
            day.setBooked(row == null ? 0 : row.getBooked());
            day.setAvailable(Math.max(0, day.getTotal() - day.getBooked()));
            return day;
        }).toList();
        RoomAvailabilityVO result = new RoomAvailabilityVO();
        result.setRoomTypeId(id);
        result.setCheckIn(checkIn);
        result.setCheckOut(checkOut);
        result.setDays(days);
        result.setMinAvailable(days.stream().mapToInt(DayStock::getAvailable).min().orElse(0));
        return result;
    }

    @Override
    public Map<Long, Integer> minRemainBatch(List<Long> ids, LocalDate checkIn, LocalDate checkOut) {
        boolean dated = checkIn != null || checkOut != null;
        if (dated) new StayDates(checkIn, checkOut);
        if (ids.isEmpty()) return Map.of();
        Map<Long, Integer> result = new HashMap<>();
        ids.forEach(id -> result.put(id, 0));
        rooms.lambdaQuery().select(Room::getRoomTypeId)
                .in(Room::getRoomTypeId, ids)
                .ne(Room::getStatus, RoomStatusEnum.REPAIR.getCode())
                .list().forEach(room -> result.merge(room.getRoomTypeId(), 1, Integer::sum));
        if (dated) {
            for (RoomTypeInventory row : inventory.selectRange(ids, checkIn, checkOut)) {
                result.merge(row.getRoomTypeId(), Math.max(0, row.getTotal() - row.getBooked()), Math::min);
            }
        }
        return result;
    }

    @Override
    public int countSellableRooms(Long id) {
        return Math.toIntExact(rooms.lambdaQuery().eq(Room::getRoomTypeId, id)
                .ne(Room::getStatus, RoomStatusEnum.REPAIR.getCode()).count());
    }
}
