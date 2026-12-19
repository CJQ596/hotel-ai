package com.hotel.system.booking;

import com.hotel.system.common.BusinessException;
import com.hotel.system.entity.Room;
import com.hotel.system.entity.RoomType;
import com.hotel.system.entity.RoomTypeInventory;
import com.hotel.system.enums.RoomStatusEnum;
import com.hotel.system.mapper.RoomTypeInventoryMapper;
import com.hotel.system.service.RoomInventoryService;
import com.hotel.system.service.RoomService;
import com.hotel.system.service.RoomTypeService;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;
import java.util.Objects;
import java.util.stream.Stream;

/** 容量变更与下单通过房型行的排他锁和共享锁互斥。 */
@Service
@RequiredArgsConstructor
@Transactional(isolation = Isolation.READ_COMMITTED)
public class RoomCapacityService {
    private final RoomService rooms;
    private final RoomTypeService types;
    private final RoomInventoryService inventory;
    private final RoomTypeInventoryMapper calendar;

    private RoomType lockType(Long id) {
        if (id == null) throw new BusinessException("请选择房型");
        RoomType type = types.lambdaQuery().eq(RoomType::getId, id).last("FOR UPDATE").one();
        if (type == null) throw new BusinessException(404, "房型不存在");
        return type;
    }

    private Room editable(Long id) {
        Room room = rooms.lambdaQuery().eq(Room::getId, id).last("FOR UPDATE").one();
        if (room == null) throw new BusinessException(404, "房间不存在");
        if (RoomStatusEnum.OCCUPIED.getCode().equals(room.getStatus())) {
            throw new BusinessException(409, "在住房间无法变更");
        }
        if (RoomStatusEnum.CLEANING.getCode().equals(room.getStatus())) {
            throw new BusinessException(409, "清扫中的房间请先完成保洁任务");
        }
        return room;
    }

    public void save(Room input, boolean create) {
        Room old = create ? null : editable(input.getId());
        if (create) input.setId(null);
        if (old != null && input.getRoomTypeId() == null) input.setRoomTypeId(old.getRoomTypeId());
        if (input.getStatus() != null && !List.of(1, 4).contains(input.getStatus())) {
            throw new BusinessException("请通过入住或保洁流程变更房态");
        }
        List<Long> ids = Stream.of(old == null ? null : old.getRoomTypeId(), input.getRoomTypeId())
                .filter(Objects::nonNull).distinct().sorted().toList();
        if (ids.isEmpty()) throw new BusinessException("请选择房型");
        for (Long id : ids) {
            RoomType type = lockType(id);
            if (id.equals(input.getRoomTypeId())) input.setHotelId(type.getHotelId());
        }
        input.setIsDeleted(null);
        if (create) rooms.save(input);
        else rooms.updateById(input);
        ids.forEach(this::refresh);
    }

    public void remove(List<Long> ids) {
        if (ids == null || ids.isEmpty() || ids.stream().anyMatch(Objects::isNull)) {
            throw new BusinessException("请选择房间");
        }
        List<Long> affected = ids.stream().distinct().sorted().map(this::editable)
                .map(Room::getRoomTypeId).distinct().sorted().toList();
        affected.forEach(this::lockType);
        rooms.removeByIds(ids);
        affected.forEach(this::refresh);
    }

    private void refresh(Long id) {
        int total = inventory.countSellableRooms(id);
        LocalDate today = LocalDate.now(StayDates.ZONE);
        if (calendar.exists(Wrappers.<RoomTypeInventory>lambdaQuery()
                .eq(RoomTypeInventory::getRoomTypeId, id).ge(RoomTypeInventory::getBizDate, today)
                .gt(RoomTypeInventory::getBooked, total))) {
            throw new BusinessException(409, "变更后的房间数少于已预订数量，请先处理相关订单");
        }
        calendar.refreshTotal(id, today, total);
    }
}
