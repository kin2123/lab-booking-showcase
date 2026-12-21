import { defineStore } from 'pinia'
import { bookingApi } from '@/api'

export const useApprovalStore = defineStore('approval', {
  state: () => ({
    pendingCount: 0,
  }),
  actions: {
    async refresh() {
      const { data } = await bookingApi.pendingCount()
      this.pendingCount = data.count
    },
    decrease(by = 1) {
      this.pendingCount = Math.max(0, this.pendingCount - by)
    },
  },
})