<template>
  <div
    class="category-icon"
    :style="{ background: categoryGradient(name), width: `${size}px`, height: `${size}px`, borderRadius: `${size * 0.28}px` }"
  >
    <el-icon :style="{ fontSize: `${size * 0.46}px` }">
      <component :is="categoryIcon(name)" />
    </el-icon>
  </div>
</template>

<script setup lang="ts">
import { categoryGradient, categoryIcon } from '@/utils/format'

withDefaults(defineProps<{ name?: string; size?: number }>(), { name: '', size: 52 })
</script>

<style scoped>
.category-icon {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  color: #fff;
  flex-shrink: 0;
  box-shadow: 0 8px 18px -10px rgba(15, 23, 42, 0.5);
}
</style>
