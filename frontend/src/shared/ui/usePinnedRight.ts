import { Grid } from 'antd'

/**
 * Listelerin sağında sabit duran sütunlar (tutar ve durum) için `fixed` değeri.
 *
 * Yalnızca durumu sabitlemek, dar pencerede onun hemen solundaki tutarı örtüyordu. Bu yüzden tutar ve durum birlikte
 * sabitlenir ve tablonun en sonunda durur; pencere daralınca aradaki sütunlar kayar. 992 px altında sabit sütunlar
 * ekranın çoğunu kaplayacağı için hiçbiri sabitlenmez.
 */
export function usePinnedRight(): 'right' | undefined {
  return Grid.useBreakpoint().lg ? 'right' : undefined
}
