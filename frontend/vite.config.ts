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
  build: {
    // En büyük parça antd (~1,2 MB, gzip ~380 KB); tek parça halinde önbellekte durması bölünmesinden daha iyi.
    chunkSizeWarningLimit: 1300,
    rolldownOptions: {
      output: {
        // Büyük ve seyrek değişen kütüphaneler ayrı dosyalarda: uygulama kodu değişince tarayıcı bunları önbellekten
        // kullanır, yalnızca değişen küçük paketi indirir. Grafik kütüphanesi yalnızca rapor sayfası açılınca iner.
        advancedChunks: {
          groups: [
            { name: 'react', test: /node_modules[\\/](react|react-dom|react-router|react-router-dom|scheduler)[\\/]/ },
            { name: 'antd', test: /node_modules[\\/](antd|@ant-design|@rc-component|rc-[^\\/]+)[\\/]/ },
            { name: 'charts', test: /node_modules[\\/](recharts|d3-[^\\/]+|victory-vendor)[\\/]/ },
          ],
        },
      },
    },
  },
})
