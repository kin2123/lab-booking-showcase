package com.lab.reservation.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.lab.reservation.common.ApiException;
import com.lab.reservation.dto.BusinessDtos.CategoryDto;
import com.lab.reservation.dto.BusinessDtos.CategoryRequest;
import com.lab.reservation.entity.Category;
import com.lab.reservation.entity.Equipment;
import com.lab.reservation.mapper.CategoryMapper;
import com.lab.reservation.mapper.EquipmentMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
public class CategoryService {

    private final CategoryMapper categoryMapper;
    private final EquipmentMapper equipmentMapper;

    public List<CategoryDto> list() {
        return categoryMapper.selectList(Wrappers.<Category>lambdaQuery()
                        .orderByAsc(Category::getSortOrder).orderByAsc(Category::getId))
                .stream().map(this::toDto).toList();
    }

    @Transactional
    public CategoryDto create(CategoryRequest request) {
        if (categoryMapper.selectCount(Wrappers.<Category>lambdaQuery().eq(Category::getName, request.name())) > 0) {
            throw ApiException.badRequest("分类名称已存在");
        }
        Category category = new Category();
        apply(category, request);
        categoryMapper.insert(category);
        return toDto(category);
    }

    @Transactional
    public CategoryDto update(Long id, CategoryRequest request) {
        Category category = categoryMapper.selectById(id);
        if (category == null) {
            throw ApiException.notFound("分类不存在");
        }
        if (!request.name().equals(category.getName())
                && categoryMapper.selectCount(Wrappers.<Category>lambdaQuery().eq(Category::getName, request.name())) > 0) {
            throw ApiException.badRequest("分类名称已存在");
        }
        apply(category, request);
        categoryMapper.updateById(category);
        return toDto(category);
    }

    @Transactional
    public void delete(Long id) {
        Category category = categoryMapper.selectById(id);
        if (category == null) {
            throw ApiException.notFound("分类不存在");
        }
        if (equipmentMapper.selectCount(Wrappers.<Equipment>lambdaQuery().eq(Equipment::getCategoryId, id)) > 0) {
            throw ApiException.badRequest("该分类下仍有设备，无法删除");
        }
        categoryMapper.deleteById(id);
    }

    public CategoryDto toDto(Category category) {
        long count = equipmentMapper.selectCount(
                Wrappers.<Equipment>lambdaQuery().eq(Equipment::getCategoryId, category.getId()));
        return new CategoryDto(category.getId(), category.getName(), category.getDescription(),
                category.getSortOrder(), count);
    }

    private void apply(Category category, CategoryRequest request) {
        category.setName(request.name());
        category.setDescription(request.description());
        category.setSortOrder(request.sortOrder() == null ? 0 : request.sortOrder());
    }
}
