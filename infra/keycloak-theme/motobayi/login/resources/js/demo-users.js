/*
 * Yerel geliştirme için demo kullanıcı listesi: bir kullanıcıya tıklanınca form dolar ve gönderilir.
 *
 * Kullanıcılar ve ortak şifre infra/keycloak/motobayi-realm.json dosyasındaki sentetik kayıtlardır. Liste yalnızca
 * sayfa bu bilgisayardan (localhost) açıldığında görünür; tema yanlışlıkla başka bir ortama taşınırsa hiçbir şey eklemez.
 */
(() => {
  const PASSWORD = 'Test1234!'

  const GROUPS = [
    {
      title: 'Platform', note: 'Sistemi işleten taraf',
      users: [
        ['admin', 'Platform Yöneticisi', 'Distribütör, bayi, kullanıcı ve rolleri yönetir. Stok ve cari kaydı açamaz.'],
      ],
    },
    {
      title: 'Anadolu Moto Dağıtım', note: 'Distribütör',
      users: [
        ['anadolu.admin', 'Distribütör Yöneticisi', 'Marka, model, parça ve depo açar; mal kabul yapar, bayilere sevk eder.'],
        ['anadolu.garanti', 'Garanti Uzmanı', 'Bayilerin garanti başvurularını ve ön onay isteklerini karara bağlar.'],
      ],
    },
    {
      title: 'Kadıköy Motor', note: 'Bayi · Anadolu ve Ege',
      users: [
        ['kadikoy.sahip', 'Bayi Sahibi', 'Bayinin bütün işlerini görür: servis, garanti, stok, muhasebe, rapor.'],
        ['kadikoy.danisman', 'Servis Danışmanı', 'Müşteriyi karşılar, iş emri açar, garanti başvurusu yapar.'],
        ['kadikoy.teknisyen', 'Teknisyen', 'İş emirlerinde çalışır, parça kataloğuna bakar.'],
        ['kadikoy.depo', 'Depo Sorumlusu', 'Stoğu izler, gelen malı teslim alır, depolar arası transfer yapar.'],
        ['kadikoy.muhasebe', 'Muhasebe', 'Cari açar, fatura keser, tahsilat ve ödeme girer.'],
      ],
    },
    {
      title: 'Ege Motor Distribütörlük', note: 'Distribütör',
      users: [
        ['ege.admin', 'Distribütör Yöneticisi', 'İkinci distribütör. Kataloğu ve stoğu Anadolu’dan tamamen ayrıdır.'],
      ],
    },
    {
      title: 'Bornova Moto', note: 'Bayi · yalnızca Ege',
      users: [
        ['bornova.sahip', 'Bayi Sahibi', 'Başka bir bayi. Kadıköy’ün kayıtlarını göremez.'],
      ],
    },
  ]

  const LOCAL_HOSTS = ['localhost', '127.0.0.1', '[::1]']

  const el = (tag, className, text) => {
    const node = document.createElement(tag)
    node.className = className
    if (text) node.textContent = text
    return node
  }

  function signIn(form, username) {
    form.querySelector('#username').value = username
    form.querySelector('#password').value = PASSWORD
    form.requestSubmit()
  }

  function render() {
    const form = document.getElementById('kc-form-login')
    const main = document.querySelector('.pf-v5-c-login__main')
    // Kullanıcı adı alanı olmayan sayfalarda (yeniden şifre isteme gibi) liste gösterilmez.
    if (!LOCAL_HOSTS.includes(location.hostname) || !form?.querySelector('#username') || !main) return

    const panel = el('section', 'demo-users')
    panel.setAttribute('aria-label', 'Demo kullanıcılar')
    const head = el('div', 'demo-users__head')
    const groups = el('div', 'demo-users__groups')
    const hint = el('p', 'demo-users__hint', 'Girmek istediğiniz kullanıcıya tıklayın. Hepsinin şifresi: ')
    hint.append(el('code', 'demo-users__password', PASSWORD))
    head.append(el('h2', 'demo-users__title', 'Demo kullanıcılar'), hint)
    panel.append(head)

    for (const group of GROUPS) {
      const section = el('div', `demo-users__group demo-users__group--${Math.min(group.users.length, 3)}`)
      const title = el('h3', 'demo-users__org', group.title)
      title.append(el('span', 'demo-users__note', group.note))
      const list = el('div', 'demo-users__list')
      for (const [username, role, description] of group.users) {
        const button = el('button', 'demo-user')
        button.type = 'button'
        button.append(
          el('span', 'demo-user__role', role),
          el('span', 'demo-user__description', description),
          el('span', 'demo-user__name', username),
        )
        button.addEventListener('click', () => signIn(form, username))
        list.append(button)
      }
      section.append(title, list)
      groups.append(section)
    }
    panel.append(groups)
    main.after(panel)
    document.body.classList.add('has-demo-users')
  }

  document.addEventListener('DOMContentLoaded', render)
})()
