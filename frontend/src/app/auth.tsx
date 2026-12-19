import { Button, Result, Spin } from 'antd'
import { WebStorageStateStore } from 'oidc-client-ts'
import { type ReactNode, useEffect } from 'react'
import { AuthProvider, hasAuthParams, useAuth } from 'react-oidc-context'
import { configureHttp } from '../shared/api/http'

/**
 * Keycloak ile OpenID Connect "Authorization Code + PKCE" akışı.
 *
 * - Tarayıcı Keycloak'ın giriş sayfasına yönlenir; şifre bizim uygulamamıza hiç gelmez.
 * - PKCE: public istemcide gizli anahtar saklanamaz; bunun yerine her girişte üretilen tek
 *   kullanımlık bir doğrulayıcı, kodun çalınıp başkası tarafından kullanılmasını engeller.
 * - Token sessionStorage'da tutulur (sekme kapanınca silinir). XSS riskine karşı daha güçlü
 *   seçenek "Backend for Frontend" (token'ı sunucuda tutup httpOnly çerez kullanmak); ADR-0008'de tartışıldı.
 */
const oidcConfig = {
  authority: import.meta.env.VITE_OIDC_AUTHORITY ?? 'http://localhost:18180/realms/motobayi',
  client_id: 'motobayi-web',
  redirect_uri: `${window.location.origin}/`,
  post_logout_redirect_uri: `${window.location.origin}/`,
  scope: 'openid profile email',
  automaticSilentRenew: true,
  userStore: new WebStorageStateStore({ store: window.sessionStorage }),
  // Girişten dönüşte URL'deki ?code=...&state=... parametrelerini temizle.
  onSigninCallback: () => window.history.replaceState({}, document.title, window.location.pathname),
}

export function OidcProvider({ children }: { children: ReactNode }) {
  return <AuthProvider {...oidcConfig}>{children}</AuthProvider>
}

/** Oturum yoksa Keycloak'a yönlendirir; varsa token'ı http katmanına bağlar. */
export function AuthGate({ children }: { children: ReactNode }) {
  const auth = useAuth()

  // Render sırasında bağlıyoruz ki ilk API çağrısı başlamadan token hazır olsun.
  configureHttp({
    token: () => auth.user?.access_token,
    onUnauthorized: () => void auth.signinRedirect(),
  })

  useEffect(() => {
    if (!hasAuthParams() && !auth.isAuthenticated && !auth.activeNavigator && !auth.isLoading && !auth.error) {
      void auth.signinRedirect()
    }
  }, [auth])

  if (auth.error) {
    return (
      <Result
        status="error"
        title="Giriş yapılamadı"
        subTitle={auth.error.message}
        extra={<Button onClick={() => void auth.signinRedirect()}>Tekrar dene</Button>}
      />
    )
  }
  if (!auth.isAuthenticated) {
    return <Spin fullscreen description="Oturum açılıyor..." />
  }
  return <>{children}</>
}
