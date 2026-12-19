/** MotoBayi işareti: hız göstergesi (kadran + ibre). Favicon ile aynı çizim. */
export function Logo({ size = 30 }: { size?: number }) {
  return (
    <svg width={size} height={size} viewBox="0 0 64 64" aria-hidden="true">
      <rect width="64" height="64" rx="14" fill="#0369a1" />
      <path d="M14 44a18 18 0 1 1 36 0" fill="none" stroke="#bae6fd" strokeWidth="5" strokeLinecap="round" />
      <path d="M32 44 42 27" stroke="#fff" strokeWidth="5" strokeLinecap="round" />
      <circle cx="32" cy="44" r="4.5" fill="#fff" />
    </svg>
  )
}
