import { create } from 'zustand'

/** The access token lives in memory only: never localStorage, never a cookie (spec, Auth and security). */
type AuthState = {
  accessToken: string | null
  setAccessToken: (token: string) => void
  clear: () => void
}

export const useAuthStore = create<AuthState>((set) => ({
  accessToken: null,
  setAccessToken: (accessToken) => set({ accessToken }),
  clear: () => set({ accessToken: null }),
}))
