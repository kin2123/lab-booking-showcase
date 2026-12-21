<template>
  <span class="status-pill" :style="{ color, background: `${color}14`, borderColor: `${color}33` }">
    <i :style="{ background: color }"></i>{{ label }}
  </span>
</template>

<script setup lang="ts">
defineProps<{ label: string; color: string }>()
</script>

<style scoped>
.status-pill {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  padding: 3px 10px;
  border: 1px solid;
  border-radius: 999px;
  font-size: 12px;
  font-weight: 600;
  white-space: nowrap;
}
.status-pill i {
  width: 6px;
  height: 6px;
  border-radius: 50%;
  display: inline-block;
}
</style>
