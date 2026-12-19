import {
  AppstoreOutlined, BarChartOutlined, DashboardOutlined, DatabaseOutlined, FileProtectOutlined,
  SettingOutlined, ToolOutlined, WalletOutlined,
} from '@ant-design/icons'
import type { ReactNode } from 'react'

/** Modül görünümü: menü simgesi, ad ve gösterge panelindeki kısa açıklama. Modül kodları backend 'page.module' ile aynı. */
export const MODULES: Record<string, { label: string; icon: ReactNode; description: string }> = {
  dashboard: { label: 'Gösterge Paneli', icon: <DashboardOutlined />, description: 'Günün özeti' },
  service: { label: 'Servis', icon: <ToolOutlined />, description: 'İş emri, araç ve servis geçmişi' },
  warranty: { label: 'Garanti', icon: <FileProtectOutlined />, description: 'Başvuru, satır kararı, ek bilgi' },
  inventory: { label: 'Stok', icon: <DatabaseOutlined />, description: 'Depo, FIFO stok, transfer' },
  catalog: { label: 'Katalog', icon: <AppstoreOutlined />, description: 'Marka, model, parça, işçilik' },
  accounting: { label: 'Muhasebe', icon: <WalletOutlined />, description: 'Cari, fatura, tahsilat, aktarım' },
  reports: { label: 'Raporlar', icon: <BarChartOutlined />, description: 'İş emri, garanti, stok, ciro' },
  admin: { label: 'Yönetim', icon: <SettingOutlined />, description: 'Organizasyon, kullanıcı, rol' },
}
