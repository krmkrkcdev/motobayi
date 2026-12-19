import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { Alert, App, Col, DatePicker, Form, Input, InputNumber, Modal, Radio, Row, Select, Table, Typography } from 'antd'
import dayjs from 'dayjs'
import { useState } from 'react'
import { api } from '../../shared/api/http'
import { useApiError } from '../../shared/ui/useApiError'
import { formatDate, formatMoney } from '../catalog/shared'
import { METHOD } from './labels'
import { AccountSelect } from './shared'
import type { InvoiceSummary, Payment, PaymentDirection, PaymentMethod } from './types'

/**
 * Tahsilat ya da ödeme: tutar carinin açık faturalarına dağıtılır (faturaya bağlı kapama). Dağıtılmayan kısım carinin
 * defterinde avans olarak kalır. Faturadan açılınca cari, yön ve o faturanın açığı hazır gelir.
 */
export function PaymentModal({ preset, onClose, onSaved }: {
  preset?: { direction: PaymentDirection; accountId: string; accountName: string; invoiceId: string; amount: number }
  onClose: () => void
  onSaved?: (p: Payment) => void
}) {
  const [form] = Form.useForm()
  const queryClient = useQueryClient()
  const showError = useApiError()
  const { message } = App.useApp()
  const direction = Form.useWatch<PaymentDirection>('direction', form) ?? preset?.direction ?? 'RECEIPT'
  const accountId = Form.useWatch<string>('accountId', form) ?? preset?.accountId
  const amount = Form.useWatch<number>('amount', form) ?? 0
  const [shares, setShares] = useState<Record<string, number>>(preset ? { [preset.invoiceId]: preset.amount } : {})

  const open = useQuery({
    queryKey: ['accounting', 'open-invoices', accountId, direction],
    queryFn: () => api.get<InvoiceSummary[]>(`/api/v1/accounting/payments/open-invoices?accountId=${accountId}&direction=${direction}`),
    enabled: !!accountId,
  })

  const allocated = Object.values(shares).reduce((s, v) => s + (v || 0), 0)
  const over = allocated - amount > 0.004

  /** Tutarı en eski vadeden başlayarak açık faturalara dağıtır. */
  const autoAllocate = () => {
    let left = amount
    const next: Record<string, number> = {}
    for (const i of open.data ?? []) {
      if (left <= 0) break
      const share = Math.min(left, i.open)
      next[i.id] = Math.round(share * 100) / 100
      left -= share
    }
    setShares(next)
  }

  const save = useMutation({
    mutationFn: (v: { direction: PaymentDirection; accountId: string; date: dayjs.Dayjs; amount: number; method: PaymentMethod; note?: string }) =>
      api.post<Payment>('/api/v1/accounting/payments', {
        ...v,
        date: v.date.format('YYYY-MM-DD'),
        allocations: Object.entries(shares).filter(([, a]) => a > 0).map(([invoiceId, a]) => ({ invoiceId, amount: a })),
      }),
    onSuccess: (p) => {
      void queryClient.invalidateQueries({ queryKey: ['accounting'] })
      message.success(`${p.number} kaydedildi`)
      onSaved?.(p)
      onClose()
    },
    onError: (e) => showError(e, form),
  })

  return (
    <Modal open width={860} title={direction === 'RECEIPT' ? 'Tahsilat' : 'Ödeme'} okText="Kaydet" cancelText="Vazgeç" onCancel={onClose}
           confirmLoading={save.isPending} okButtonProps={{ disabled: over }} onOk={() => form.submit()}>
      <Form form={form} layout="vertical" onFinish={save.mutate}
            // Cari ya da yön değişince önceki dağıtım geçersizdir.
            onValuesChange={(changed) => { if ('accountId' in changed || 'direction' in changed) setShares({}) }}
            initialValues={{ direction: preset?.direction ?? 'RECEIPT', accountId: preset?.accountId, amount: preset?.amount, date: dayjs(), method: 'BANK_TRANSFER' }}>
        <Row gutter={16}>
          <Col span={8}>
            <Form.Item name="direction" label="Yön">
              <Radio.Group optionType="button" disabled={!!preset}
                           options={[{ value: 'RECEIPT', label: 'Tahsilat' }, { value: 'DISBURSEMENT', label: 'Ödeme' }]} />
            </Form.Item>
          </Col>
          <Col span={16}>
            <Form.Item name="accountId" label="Cari" rules={[{ required: true, message: 'Cari seçin' }]} hidden={!!preset}>
              <AccountSelect style={{ width: '100%' }} />
            </Form.Item>
            {preset && <Form.Item label="Cari"><Input disabled value={preset.accountName} /></Form.Item>}
          </Col>
        </Row>
        <Row gutter={16}>
          <Col span={6}>
            <Form.Item name="date" label="Tarih" rules={[{ required: true }]}>
              <DatePicker style={{ width: '100%' }} format="DD.MM.YYYY" disabledDate={(d) => d.isAfter(dayjs(), 'day')} />
            </Form.Item>
          </Col>
          <Col span={6}>
            <Form.Item name="amount" label="Tutar" rules={[{ required: true, message: 'Tutar gerekli' }]}>
              <InputNumber min={0.01} precision={2} style={{ width: '100%' }} suffix="₺" />
            </Form.Item>
          </Col>
          <Col span={6}>
            <Form.Item name="method" label="Yöntem">
              <Select options={Object.entries(METHOD).map(([value, label]) => ({ value, label }))} />
            </Form.Item>
          </Col>
          <Col span={6}><Form.Item name="note" label="Not"><Input maxLength={500} /></Form.Item></Col>
        </Row>
      </Form>
      {accountId && (
        <>
          <Typography.Title level={5} style={{ display: 'flex', justifyContent: 'space-between' }}>
            <span>Açık faturalara dağıtım</span>
            <Typography.Link onClick={autoAllocate} disabled={!amount}>Eski vadeden başlayarak dağıt</Typography.Link>
          </Typography.Title>
          <Table<InvoiceSummary>
            rowKey="id"
            size="small"
            loading={open.isFetching}
            dataSource={open.data}
            pagination={false}
            locale={{ emptyText: 'Bu yönde açık fatura yok; tutar avans olarak kalır.' }}
            columns={[
              { title: 'Fatura', dataIndex: 'number', render: (n: string) => <Typography.Text code>{n}</Typography.Text> },
              { title: 'Tarih', dataIndex: 'issueDate', width: 110, render: formatDate },
              { title: 'Vade', dataIndex: 'dueDate', width: 110, render: formatDate },
              { title: 'Toplam', dataIndex: 'gross', width: 130, align: 'right', render: formatMoney },
              { title: 'Açık', dataIndex: 'open', width: 130, align: 'right', render: formatMoney },
              {
                title: 'Kapatılacak', width: 160,
                render: (_, i) => (
                  <InputNumber min={0} max={i.open} precision={2} style={{ width: '100%' }} value={shares[i.id]}
                               onChange={(v) => setShares((s) => ({ ...s, [i.id]: v ?? 0 }))} />
                ),
              },
            ]}
          />
          <div style={{ marginTop: 12 }}>
            {over
              ? <Alert type="error" showIcon title={`Dağıtılan ${formatMoney(allocated)}, tutardan (${formatMoney(amount)}) fazla.`} />
              : <Typography.Text type="secondary">
                  Dağıtılan {formatMoney(allocated)}{amount - allocated > 0.004 ? ` · avans olarak kalacak ${formatMoney(amount - allocated)}` : ''}
                </Typography.Text>}
          </div>
        </>
      )}
    </Modal>
  )
}
