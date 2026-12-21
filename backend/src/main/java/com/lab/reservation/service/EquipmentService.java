package com.lab.reservation.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.lab.reservation.common.ApiException;
import com.lab.reservation.common.PageResponse;
import com.lab.reservation.dto.BusinessDtos.AvailabilityDto;
import com.lab.reservation.dto.BusinessDtos.EquipmentDto;
import com.lab.reservation.dto.BusinessDtos.EquipmentRequest;
import com.lab.reservation.dto.BusinessDtos.MaintenanceDto;
import com.lab.reservation.dto.BusinessDtos.MaintenanceRequest;
import com.lab.reservation.entity.Booking;
import com.lab.reservation.entity.Category;
import com.lab.reservation.entity.Equipment;
import com.lab.reservation.entity.Lab;
import com.lab.reservation.entity.MaintenanceRecord;
import com.lab.reservation.entity.Waitlist;
import com.lab.reservation.mapper.BookingMapper;
import com.lab.reservation.mapper.CategoryMapper;
import com.lab.reservation.mapper.EquipmentMapper;
import com.lab.reservation.mapper.LabMapper;
import com.lab.reservation.mapper.MaintenanceRecordMapper;
import com.lab.reservation.mapper.WaitlistMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDate;
import java.util.List;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class EquipmentService {

    /** 设备状态白名单：与 BusinessDtos.EquipmentRequest 的 @Pattern、StatsService 的统计口径一致。 */
    private static final Set<String> VALID_STATUS = Set.of("available", "maintenance", "disabled");

    private final EquipmentMapper equipmentMapper;
    private final CategoryMapper categoryMapper;
    private final LabMapper labMapper;
    private final BookingMapper bookingMapper;
    private final MaintenanceRecordMapper maintenanceMapper;
    private final WaitlistMapper waitlistMapper;
    private final BookingService bookingService;

    public PageResponse<EquipmentDto> list(String keyword, Long categoryId, Long labId,
                                           String status, int pageNo, int pageSize) {
        LambdaQueryWrapper<Equipment> wrapper = Wrappers.lambdaQuery();
        if (StringUtils.hasText(keyword)) {
            wrapper.and(w -> w.like(Equipment::getName, keyword)
                    .or().like(Equipment::getCode, keyword)
                    .or().like(Equipment::getBrand, keyword)
                    .or().like(Equipment::getModel, keyword));
        }
        if (categoryId != null) {
            wrapper.eq(Equipment::getCategoryId, categoryId);
        }
        if (labId != null) {
            wrapper.eq(Equipment::getLabId, labId);
        }
        if (StringUtils.hasText(status)) {
            wrapper.eq(Equipment::getStatus, status);
        }
        wrapper.orderByAsc(Equipment::getId);
        Page<Equipment> page = equipmentMapper.selectPage(new Page<>(pageNo, pageSize), wrapper);
        return new PageResponse<>(page.getTotal(), page.getRecords().stream().map(this::toDto).toList());
    }

    public EquipmentDto get(Long id) {
        return toDto(requireEquipment(id));
    }

    @Transactional
    public EquipmentDto create(EquipmentRequest request) {
        if (equipmentMapper.selectCount(Wrappers.<Equipment>lambdaQuery().eq(Equipment::getCode, request.code())) > 0) {
            throw ApiException.badRequest("设备编号已存在");
        }
        if (categoryMapper.selectById(request.categoryId()) == null) {
            throw ApiException.badRequest("设备分类不存在");
        }
        if (labMapper.selectById(request.labId()) == null) {
            throw ApiException.badRequest("实验室不存在");
        }
        Equipment equipment = new Equipment();
        apply(equipment, request);
        equipmentMapper.insert(equipment);
        return toDto(equipment);
    }

    @Transactional
    public EquipmentDto update(Long id, EquipmentRequest request) {
        Equipment equipment = requireEquipment(id);
        if (!request.code().equals(equipment.getCode())
                && equipmentMapper.selectCount(Wrappers.<Equipment>lambdaQuery().eq(Equipment::getCode, request.code())) > 0) {
            throw ApiException.badRequest("设备编号已存在");
        }
        if (categoryMapper.selectById(request.categoryId()) == null) {
            throw ApiException.badRequest("设备分类不存在");
        }
        if (labMapper.selectById(request.labId()) == null) {
            throw ApiException.badRequest("实验室不存在");
        }
        String previous = equipment.getStatus();
        apply(equipment, request);
        equipmentMapper.updateById(equipment);
        handleStatusChange(equipment, previous);
        return toDto(equipment);
    }

    @Transactional
    public int[] updateStatus(Long id, String status) {
        if (!VALID_STATUS.contains(status)) {
            throw ApiException.badRequest("设备状态只能是 available、maintenance 或 disabled");
        }
        Equipment equipment = requireEquipment(id);
        String previous = equipment.getStatus();
        equipment.setStatus(status);
        equipmentMapper.updateById(equipment);
        return handleStatusChange(equipment, previous);
    }

    @Transactional
    public void delete(Long id) {
        requireEquipment(id);
        if (bookingMapper.selectCount(Wrappers.<Booking>lambdaQuery().eq(Booking::getEquipmentId, id)) > 0) {
            throw ApiException.badRequest("该设备已有预约记录，建议将状态设为停用而不是删除");
        }
        if (maintenanceMapper.selectCount(
                Wrappers.<MaintenanceRecord>lambdaQuery().eq(MaintenanceRecord::getEquipmentId, id)) > 0) {
            throw ApiException.badRequest("该设备已有维护记录，建议将状态设为停用而不是删除");
        }
        if (waitlistMapper.selectCount(Wrappers.<Waitlist>lambdaQuery().eq(Waitlist::getEquipmentId, id)) > 0) {
            throw ApiException.badRequest("该设备已有候补记录，建议将状态设为停用而不是删除");
        }
        equipmentMapper.deleteById(id);
    }

    public AvailabilityDto availability(Long id, LocalDate date) {
        return bookingService.availability(id, date);
    }

    public List<MaintenanceDto> maintenance(Long equipmentId) {
        requireEquipment(equipmentId);
        return maintenanceMapper.selectList(Wrappers.<MaintenanceRecord>lambdaQuery()
                        .eq(MaintenanceRecord::getEquipmentId, equipmentId)
                        .orderByDesc(MaintenanceRecord::getStartTime))
                .stream().map(this::toMaintenanceDto).toList();
    }

    @Transactional
    public int[] addMaintenance(Long equipmentId, MaintenanceRequest request) {
        Equipment equipment = requireEquipment(equipmentId);
        if (request.endTime() != null && !request.endTime().isAfter(request.startTime())) {
            throw ApiException.badRequest("维护结束时间必须晚于开始时间");
        }
        MaintenanceRecord record = new MaintenanceRecord();
        record.setEquipmentId(equipmentId);
        record.setRecordType(request.recordType() == null ? "maintenance" : request.recordType());
        record.setTitle(request.title());
        record.setDescription(request.description());
        record.setStartTime(request.startTime());
        record.setEndTime(request.endTime());
        record.setCost(request.cost());
        record.setOperator(request.operator());
        record.setStatus("done");
        maintenanceMapper.insert(record);
        if (Boolean.TRUE.equals(request.setMaintenance()) && !"maintenance".equals(equipment.getStatus())) {
            String previous = equipment.getStatus();
            equipment.setStatus("maintenance");
            equipmentMapper.updateById(equipment);
            return handleStatusChange(equipment, previous);
        }
        return new int[]{0, 0};
    }

    private int[] handleStatusChange(Equipment equipment, String previousStatus) {
        String status = equipment.getStatus();
        if (!status.equals(previousStatus) && ("maintenance".equals(status) || "disabled".equals(status))) {
            String reason = "maintenance".equals(status) ? "转为维护中" : "停用";
            return bookingService.handleEquipmentUnavailable(equipment, reason);
        }
        return new int[]{0, 0};
    }

    public Equipment requireEquipment(Long id) {
        Equipment equipment = equipmentMapper.selectById(id);
        if (equipment == null) {
            throw ApiException.notFound("设备不存在");
        }
        return equipment;
    }

    public EquipmentDto toDto(Equipment equipment) {
        Category category = categoryMapper.selectById(equipment.getCategoryId());
        Lab lab = labMapper.selectById(equipment.getLabId());
        long count = bookingMapper.selectCount(
                Wrappers.<Booking>lambdaQuery().eq(Booking::getEquipmentId, equipment.getId()));
        return new EquipmentDto(
                equipment.getId(), equipment.getCode(), equipment.getName(),
                equipment.getCategoryId(), category == null ? "" : category.getName(),
                equipment.getLabId(), lab == null ? "" : lab.getName(),
                lab == null ? "" : lab.getBuilding() + "-" + lab.getRoom(),
                equipment.getBrand(), equipment.getModel(), equipment.getDescription(),
                equipment.getSpecs(), equipment.getImageUrl(), equipment.getStatus(),
                equipment.getMaxHours(), equipment.getAdvanceDays(), equipment.getRequiresApproval(),
                equipment.getCustodian(), equipment.getPurchaseDate(), count);
    }

    private MaintenanceDto toMaintenanceDto(MaintenanceRecord record) {
        return new MaintenanceDto(record.getId(), record.getRecordType(), record.getTitle(),
                record.getDescription(), record.getStartTime(), record.getEndTime(),
                record.getCost(), record.getOperator(), record.getStatus());
    }

    private void apply(Equipment equipment, EquipmentRequest request) {
        equipment.setCode(request.code());
        equipment.setName(request.name());
        equipment.setCategoryId(request.categoryId());
        equipment.setLabId(request.labId());
        equipment.setBrand(request.brand());
        equipment.setModel(request.model());
        equipment.setDescription(request.description());
        equipment.setSpecs(request.specs());
        equipment.setImageUrl(request.imageUrl());
        // 编辑设备时未显式传 status 必须保留原状态：否则「维护中/停用」会被静默改回「可用」，
        // 绕过 handleStatusChange 的联动取消逻辑，让维修中的设备重新可被预约。
        // 新建设备没有原状态，仍回落默认值 available。
        String status = request.status();
        if (status == null || status.isBlank()) {
            status = equipment.getStatus() == null ? "available" : equipment.getStatus();
        }
        equipment.setStatus(status);
        equipment.setMaxHours(request.maxHours());
        equipment.setAdvanceDays(request.advanceDays());
        equipment.setRequiresApproval(request.requiresApproval() == null || request.requiresApproval());
        equipment.setCustodian(request.custodian());
        equipment.setPurchaseDate(request.purchaseDate());
    }
}
