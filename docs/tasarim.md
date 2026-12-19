# Arayüz tasarımı

Arayüz, bütün gün açık kalan bir iş uygulaması için tasarlandı: amaç göz yormamak, veriyi hızlı taramak ve önemli
olanı (durum, tutar, gecikme) öne çıkarmak. Bütün ayarlar tek yerde: [`frontend/src/app/theme.ts`](../frontend/src/app/theme.ts)
(Ant Design tema token'ları) ve [`global.css`](../frontend/src/app/global.css) (token'ların kapsamadığı birkaç kural).

## İlkeler
- **Koyu kabuk, açık çalışma alanı:** yan menü koyu lacivert (`#0b1220`), sayfa zemini açık gri-mavi (`#f4f6fa`), kartlar beyaz.
  Göz, menüye değil içeriğe gider.
- **Tek vurgu rengi:** deniz mavisi (`#0369a1`): birincil düğme, seçili menü, bağlantı, belge numarası, grafiğin ana serisi.
  Kırmızı, turuncu ve yeşil yalnızca anlam taşıdığında kullanılır (gecikme, kritik stok, ödendi).
- **Kontrast:** metin ve zemin arasında en az 4.5:1 (WCAG AA). İkincil metin `#475569`, açıklama `#64748b`.
- **Yazı tipi:** Plus Jakarta Sans (değişken font, uygulamayla birlikte gelir; dış CDN yok, CSP ile uyumlu).
  Tablolarda ve tutarlarda `tabular-nums`: rakamlar alt alta hizalanır.
- **Yoğunluk:** tablo satırları sıkı, kart iç boşlukları ferah. Tablo başlıkları küçük ve ikincil renkte, veri öne çıkar.
- **Hareket az:** 150–250 ms geçişler yalnızca üzerine gelme ve seçim için. `prefers-reduced-motion` açıksa kapanır.
- **Klavye:** odak halkası (`:focus-visible`) her zaman görünür.

## Bileşenler
| Bileşen | Nerede | Not |
|---|---|---|
| Kabuk | `AppLayout.tsx` | Logo, daraltılabilir menü (dar ekranda kendiliğinden), gezinme yolu (detay sayfasında üst listeye bağlantı), kullanıcı menüsü |
| Logo | `Logo.tsx`, `public/favicon.svg` | Hız göstergesi: kadran ve ibre |
| Gösterge paneli | `DashboardPage.tsx` | Selamlama, rapor yetkisi olana 4 KPI (her biri ilgili rapora gider), modül kutuları, oturum ve yetkiler |
| Sayfa kartı | `className="page-card"` | Liste sayfalarının ana kartı; başlık sayfa başlığı boyutunda |
| KPI | `reports/chart.tsx` | Üstte ince renkli çizgi (`--kpi-accent`), büyük sayı, kısa açıklama |
| Belge numarası | `Typography.Text code` | Tek aralıklı, vurgu renginde, kutusuz |
| Durum sütunu | liste tabloları | Sağa sabit (`fixed: 'right'`): tablo yatay kaysa da durum görünür |

## Ekran görüntüleri
Uygulamayı çalıştırıp (README "Hızlı başlangıç") `kadikoy.sahip` ile girin: gösterge paneli, İş Emirleri, Faturalar ve
Raporlar ekranları bu ilkelerin uygulandığı yerlerdir.
