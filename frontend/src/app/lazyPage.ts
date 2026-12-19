import { lazy, type ComponentType } from 'react'

/**
 * Sayfa bileşenini ayrı bir pakete böler (React.lazy + dinamik import). Sayfalarımız adlandırılmış dışa aktarım
 * kullandığı için ({@code export function PartsPage}), lazy'nin beklediği "default" biçimine çevrilir.
 */
// eslint-disable-next-line @typescript-eslint/no-explicit-any
export function lazyPage<M extends Record<string, ComponentType<any>>>(load: () => Promise<M>, name: keyof M) {
  return lazy(() => load().then((m) => ({ default: m[name] })))
}
