/**
 * Rapor grafiklerinin ortak dili. Renkler: tek ana renk (uygulamanın vurgu rengi, theme.ts) + karşılaştırma için tek vurgu.
 * Kategorik renk paleti yalnızca kategori sayısı küçükken (durumlar) kullanılır.
 */
export const COLORS = {
  primary: '#0369a1',
  primarySoft: '#7dd3fc',
  accent: '#f59e0b',
  good: '#16a34a',
  bad: '#dc2626',
  grid: '#e5e7eb',
  axis: '#6b7280',
}

export const SERIES = ['#0369a1', '#0891b2', '#7c3aed', '#db2777', '#ea580c', '#65a30d', '#475569']

const months = ['Oca', 'Şub', 'Mar', 'Nis', 'May', 'Haz', 'Tem', 'Ağu', 'Eyl', 'Eki', 'Kas', 'Ara']

/** "2026-11-01" → "Kas 26" */
export const monthLabel = (iso: string) => `${months[Number(iso.slice(5, 7)) - 1]} ${iso.slice(2, 4)}`

const compact = new Intl.NumberFormat('tr-TR', { notation: 'compact', maximumFractionDigits: 1 })
export const formatCompact = (n: number) => compact.format(n)
export const formatPercent = (ratio: number) => `%${(ratio * 100).toLocaleString('tr-TR', { maximumFractionDigits: 1 })}`
export const formatDays = (d: number) => `${d.toLocaleString('tr-TR', { maximumFractionDigits: 1 })} gün`
export const formatHoursShort = (h: number) => `${h.toLocaleString('tr-TR', { maximumFractionDigits: 1 })} sa`

/**
 * Ay serisini boşluksuz yapar: verisi olmayan aylar sıfırla eklenir (grafikte "o ay hiç yoktu" görünsün,
 * ay atlanmasın). {@code count} ay, bu ay dahil geriye.
 */
export function fillMonths<T extends { month: string }>(rows: T[], count: number, empty: (month: string) => T): T[] {
  const byMonth = new Map(rows.map((r) => [r.month, r]))
  const now = new Date()
  const result: T[] = []
  for (let i = count - 1; i >= 0; i--) {
    const d = new Date(now.getFullYear(), now.getMonth() - i, 1)
    const key = `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-01`
    result.push(byMonth.get(key) ?? empty(key))
  }
  return result
}

export const axisProps = { stroke: COLORS.axis, fontSize: 12, tickLine: false, axisLine: false } as const
