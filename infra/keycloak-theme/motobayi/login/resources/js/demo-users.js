/*
 * Yerel geliştirme için demo kullanıcı listesi: bir kullanıcıya tıklanınca form dolar ve gönderilir.
 *
 * Kullanıcılar ve ortak şifre infra/keycloak/motobayi-realm.json dosyasındaki sentetik kayıtlardır. Liste yalnızca
 * sayfa bu bilgisayardan (localhost) açıldığında görünür; tema yanlışlıkla başka bir ortama taşınırsa hiçbir şey eklemez.
 */
(() => {
  const PASSWORD = 'Test1234!'

  // Ana akıştaki roller yeter; diğer demo kullanıcılar README'de.
  const USERS = [
    ['admin', 'Platform yöneticisi', 'Distribütör, bayi ve kullanıcı ekler'],
    ['anadolu.admin', 'Distribütör', 'Marka, parça ve stok girer, bayiye mal gönderir'],
    ['anadolu.garanti', 'Garanti uzmanı', 'Bayilerin garanti başvurularını onaylar ya da reddeder'],
    ['kadikoy.sahip', 'Bayi sahibi', 'Servis, stok, cari ve faturaları yönetir'],
    ['kadikoy.teknisyen', 'Bayi teknisyeni', 'Yalnızca iş emirlerini ve parça kataloğunu görür'],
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
    const hint = el('p', 'demo-users__hint', 'Birine tıklayın, o kullanıcıyla girilir. Ortak şifre: ')
    hint.append(el('code', 'demo-users__password', PASSWORD))
    panel.append(el('h2', 'demo-users__title', 'Demo kullanıcılar'), hint)

    for (const [username, role, description] of USERS) {
      const button = el('button', 'demo-user')
      button.type = 'button'
      button.append(
        el('span', 'demo-user__role', role),
        el('span', 'demo-user__description', description),
        el('span', 'demo-user__name', username),
      )
      button.addEventListener('click', () => signIn(form, username))
      panel.append(button)
    }
    main.after(panel)
    document.body.classList.add('has-demo-users')
  }

  document.addEventListener('DOMContentLoaded', render)
})()
