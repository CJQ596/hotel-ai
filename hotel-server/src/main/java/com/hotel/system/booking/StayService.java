package com.hotel.system.booking;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.hotel.system.common.BusinessException;
import com.hotel.system.entity.HotelCustomer;
import com.hotel.system.dto.CleanTaskCreateDTO;
import com.hotel.system.service.CleanTaskService;
import com.hotel.system.entity.Room;
import com.hotel.system.entity.RoomOrder;
import com.hotel.system.enums.CustomerCheckInStatus;
import com.hotel.system.enums.OrderStatusEnum;
import com.hotel.system.enums.RoomStatusEnum;
import com.hotel.system.mapper.RoomOrderMapper;
import com.hotel.system.service.HotelCustomerService;
import com.hotel.system.service.RoomService;
import com.hotel.system.util.AesUtil;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** 订单、物理房态、住客登记共用一个事务。所有入口先锁订单，再锁房间。 */
@Service
@RequiredArgsConstructor
@Transactional
public class StayService {
    private final RoomOrderMapper orders;
    private final RoomService rooms;
    private final HotelCustomerService customers;
    private final AesUtil aes;
    private final CleanTaskService cleaning;

    private RoomOrder locked(Long id) {
        RoomOrder order = orders.selectOne(Wrappers.<RoomOrder>lambdaQuery()
                .eq(RoomOrder::getId, id).last("FOR UPDATE"));
        if (order == null) throw new BusinessException(404, "订单不存在");
        return order;
    }

    public void checkIn(Long id, List<Guest> guests) {
        if (guests == null || guests.isEmpty() || guests.size() > 10) {
            throw new BusinessException("每单请登记 1 至 10 位住客");
        }
        Set<String> cards = new HashSet<>();
        for (Guest guest : guests) {
            if (guest == null) throw new BusinessException("住客信息不能为空");
            guest.validate();
            if (!cards.add(guest.idCard())) throw new BusinessException("住客证件重复");
        }

        RoomOrder order = locked(id);
        if (!OrderStatusEnum.PAID_CONFIRM.getCode().equals(order.getOrderStatus())
                && !OrderStatusEnum.CONFIRMED.getCode().equals(order.getOrderStatus())) {
            throw new BusinessException(409, "请先确认订单已支付");
        }
        LocalDate today = LocalDate.now(StayDates.ZONE);
        if (today.isBefore(order.getCheckIn()) || !today.isBefore(order.getCheckOut())) {
            throw new BusinessException(409, "请在预订的入住日期范围内办理");
        }
        // 兼容旧版付款时已经分配房号的订单。
        Long prior = order.getRoomId();
        Room room = rooms.lambdaQuery().eq(Room::getRoomTypeId, order.getRoomTypeId())
                .eq(prior != null, Room::getId, prior)
                .eq(prior == null, Room::getStatus, RoomStatusEnum.FREE.getCode())
                .orderByAsc(Room::getId).last("LIMIT 1 FOR UPDATE").one();
        if (room == null || (!RoomStatusEnum.FREE.getCode().equals(room.getStatus())
                && !RoomStatusEnum.OCCUPIED.getCode().equals(room.getStatus()))) {
            throw new BusinessException(409, "暂无空闲房间，请先检查房态");
        }
        if (orders.selectCount(Wrappers.<RoomOrder>lambdaQuery().eq(RoomOrder::getRoomId, room.getId())
                .eq(RoomOrder::getOrderStatus, OrderStatusEnum.CHECK_IN.getCode())) > 0) {
            throw new BusinessException(409, "该房间已有住客");
        }
        room.setStatus(RoomStatusEnum.OCCUPIED.getCode());
        rooms.updateById(room);
        order.setOrderStatus(OrderStatusEnum.CHECK_IN.getCode());
        order.setRoomId(room.getId());
        order.setUpdateTime(LocalDateTime.now(StayDates.ZONE));
        orders.updateById(order);

        for (Guest guest : guests) {
            HotelCustomer customer = new HotelCustomer();
            customer.setRoomId(room.getId());
            customer.setRoomNum(room.getRoomNum());
            customer.setOrderNo(order.getOrderNo());
            customer.setCustomerName(guest.name().trim());
            customer.setCustomerPhone(guest.phone());
            customer.setCustomerIdCard(aes.encrypt(guest.idCard()));
            customer.setStatus(CustomerCheckInStatus.CHECK_IN.getCode());
            customer.setCheckInTime(order.getUpdateTime());
            customers.save(customer);
        }
    }

    public void finish(Long id) {
        RoomOrder order = locked(id);
        if (!OrderStatusEnum.CHECK_IN.getCode().equals(order.getOrderStatus())) {
            throw new BusinessException(409, "只有入住中的订单可办理退房");
        }
        if (!rooms.lambdaUpdate().eq(Room::getId, order.getRoomId())
                .eq(Room::getRoomTypeId, order.getRoomTypeId())
                .eq(Room::getStatus, RoomStatusEnum.OCCUPIED.getCode())
                .set(Room::getStatus, RoomStatusEnum.CLEANING.getCode()).update()) {
            throw new BusinessException(409, "房态不一致，请核对入住记录");
        }
        LocalDateTime now = LocalDateTime.now(StayDates.ZONE);
        customers.lambdaUpdate().eq(HotelCustomer::getOrderNo, order.getOrderNo())
                .eq(HotelCustomer::getStatus, CustomerCheckInStatus.CHECK_IN.getCode())
                .set(HotelCustomer::getStatus, CustomerCheckInStatus.CHECK_OUT.getCode())
                .set(HotelCustomer::getCheckOutTime, now).update();
        order.setOrderStatus(OrderStatusEnum.FINISH.getCode());
        order.setUpdateTime(now);
        orders.updateById(order);
        CleanTaskCreateDTO task = new CleanTaskCreateDTO();
        task.setRoomId(order.getRoomId());
        cleaning.createTask(task);
    }
}
