import type { ThemeConfig } from 'antd'

/**
 * Tasarım dili: koyu lacivert kabuk + açık, sakin çalışma alanı + tek vurgu rengi (deniz mavisi).
 * Renkler bilinçli olarak az: durum renkleri (yeşil/turuncu/kırmızı) yalnızca anlam taşıdığında kullanılır.
 * Kontrast: metin/zemin en az 4.5:1 (WCAG AA).
 */
export const palette = {
  ink: '#0f172a',        // ana metin
  inkMuted: '#475569',   // ikincil metin
  inkSubtle: '#64748b',  // açıklama, eksen
  line: '#e2e8f0',       // kenarlık
  lineSoft: '#eef2f6',   // tablo satır çizgisi
  canvas: '#f4f6fa',     // sayfa zemini
  surface: '#ffffff',    // kart
  shell: '#0b1220',      // yan menü
  shellRaised: '#131c2e',
  accent: '#0369a1',     // birincil eylem, seçili öğe, grafik ana rengi
  accentSoft: '#e0f2fe',
  success: '#15803d',
  warning: '#b45309',
  danger: '#dc2626',
}

export const fontFamily =
  "'Plus Jakarta Sans Variable', 'Plus Jakarta Sans', system-ui, -apple-system, 'Segoe UI', Roboto, sans-serif"

export const theme: ThemeConfig = {
  token: {
    colorPrimary: palette.accent,
    colorInfo: palette.accent,
    colorSuccess: palette.success,
    // Ant Design açık zeminleri koyu ana renkten grimsi üretiyor; etiketler okunsun diye elle verildi.
    colorSuccessBg: '#ecfdf3',
    colorSuccessBorder: '#86efac',
    colorInfoBg: '#e0f2fe',
    colorInfoBorder: '#7dd3fc',
    colorWarning: palette.warning,
    colorError: palette.danger,
    colorText: palette.ink,
    colorTextSecondary: palette.inkMuted,
    colorTextTertiary: palette.inkSubtle,
    colorBorder: palette.line,
    colorBorderSecondary: palette.lineSoft,
    colorBgLayout: palette.canvas,
    colorLink: palette.accent,
    fontFamily,
    fontSize: 14,
    borderRadius: 8,
    borderRadiusLG: 12,
    controlHeight: 34,
    boxShadowTertiary: '0 1px 2px rgba(15, 23, 42, 0.04), 0 1px 3px rgba(15, 23, 42, 0.06)',
    motionDurationMid: '0.18s',
  },
  components: {
    Layout: {
      siderBg: palette.shell,
      triggerBg: palette.shellRaised,
      headerBg: palette.surface,
      headerHeight: 60,
      headerPadding: '0 28px',
      bodyBg: palette.canvas,
    },
    Menu: {
      darkItemBg: palette.shell,
      darkSubMenuItemBg: palette.shell,
      darkPopupBg: palette.shellRaised,
      darkItemColor: '#9aa7bd',
      darkItemHoverColor: '#ffffff',
      darkItemHoverBg: 'rgba(255,255,255,0.06)',
      darkItemSelectedBg: palette.accent,
      darkItemSelectedColor: '#ffffff',
      itemBorderRadius: 8,
      itemMarginInline: 10,
      itemHeight: 38,
      subMenuItemBorderRadius: 8,
      iconSize: 16,
    },
    Card: {
      headerFontSize: 15,
      headerHeightSM: 44,
    },
    Table: {
      headerBg: '#f8fafc',
      headerColor: palette.inkMuted,
      headerSplitColor: 'transparent',
      rowHoverBg: '#f1f5f9',
      borderColor: palette.lineSoft,
      cellPaddingBlockSM: 9,
    },
    Tabs: {
      titleFontSize: 14,
      horizontalItemPadding: '10px 2px',
      horizontalItemGutter: 28,
    },
    Button: {
      fontWeight: 600,
      primaryShadow: 'none',
      defaultShadow: 'none',
    },
    Statistic: {
      contentFontSize: 26,
      titleFontSize: 13,
    },
    Segmented: {
      itemSelectedColor: palette.ink,
    },
    Tag: {
      defaultBg: '#f1f5f9',
    },
  },
}
