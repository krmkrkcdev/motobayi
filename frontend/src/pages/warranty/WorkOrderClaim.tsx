import { SendOutlined } from '@ant-design/icons'
import { useQuery } from '@tanstack/react-query'
import { Alert, Button, Form, Input, Tag, Typography } from 'antd'
import { Link } from 'react-router-dom'
import { can, useMe } from '../../app/me'
import { api, type PageResponse } from '../../shared/api/http'
import { formatDate, formatMoney } from '../catalog/shared'
import { CLAIM_STATUS, COVERAGE, daysLeft } from './shared'
import type { Claim, ClaimSummary } from './types'
import { useClaimMutation } from './useClaimMutation'

/**
 * İş emri ekranında garanti başvurusu. Taslak, iş emri tamamlanınca olaydan birkaç saniye sonra oluşur (bu yüzden kısa
 * aralıkla yeniden sorulur); bayi onu bu sayfadan ayrılmadan distribütöre gönderir.
 */
export function WorkOrderClaim({ workOrderId, expected }: { workOrderId: string; expected: boolean }) {
  const me = useMe()
  const relevant = expected && can(me.data, 'WARRANTY_CLAIMS')
  const claims = useQuery({
    queryKey: ['warranty', 'claims', `workOrderId=${workOrderId}`],
    queryFn: () => api.get<PageResponse<ClaimSummary>>(`/api/v1/warranty/claims?workOrderId=${workOrderId}`),
    enabled: relevant,
    refetchInterval: (q) => (q.state.data?.content.length ? false : 2000),
  })
  if (!relevant) return null
  const claim = claims.data?.content[0]
  if (!claim) return <Alert type="info" showIcon title="Garanti başvurusu taslağı hazırlanıyor…" />
  const mine = me.data?.organization.id === claim.dealerId && can(me.data, 'WARRANTY_CLAIMS', 'EDIT')
  if (claim.status === 'DRAFT' && mine) return <Draft claimId={claim.id} />
  const link = <Link to={`/warranty/claims/${claim.id}`}>{claim.number}</Link>
  return claim.status === 'INFO_REQUESTED' && mine
    ? <Alert type="warning" showIcon title={<>Distribütör garanti başvurusu {link} için ek bilgi istedi</>}
             action={<Link to={`/warranty/claims/${claim.id}`}>Soruyu gör ve yanıtla</Link>} />
    : <Alert type="info" showIcon title={<>Garanti başvurusu {link} · {CLAIM_STATUS[claim.status].label}</>} />
}

/** Gönderilmemiş taslak: ne talep edildiği, kural dışı satırlar, isteğe bağlı not ve gönder düğmesi. */
function Draft({ claimId }: { claimId: string }) {
  const claim = useQuery({ queryKey: ['warranty', 'claim', claimId], queryFn: () => api.get<Claim>(`/api/v1/warranty/claims/${claimId}`) })
  const c = claim.data
  const submit = useClaimMutation(claimId,
    ({ note }: { note?: string }) => api.post<Claim>(`/api/v1/warranty/claims/${claimId}/submit`, { version: c?.version, note: note?.trim() || undefined }),
    (x) => `${x.number} distribütöre gönderildi`)
  if (!c) return <Alert type="info" showIcon title="Garanti başvurusu yükleniyor…" />
  const link = <Link to={`/warranty/claims/${c.id}`}>{c.number}</Link>
  if (c.expired) {
    return <Alert type="error" showIcon title={<>Garanti başvurusu {link} gönderilemez</>}
                  description={`Gönderme süresi ${formatDate(c.submitDeadline)} tarihinde doldu.`} />
  }
  const left = daysLeft(c.submitDeadline)
  const uncovered = c.lines.filter((l) => !l.covered)
  return (
    <Alert type="warning" showIcon title={<>Garanti başvurusu {link} henüz distribütöre gönderilmedi</>}
      description={
        <>
          <div>
            {c.distributorName} · {c.lines.length} satır · KDV dahil <b>{formatMoney(c.claimedGross)}</b> ·
            son gün {formatDate(c.submitDeadline)} ({left === 0 ? 'bugün' : `${left} gün kaldı`})
          </div>
          {uncovered.length > 0 && (
            <div style={{ marginTop: 8 }}>
              Garanti kuralına uymayan satırlar; gönderebilirsiniz ama distribütör reddedebilir:
              {uncovered.map((l) => (
                <div key={l.id} style={{ marginTop: 4 }}>
                  <Typography.Text>{l.name}</Typography.Text> <Tag color={COVERAGE[l.coverageReason].color}>{COVERAGE[l.coverageReason].label}</Tag>
                </div>
              ))}
            </div>
          )}
          <Form layout="vertical" style={{ marginTop: 12 }} onFinish={(v: { note?: string }) => submit.mutate(v)}>
            <Form.Item name="note" label="Distribütöre not (isteğe bağlı)" style={{ marginBottom: 12 }}>
              <Input.TextArea autoSize={{ minRows: 1, maxRows: 4 }} maxLength={2000} placeholder="Ör. arıza soğuk havada ilk çalıştırmada oluşuyor" />
            </Form.Item>
            <Button type="primary" htmlType="submit" icon={<SendOutlined />} loading={submit.isPending}>Distribütöre gönder</Button>
            <Typography.Text type="secondary" style={{ marginInlineStart: 12 }}>Gönderilen başvuru geri çekilemez.</Typography.Text>
          </Form>
        </>
      } />
  )
}
