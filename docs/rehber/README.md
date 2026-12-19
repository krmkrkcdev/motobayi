# MotoBayi Rehberi

Bu rehber projeyi sade bir dille anlatır: sistem ne yapar, Kafka neden var, her aşamada ne eklendi, ekranlar neden böyle
görünüyor ve hangi Java teknolojisi hangi sorunu çözüyor. Ekranlardaki bütün kişi, firma ve rakamlar sentetiktir.

Dosya yolları, sınıf adları ve ayrıntılı gerekçeler için teknik belgeler ayrıca duruyor:
[Java teknolojileri](../java-teknolojileri.md), [aşama belgeleri](../asamalar/README.md), [karar kayıtları](../adr/README.md).

**İçindekiler**

1. [MotoBayi ne yapar?](#1-motobayi-ne-yapar)
2. [Sistemin parçaları](#2-sistemin-parçaları)
3. [Kafka](#3-kafka)
4. [Aşamalar](#4-aşamalar)
5. [Tasarım](#5-tasarım)
6. [Java teknolojileri](#6-java-teknolojileri)
7. [Bir iş emrinin yolculuğu](#7-bir-iş-emrinin-yolculuğu)
8. [Sözlük](#8-sözlük)

## 1. MotoBayi ne yapar?

Motosiklet satan ve tamir eden bayilerin günlük işini yönetir. Üç tür kullanıcı vardır:

```mermaid
flowchart TB
    P["Platform<br/>sistemi işletir"] --> A["Distribütör<br/>markanın sahibi"]
    P --> E["Başka bir distribütör"]
    A --> K["Bayi<br/>satar ve tamir eder"]
    A --> S["Bayi"]
    E --> S
    E --> B["Bayi"]
```

- **Distribütör** markanın sahibidir. Parça fiyatlarını, işçilik sürelerini ve garanti kurallarını o belirler.
- **Bayi** motosikleti tamir eder. Bir bayi birden çok distribütörle çalışabilir.
- **Platform** hepsini barındırır, ama bayinin işine karışmaz.

**Örnek bir gün.** Müşteri motosikletini Kadıköy Motor'a getirir. Bayi bir *iş emri* açar, yapılacak işçiliği ve
parçaları yazar. Balata müşterinin cebinden, arızalı parça garantiden karşılanacaktır. İş bitince iki şey olmalıdır:
müşteriye fatura hazırlanmalı ve garanti parası distribütörden istenmelidir. MotoBayi bu ikisini kendiliğinden hazırlar.

## 2. Sistemin parçaları

MotoBayi **tek bir uygulamadır**, ama içi odalara ayrılmış bir bina gibidir. Her odaya *modül* diyoruz. Bir modül
diğerinin dolabını açamaz, yalnızca kapısından bir şey isteyebilir.

```mermaid
flowchart TB
    U["Tarayıcı<br/>React ekranları"] --> APP
    subgraph APP["MotoBayi uygulaması (Java)"]
        direction LR
        M1["Kimlik"] ~~~ M2["Katalog"] ~~~ M3["Stok"] ~~~ M4["Servis"]
        M5["Garanti"] ~~~ M6["Muhasebe"] ~~~ M7["Raporlar"]
    end
    APP --> PG[("PostgreSQL<br/>kalıcı kayıtlar")]
    APP --> RD[("Redis<br/>kısa süreli hafıza")]
    APP --> KF[["Kafka<br/>olay hattı"]]
    APP --> S3[("Dosya deposu<br/>fotoğraflar")]
    APP --> KC["Keycloak<br/>giriş"]
```

| Parça | Günlük hayattaki karşılığı | Bizdeki işi |
|---|---|---|
| PostgreSQL | Arşiv dolabı | Her şeyin asıl kaydı burada |
| Redis | Masadaki not kâğıdı | Kullanıcının yetkilerini 10 dakika hatırlar |
| Kafka | Duyuru panosu | "Şu oldu" haberlerini modüllere taşır |
| Dosya deposu | Fotoğraf albümü | İş emri fotoğrafları |
| Keycloak | Binanın güvenlik görevlisi | Giriş yapanın kim olduğunu doğrular |

**Neden ayrı ayrı uygulamalar (mikroservis) değil?** Tek bir uygulamayı kurmak, test etmek ve izlemek çok daha kolay.
Odalar arasındaki sınırlar sağlam olduğu için, ileride gerekirse bir modül ayrı bir uygulamaya çıkarılabilir.

## 3. Kafka

### 3.1 Kafka nedir?

Kafka bir **duyuru panosudur**. Bir program panoya "şu oldu" diye not asar. İlgilenen programlar notu kendi hızında okur.
Notu asan, kimin okuduğunu bilmez ve okunmasını beklemez. Okunan not panodan silinmez; belirlenen süre boyunca durur,
bu yüzden başka biri de aynı notu okuyabilir.

| Kafka terimi | Panodaki karşılığı |
|---|---|
| Olay (event) | Asılan not: "IE-2026-000015 tamamlandı" |
| Topic | Panonun bir bölümü: "tamamlanan iş emirleri" |
| Üretici (producer) | Notu asan |
| Tüketici (consumer) | Notu okuyan |
| Tüketici grubu | Aynı işi paylaşan okuyucular. Her grup her notu bir kez alır |
| Offset | Ayraç: "en son şu notu okudum" |
| Bölüm (partition) | Bölümün içindeki sütunlar. Aynı sütundaki notlar sırayla okunur |

### 3.2 Genel olarak neden kullanılır?

Önce Kafka olmadan ne olduğuna bakalım. Bir program diğerlerini tek tek arar ve hepsinin yanıtını bekler:

```mermaid
flowchart LR
    subgraph Dogrudan["Doğrudan çağrı"]
        direction LR
        A1["Servis"] -->|"bekler"| B1["Garanti"]
        A1 -->|"bekler"| C1["Muhasebe"]
        A1 -->|"bekler"| D1["Yarın eklenecek modül"]
    end
```

```mermaid
flowchart LR
    subgraph Kafkali["Kafka ile"]
        direction LR
        A2["Servis"] -->|"notu asar, işine döner"| K2[["Kafka"]]
        K2 --> B2["Garanti"]
        K2 --> C2["Muhasebe"]
        K2 --> D2["Yarın eklenecek modül"]
    end
```

Kafka'nın yaygın kullanım nedenleri:

1. **Bağı gevşetir.** Haber veren taraf, haberi kimin kullandığını bilmez. Yeni bir okuyucu eklemek için onu değiştirmek gerekmez.
2. **Bekletmez.** Yavaş bir okuyucu, haberi vereni yavaşlatmaz.
3. **Haberi saklar.** Okuyucu kapalıysa notlar birikir; açılınca kaldığı yerden devam eder.
4. **Yükü dağıtır.** Aynı gruba yeni okuyucular ekleyince iş bölüşülür.
5. **Çok büyük akışları taşır.** Saniyede çok sayıda mesaj için tasarlanmıştır.

Tipik yerler: e-ticarette "sipariş verildi" haberini stok, kargo ve e-posta sistemlerine dağıtmak; bankada işlemleri
sahtecilik kontrolüne akıtmak; binlerce cihazdan gelen ölçümleri toplamak.

**Ne zaman gerekmez?** Yanıt hemen lazımsa (ör. "bu parça stokta var mı?") doğrudan sormak daha doğrudur. Küçük ve tek
parça bir uygulamada Kafka, bakımı gereken fazladan bir sistemdir.

### 3.3 Biz neden kullandık?

Çözdüğümüz sorun şu: iş emri tamamlanınca garanti başvurusu ve fatura taslağı hazırlanmalı. Servis modülü bunları kendisi
çağırsaydı:

- Muhasebedeki bir hata, bitmiş bir iş emrinin tamamlanmasını engellerdi.
- Servis modülü garantiyi ve muhasebeyi tanımak zorunda kalırdı. Her yeni ihtiyaçta servis kodu değişirdi.
- Kullanıcı "Tamamla" düğmesine basınca bütün bu işlerin bitmesini beklerdi.

Kafka ile servis yalnızca "iş emri tamamlandı" der. Garanti ve muhasebe bu haberi ayrı ayrı okur ve kendi işini yapar.

```mermaid
flowchart LR
    S["Servis"] -->|"iş emri tamamlandı"| K1[["Kafka"]]
    K1 --> G["Garanti<br/>başvuru taslağı"]
    K1 --> M1["Muhasebe<br/>müşteri faturası taslağı"]
```

Projede dört tür haber dolaşıyor:

| Haber | Kim yayınlar | Kim dinler, ne yapar |
|---|---|---|
| İş emri tamamlandı | Servis | Garanti: başvuru taslağı. Muhasebe: müşteriye fatura taslağı |
| Garanti kararı verildi | Garanti | Muhasebe: bayiden distribütöre fatura taslağı |
| Transfer teslim alındı | Stok | Muhasebe: gönderen adına fatura taslağı |
| Fatura kesildi | Muhasebe | Muhasebe aktarımı: faturayı dış muhasebe programına gönderir |

Faturalar **taslak** olarak oluşur. Kesmek geri alınamayan bir adım olduğu için onu bir insan yapar.

### 3.4 Haber kaybolmasın: giden kutusu (outbox)

Burada ince bir sorun var. "İş emrini kaydet" ile "Kafka'ya haber ver" iki ayrı sisteme yazmaktır. İkisinin arasında
elektrik kesilirse iş emri tamamlanmış görünür, ama kimsenin haberi olmaz.

Çözüm, ofislerdeki **giden evrak kutusu**. Haberi doğrudan göndermeyiz. İş emriyle birlikte, aynı veritabanı işleminde bir
tabloya yazarız: ya ikisi de yazılır ya hiçbiri. Ayrı bir görevli her saniye kutuya bakar ve bekleyenleri Kafka'ya götürür.

```mermaid
sequenceDiagram
    autonumber
    participant S as Servis
    participant V as Veritabanı
    participant G as Görevli (her saniye)
    participant K as Kafka
    participant M as Garanti ve Muhasebe
    S->>V: iş emri tamamlandı + giden kutusuna not (tek işlem)
    G->>V: bekleyen not var mı?
    G->>K: notu gönder
    G->>V: "gönderildi" işaretle
    K->>M: notu teslim et
    M->>V: taslağı oluştur
```

Kafka o sırada kapalıysa da sorun olmaz. İş emri tamamlanır, not kutuda bekler, Kafka açılınca gider.

### 3.5 İki olası aksilik ve çözümü

**Aynı haber iki kez gelirse?** Görevli notu gönderip "gönderildi" diye işaretleyemeden kapanırsa not yeniden gider.
Her notun bir numarası vardır. Taslak üreten okuyucular işledikleri numaraları bir deftere yazar; numara defterdeyse notu
atlar. Böylece aynı iş emri için iki fatura oluşmaz. Dış muhasebe aktarımı da aynı korumayı faturanın kimliğiyle yapar.

**Haber bozuksa?** Okuyucu işleyemediği notu 0,5, 1 ve 2 saniye arayla yeniden dener. Yine olmazsa not
"işlenemeyenler" bölümüne (adı `-dlt` ile biten topic) ayrılır. Arkasındaki haberler beklemez, bozuk not da kaybolmaz.

### 3.6 Şart mıydı?

Dürüst cevap: bu ölçekte (yaklaşık 70 bayi, bayi başına günde 20 iş emri) Kafka **zorunlu değildi**. Modüller tek
uygulamada çalıştığı için Spring'in kendi olay mekanizması (Spring Modulith) da benzer işi görürdü. Kafka'yı iki nedenle seçtik:

- **Sınırlar gerçek olsun.** Garanti ya da muhasebe yarın ayrı bir uygulama olursa haberleşme aynen çalışır.
- **Konu öğrenilsin.** Giden kutusu, tekrar ayıklama ve işlenemeyen mesajlar kurumsal projelerde sık karşılaşılan konular.
  Burada hepsi kodda açıkça görülebiliyor.

Bedeli: ayakta tutulması gereken bir sistem daha ve sonucun birkaç saniye sonra görünmesi. Ekran bu arada "hazırlanıyor" yazar.

**Kafka neyi korumaz?** Bütün modüller aynı uygulamada çalışıyor. Uygulamanın kendisi kapanırsa hepsi durur. Açıldığında ise
bekleyen haberler kaldığı yerden işlenir.

### 3.7 Kendi gözünle gör

Altyapı çalışırken `http://localhost:18085` adresinde Kafka'nın içi görünür. Her haber türü bir satır, yanında da
`-dlt` ile biten "işlenemeyenler" bölümü var:

![Kafka arayüzünde MotoBayi topic'leri](gorseller/kafka-ui.jpg)

**Tek cümleyle:** Kafka'yı, bir modülde olan işi diğerlerine onları bekletmeden ve haberi kaybetmeden duyurmak için kullandık.

## 4. Aşamalar

Proje küçük adımlarla büyüdü. Her adım bir öncekinin üstüne oturur ve testler geçmeden bitmiş sayılmaz.

```mermaid
flowchart LR
    A0["0<br/>İskelet"] --> A1["1<br/>Kimlik"] --> A2["2<br/>Katalog"] --> A3["3<br/>Stok"] --> A4["4<br/>İş emri"]
    A5["5<br/>Garanti"] --> A6["6<br/>Muhasebe"] --> A7["7<br/>Raporlar"] --> A8["8<br/>Sağlamlık"]
```

### Aşama 0: İskelet
- **Soru:** Kod yazmaya başlamadan önce ev nasıl kurulmalı?
- **Ne yaptık:** Modül yapısını, veritabanı ve diğer altyapıyı, her değişiklikte testleri çalıştıran otomatik kontrolü kurduk.
- **Akılda kalsın:** Mimari kurallar belgede değil **test** olarak duruyor. Biri kuralı bozarsa test kırmızı olur.

### Aşama 1: Kimlik ve yetki
- **Soru:** Kim girdi, hangi ekranı açabilir, hangi kayıtları görebilir?
- **Ne yaptık:** Keycloak girişi, roller ve ekran yetkileri. Üç seviye var: görüntüle, düzenle, onayla.
- **Örnek:** Kadıköy'ün sahibi yalnızca Kadıköy'ün kayıtlarını görür. Yetkisi değişirse sonraki isteğinde geçerli olur.
- **Akılda kalsın:** "Kimsin?" ile "ne yapabilirsin?" ayrı sorular. İlkini Keycloak, ikincisini uygulama yanıtlar.

### Aşama 2: Katalog
- **Soru:** Parça, işçilik ve garanti kurallarını kim tanımlar?
- **Ne yaptık:** Marka, model, parça, işçilik süresi, saat ücreti ve garanti kuralları. Hepsi veridir; kodda marka adı yoktur.
- **Örnek:** İşçilik ücreti = standart süre × saat ücreti. 0,93 saat × 950 ₺ = 883,50 ₺.
- **Akılda kalsın:** Saat ücreti değişince eski ücret silinmez, yeni tarihle yenisi eklenir. Geçmiş hesaplar bozulmaz.

### Aşama 3: Stok
- **Soru:** Depoda kaç parça var ve kaça mal oldu?
- **Ne yaptık:** Depolar, stok hareketleri, depolar arası transfer ve kritik stok uyarısı.
- **Örnek (FIFO, ilk giren ilk çıkar):** Depoda 100 ₺'den 10, 120 ₺'den 10 parça var. 15 parça çıkarsa maliyet
  10 × 100 + 5 × 120 = 1.600 ₺ olur.
- **Akılda kalsın:** Son parçayı aynı anda iki kişi almak isterse veritabanı birini bekletir. Stok eksiye düşmez.

### Aşama 4: İş emri
- **Soru:** Motosiklet gelişinden teslimine kadar nasıl takip edilir?
- **Ne yaptık:** İş emri akışı, müşteri onayı, distribütör ön onayı, fotoğraflar ve servis geçmişi.

```mermaid
flowchart TB
    K["Kabul"] --> T["Teşhis"]
    T -->|"garanti işi varsa ve<br/>distribütör istiyorsa"| D["Distribütör onayı"]
    D --> M["Müşteri onayı"]
    T --> M
    M --> I["İşlem"]
    M -->|"parça yoksa"| P["Parça bekliyor"]
    P --> I
    I --> B["Tamamlandı"] --> TE["Teslim"]
```

- **Örnek:** Aynı iş emrinde bir satırı müşteri, diğerini garanti, bir başkasını bayi ödeyebilir.
- **Akılda kalsın:** Müşteri onayladıktan sonra satırlar kilitlenir. Değişiklik için teşhise dönülür ve onay yeniden alınır.

### Aşama 5: Garanti
- **Soru:** Bayi garantide harcadığı parayı distribütörden nasıl ister?
- **Ne yaptık:** İş emri bitince başvuru taslağı kendiliğinden oluşur. Distribütör her satıra tam onay, kısmi onay ya da
  red verir; gerekirse ek bilgi ister.
- **Akılda kalsın:** Kafka projeye bu aşamada girdi ([bölüm 3](#3-kafka)).

### Aşama 6: Muhasebe
- **Soru:** İşten doğan para nasıl kayda geçer?
- **Ne yaptık:** Cari hesaplar, faturalar, tahsilatlar ve faturaların dış muhasebe programına aktarımı. Dış program gerçek
  değil; gecikme ve hata üretebilen bir simülatör.
- **Örnek (ayna fatura):** Bayi distribütöre fatura kesince, aynı fatura distribütörün defterine alış olarak kendiliğinden işlenir.
- **Akılda kalsın:** Kesilmiş fatura değiştirilmez. Düzeltme iade faturasıyla yapılır.

### Aşama 7: Raporlar
- **Soru:** İşler nasıl gidiyor?
- **Ne yaptık:** Açık iş emirleri, garanti onay oranı, stok değeri, ciro ve servis verimliliği.
- **Akılda kalsın:** Ağır hesaplar önceden yapılıp saklanır ve 5 dakikada bir yenilenir. Ekranda "veriler şu saat itibarıyla" yazar.

### Aşama 8: Performans ve sağlamlık
- **Soru:** Veri büyüyünce ya da biri sistemi zorlayınca ne olur?
- **Ne yaptık:** Hızlı arama, kullanıcı başına istek sınırı, güvenlik başlıkları ve eski kayıt temizliği.
- **Örnek:** 200 bin iş emrinde numara araması 87,9 ms'den 0,3 ms'ye indi. Kitabın sonundaki dizin gibi: bütün sayfaları
  okumak yerine dizine bakılır.
- **Akılda kalsın:** Önce ölçtük, sonra düzelttik.

## 5. Tasarım

Ekranlar bütün gün açık duracak bir iş programı için tasarlandı. Amaç süslemek değil; gözü yormamak ve önemli olanı öne çıkarmak.

### Gösterge paneli
Girişte dört sayı görünür: açık iş emri, karar bekleyen garanti, kritik stok ve ayın cirosu. Her kutu ilgili rapora götürür.

![Gösterge paneli](gorseller/panel.jpg)

Kurallar bu ekranda görülebilir:

| Kural | Neden |
|---|---|
| Menü koyu, çalışma alanı açık | Göz menüye değil içeriğe gider |
| Tek vurgu rengi: mavi | Mavi "buraya basabilirsin" demektir |
| Kırmızı, turuncu, yeşil yalnızca anlam taşır | Kritik stok kırmızıdır, çünkü gerçekten uyarıdır |
| Sayılar büyük, açıklamalar küçük ve gri | Önce sonuç okunur |

### İş emri
Üstteki adım çizgisi "neredeyiz?" sorusunu yanıtlar. Sağ üstte yalnızca o anda yapılabilecek işlemler durur.

![İş emri detayı](gorseller/is-emri-detay.jpg)

### Listeler
Satırlar sıkıdır, böylece bir ekranda çok kayıt görünür. Durum sütunu sağda sabittir; tablo yana kaysa da kaybolmaz.

![Fatura listesi](gorseller/faturalar.jpg)

### Garanti başvurusu
Yanıt bekleyen bir soru varsa sayfanın en üstünde, dikkat çeken bir kutuda durur.

![Garanti başvurusu](gorseller/garanti-detay.jpg)

### Raporlar
Üstte özet sayılar, altta grafik, en altta ayrıntı tablosu. Okuma sırası hep aynıdır: genelden ayrıntıya.

![Ciro raporu](gorseller/rapor-ciro.jpg)

## 6. Java teknolojileri

Her başlık aynı üç soruyu yanıtlar: ne işe yarar, bizde nerede, olmasaydı ne olurdu?

### Java 21 ve sanal thread'ler
- **Ne işe yarar:** Thread, programın içindeki bir çalışandır. Eskiden veritabanını bekleyen çalışan boş boş dururdu. Sanal
  thread'de çalışan, beklerken başka bir işe bakar.
- **Bizde:** Ekrandan gelen istekler ve zamanlanmış işler sanal thread'de çalışır. Kafka okuyucuları bilerek normal thread'de: sanal thread'deyken kapanırken birbirlerini kilitleyebildiklerini testlerde gördük ([karar kaydı](../adr/0017-kafka-dinleyicileri-platform-thread.md)).
- **Olmasaydı:** Aynı anda çok kişi beklerken yeni gelenler kuyruğa girerdi.

### Spring Boot
- **Ne işe yarar:** Uygulamanın iskeletidir. Web sunucusu, veritabanı bağlantısı ve güvenlik gibi parçaları hazır getirip birleştirir.
- **Bizde:** Bütün uygulama. Tek dosya olarak paketlenip çalıştırılır.
- **Olmasaydı:** Bu parçaların hepsini elle bağlamak gerekirdi.

### Hexagonal mimari ve ArchUnit
- **Ne işe yarar:** İş kurallarını ortaya, teknolojiyi dışarıya koyar. Priz gibi düşün: cihaz elektriğin nereden geldiğini bilmez.

```mermaid
flowchart LR
    W["Web isteği"] --> U["İş akışı"]
    KF["Kafka haberi"] --> U
    U --> D["İş kuralları<br/>saf Java"]
    U --> P["Priz (arayüz)"]
    DB["Veritabanı"] -.->|"takılır"| P
    DS["Dosya deposu"] -.->|"takılır"| P
```

- **Bizde:** Modüllerin ortak düzeni. ArchUnit testi sınırları korur.
- **Olmasaydı:** Veritabanını değiştirmek iş kurallarını da değiştirmek demek olurdu.

### Spring Security ve Keycloak
- **Ne işe yarar:** Keycloak girişte kullanıcıya süreli, imzalı bir giriş kartı verir (JWT). Uygulama her istekte kartın imzasını kontrol eder.
- **Bizde:** Kart "kim olduğunu" söyler. "Ne yapabileceği" bizim veritabanımızdadır.
- **Olmasaydı:** Yetkiler kartın üstünde yazsaydı, yetki değişikliği kart yenilenene kadar geçerli olmazdı.

### JPA ve JDBC
- **Ne işe yarar:** İkisi de veritabanıyla konuşur. JPA otomatik vites gibidir, JDBC manuel vites.
- **Bizde:** İş emri gibi iç içe kayıtlarda JPA; stok, muhasebe ve raporlarda JDBC.
- **Olmasaydı:** Yalnızca JPA kullansaydık stok kilidi gibi hassas SQL'leri kontrol etmek zorlaşırdı.

### Flyway
- **Ne işe yarar:** Veritabanındaki tablo değişikliklerini numaralı dosyalar olarak saklar ve sırayla uygular.
- **Bizde:** Uygulama açılırken eksik adımları kendisi uygular. Uygulanmış adım değiştirilmez, yenisi eklenir.
- **Olmasaydı:** "Bende çalışıyor, sende neden çalışmıyor?" sorunu yaşanırdı.

### Redis
- **Ne işe yarar:** Sık sorulan bilgiyi bellekte tutar. Her seferinde arşive inmek yerine masadaki nota bakmak gibi.
- **Bizde:** Kullanıcının yetkileri 10 dakika saklanır. Yetki değişince not silinir.
- **Olmasaydı:** Her tıklamada aynı yetki sorguları veritabanına giderdi.

### Kafka
[Bölüm 3](#3-kafka)'te anlatıldı.

### Resilience4j
- **Ne işe yarar:** Güvenilmez bir dış sistemle konuşurken uygulamayı korur. Üç önlem birlikte çalışır:

```mermaid
flowchart LR
    F["Fatura"] --> R["Yeniden dene<br/>en çok 3 kez"] --> C["Sigorta<br/>çok hata varsa<br/>30 sn ara ver"] --> T["Süre sınırı<br/>3 sn"] --> D["Dış muhasebe"]
```

- **Bizde:** Faturaların dış muhasebe programına aktarımı. Kullanıcı başına istek sınırı da aynı kütüphaneyle yapılır.
- **Olmasaydı:** Dış program yanıt vermeyince aktarımlar belirsiz süre beklerdi.

Sigortanın durumu ekrandan izlenir:

![Muhasebe aktarımı ve devre kesici](gorseller/aktarim.jpg)

### S3 dosya deposu
- **Ne işe yarar:** Büyük dosyaları veritabanı yerine dosya için yapılmış bir depoda tutar.
- **Bizde:** İş emri fotoğrafları. Görüntülemek için 10 dakika geçerli özel bir adres üretilir.
- **Olmasaydı:** Veritabanı fotoğraflarla şişer, yedek almak yavaşlardı.

### OpenTelemetry ve Grafana
- **Ne işe yarar:** Her isteğe bir takip numarası verir; kargo takibi gibi, isteğin ne kadar sürdüğü görülür.
- **Bizde:** Web istekleri ve sayaçlar Grafana'da izlenir. Takip şimdilik web isteğinde biter, Kafka okuyucularına uzanmaz.
- **Olmasaydı:** "Sistem yavaş" şikâyetinin nedenini tahmin etmek zorunda kalırdık.

### Testler: JUnit, Testcontainers
- **Ne işe yarar:** Kodun doğru çalıştığını otomatik kontrol eder. Testcontainers, test için gerçek PostgreSQL, Kafka, Redis ve
  dosya deposu açıp iş bitince kapatır.
- **Bizde:** 209 test: 96 birim, 7 mimari, 106 entegrasyon.
- **Olmasaydı:** Bir yeri düzeltirken başka bir yeri bozduğumuzu geç fark ederdik.

## 7. Bir iş emrinin yolculuğu

Bayi "Tamamla" düğmesine bastığında hepsi sırayla devreye girer:

```mermaid
sequenceDiagram
    autonumber
    participant B as Bayi (ekran)
    participant G as Güvenlik
    participant S as Servis
    participant V as Veritabanı
    participant K as Kafka
    participant D as Garanti ve Muhasebe
    B->>G: Tamamla
    G->>S: kimliği ve yetkisi uygun
    S->>S: iş kuralları: şu an tamamlanabilir mi?
    S->>V: iş emri + stoktan düşüm + giden kutusu (tek işlem)
    S-->>B: tamamlandı
    V--)K: en geç yaklaşık 1 sn sonra haber gider
    K--)D: iş emri tamamlandı
    D->>V: başvuru ve fatura taslakları
    B->>D: ekran yeniden sorar, taslaklar görünür
```

5\. adımda kullanıcı yanıtını almıştır. Sonrası arka planda yürür.

## 8. Sözlük

| Kelime | Anlamı |
|---|---|
| API | Programların birbirine soru sorduğu kapı |
| Cache (önbellek) | Sık kullanılan bilginin geçici kopyası |
| DLT | İşlenemeyen Kafka mesajlarının ayrıldığı bölüm |
| Domain | İş kurallarının bulunduğu, teknolojiden bağımsız kod |
| FIFO | İlk giren ilk çıkar |
| Idempotent | Aynı istek iki kez gelse de sonucu bir kez oluşan |
| JWT | İmzalı ve süreli dijital giriş kartı |
| Migration | Veritabanı tablolarında numaralı bir değişiklik adımı |
| Modüler monolit | Tek uygulama, içinde sınırları belli modüller |
| Outbox | Gönderilecek olayların veritabanında beklediği giden kutusu |
| Transaction | Ya hepsi olur ya hiçbiri olmaz denilen işlem grubu |
