import react from '@vitejs/plugin-react'
import { defineConfig } from 'vite'

// Geliştirmede /api ve /actuator istekleri Spring Boot'a (18080) yönlendirilir.
// Böylece tarayıcı açısından her şey aynı origin'dedir, CORS ayarı gerekmez.
export default defineConfig({
  plugins: [react()],
  server: {
    port: 15173,
    strictPort: true,
    proxy: {
      '/api': 'http://localhost:18080',
      '/actuator': 'http://localhost:18080',
    },
  },
})
