package com.lab.reservation.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.lab.reservation.common.ApiException;
import com.lab.reservation.dto.BusinessDtos.LabDto;
import com.lab.reservation.dto.BusinessDtos.LabRequest;
import com.lab.reservation.entity.Booking;
import com.lab.reservation.entity.Equipment;
import com.lab.reservation.entity.Lab;
import com.lab.reservation.entity.Waitlist;
import com.lab.reservation.mapper.BookingMapper;
import com.lab.reservation.mapper.EquipmentMapper;
import com.lab.reservation.mapper.LabMapper;
import com.lab.reservation.mapper.WaitlistMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
public class LabService {

    private final LabMapper labMapper;
    private final EquipmentMapper equipmentMapper;
    private final BookingMapper bookingMapper;
    private final WaitlistMapper waitlistMapper;
    private final BookingService bookingService;

    public List<LabDto> list() {
        return labMapper.selectList(Wrappers.<Lab>lambdaQuery().orderByAsc(Lab::getId))
                .stream().map(this::toDto).toList();
    }

    @Transactional
    public LabDto create(LabRequest request) {
        if (labMapper.selectCount(Wrappers.<Lab>lambdaQuery().eq(Lab::getCode, request.code())) > 0) {
            throw ApiException.badRequest("实验室编号已存在");
        }
        validate(request);
        Lab lab = new Lab();
        apply(lab, request);
        labMapper.insert(lab);
        return toDto(lab);
    }

    @Transactional
    public LabDto update(Long id, LabRequest request) {
        Lab lab = requireLab(id);
        if (!request.code().equals(lab.getCode())
                && labMapper.selectCount(Wrappers.<Lab>lambdaQuery().eq(Lab::getCode, request.code())) > 0) {
            throw ApiException.badRequest("实验室编号已存在");
        }
        validate(request);
        String previousStatus = lab.getStatus();
        apply(lab, request);
        labMapper.updateById(lab);
        if ("open".equals(previousStatus) && !"open".equals(lab.getStatus())) {
            bookingService.handleLabUnavailable(lab, "暂停开放");
        }
        return toDto(lab);
    }

    @Transactional
    public void delete(Long id) {
        Lab lab = requireLab(id);
        if (equipmentMapper.selectCount(Wrappers.<Equipment>lambdaQuery().eq(Equipment::getLabId, id)) > 0) {
            throw ApiException.badRequest("该实验室下仍有设备，无法删除");
        }
        if (bookingMapper.selectCount(Wrappers.<Booking>lambdaQuery().eq(Booking::getLabId, id)) > 0) {
            throw ApiException.badRequest("该实验室下仍有预约记录，无法删除");
        }
        if (waitlistMapper.selectCount(Wrappers.<Waitlist>lambdaQuery().eq(Waitlist::getLabId, id)) > 0) {
            throw ApiException.badRequest("该实验室下仍有候补记录，无法删除");
        }
        labMapper.deleteById(id);
    }

    public Lab requireLab(Long id) {
        Lab lab = labMapper.selectById(id);
        if (lab == null) {
            throw ApiException.notFound("实验室不存在");
        }
        return lab;
    }

    public LabDto toDto(Lab lab) {
        long count = equipmentMapper.selectCount(Wrappers.<Equipment>lambdaQuery().eq(Equipment::getLabId, lab.getId()));
        return new LabDto(lab.getId(), lab.getName(), lab.getCode(), lab.getBuilding(), lab.getRoom(),
                lab.getCapacity(), lab.getOpenTime(), lab.getCloseTime(), lab.getDescription(),
                lab.getStatus(), count);
    }

    private void validate(LabRequest request) {
        if (!request.openTime().isBefore(request.closeTime())) {
            throw ApiException.badRequest("实验室开放时间必须早于关闭时间");
        }
    }

    private void apply(Lab lab, LabRequest request) {
        lab.setName(request.name());
        lab.setCode(request.code());
        lab.setBuilding(request.building());
        lab.setRoom(request.room());
        lab.setCapacity(request.capacity());
        lab.setOpenTime(request.openTime());
        lab.setCloseTime(request.closeTime());
        lab.setDescription(request.description());
        lab.setStatus(request.status() == null ? "open" : request.status());
    }
}
