import { apiClient } from './client'
import type { User } from './auth'

export const adminApi = {
  listUsers: async (): Promise<{
    users: User[]
    generationConcurrencyDefault: number
    generationConcurrencyMaximum: number
  }> => {
    const response = await apiClient.post<{
      users: User[]
      generationConcurrencyDefault: number
      generationConcurrencyMaximum: number
    }>('/user/list')
    return response.data
  },

  setGenerationConcurrency: (userId: number, generationConcurrency: number | null) =>
    apiClient.post<User>('/user/update-generation-concurrency', { userId, generationConcurrency }),
  createUser: async (data: {
    username: string
    email: string
    password: string
    role?: 'admin' | 'user'
  }): Promise<User> => {
    const response = await apiClient.post<User>('/user/create', data)
    return response.data
  },

  updateUser: async (data: {
    userId: number
    role?: 'admin' | 'user'
    isActive?: boolean
  }): Promise<User> => {
    const response = await apiClient.post<User>('/user/update', data)
    return response.data
  },

  deleteUser: async (userId: number): Promise<void> => {
    await apiClient.post('/user/delete', { userId })
  },
}
