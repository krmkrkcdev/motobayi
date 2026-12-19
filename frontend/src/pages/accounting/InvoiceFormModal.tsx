import { useMutation, useQueryClient } from '@tanstack/react-query'
import { App, Button, Col, Form, Input, InputNumber, Modal, Radio, Row, Select, Space, Typography } from 'antd'
import { DeleteOutlined, PlusOutlined } from '@ant-design/icons'
import { api } from '../../shared/api/http'
import { useApiError } from '../../shared/ui/useApiError'
import { formatMoney } from '../catalog/shared'
import { AccountSelect } from './shared'
import type { Invoice } from './types'

interface LineValue { code?: string; description?: string; quantity?: number; unitPrice?: number; vatRate?: number }

const VAT_RATES = [0, 1, 10, 20]

/** Satır bazında kuruşa yuvarlama: backend ile aynı kural, böylece ekrandaki toplam kesilen toplamla aynıdır. */
function totals(lines: LineValue[] = []) {
  let net = 0
  let vat = 0
  for (const l of lines) {
    const n = Math.round((l?.quantity ?? 0) * (l?.unitPrice ?? 0) * 100) / 100
    net += n
    vat += Math.round(n * (l?.vatRate ?? 0)) / 100
  }
  return { net, vat, gross: net + vat }
}

/**
 * Elle fatura taslağı ya da taslağın düzenlenmesi. Olaydan gelen taslakta (iş emri, garanti, transfer) satırlar ve cari
 * kilitlidir; yalnızca vade ve not değişir.
 */
export function InvoiceFormModal({ invoice, onClose, onSaved }: { invoice?: Invoice; onClose: () => void; onSaved: (i: Invoice) => void }) {
  const [form] = Form.useForm()
  const queryClient = useQueryClient()
  const showError = useApiError()
  const { message } = App.useApp()
  const locked = invoice != null && invoice.sourceType !== 'MANUAL'
  const lines = Form.useWatch<LineValue[]>('lines', form)
  const t = totals(lines)

  const save = useMutation({
    mutationFn: (v: Record<string, unknown>) => {
      if (!invoice) return api.post<Invoice>('/api/v1/accounting/invoices', v)
      const body = locked ? { version: invoice.version, paymentTermDays: v.paymentTermDays, note: v.note } : { ...v, version: invoice.version }
      return api.put<Invoice>(`/api/v1/accounting/invoices/${invoice.id}`, body)
    },
    onSuccess: (i) => {
      void queryClient.invalidateQueries({ queryKey: ['accounting'] })
      message.success(invoice ? 'Taslak güncellendi' : 'Taslak oluşturuldu')
      onSaved(i)
      onClose()
    },
    onError: (e) => showError(e, form),
  })

  return (
    <Modal open width={locked ? 520 : 980} title={invoice ? 'Taslağı düzenle' : 'Yeni fatura taslağı'} okText="Kaydet" cancelText="Vazgeç"
           onCancel={onClose} confirmLoading={save.isPending} onOk={() => form.submit()}>
      <Form form={form} layout="vertical" onFinish={(v) => save.mutate(v)}
            initialValues={invoice
              ? { type: invoice.type, accountId: invoice.accountId, paymentTermDays: invoice.paymentTermDays, note: invoice.note, lines: invoice.lines }
              : { type: 'SALES', paymentTermDays: 0, lines: [{ quantity: 1, vatRate: 20 }] }}>
        {!locked && (
          <Row gutter={16}>
            <Col span={8}>
              <Form.Item name="type" label="Tür">
                <Radio.Group optionType="button" disabled={invoice != null}
                             options={[{ value: 'SALES', label: 'Satış' }, { value: 'PURCHASE', label: 'Alış' }]} />
              </Form.Item>
            </Col>
            <Col span={16}>
              <Form.Item name="accountId" label="Cari" rules={[{ required: true, message: 'Cari seçin' }]}>
                <AccountSelect style={{ width: '100%' }} kinds={['CUSTOMER', 'SUPPLIER']} />
              </Form.Item>
            </Col>
          </Row>
        )}
        <Row gutter={16}>
          <Col span={locked ? 24 : 8}>
            <Form.Item name="paymentTermDays" label="Vade (gün)" rules={[{ required: true }]} extra="Vade tarihi, kesim tarihinden itibaren sayılır.">
              <InputNumber min={0} max={365} style={{ width: '100%' }} />
            </Form.Item>
          </Col>
          <Col span={locked ? 24 : 16}>
            <Form.Item name="note" label="Not"><Input.TextArea rows={locked ? 3 : 1} maxLength={1000} /></Form.Item>
          </Col>
        </Row>
        {!locked && (
          <>
            <Typography.Title level={5}>Satırlar</Typography.Title>
            <Form.List name="lines">
              {(fields, { add, remove }) => (
                <>
                  {fields.map(({ key, name }) => (
                    <Space key={key} align="start" style={{ display: 'flex' }}>
                      <Form.Item name={[name, 'code']} style={{ width: 120 }}><Input placeholder="Kod" maxLength={40} /></Form.Item>
                      <Form.Item name={[name, 'description']} style={{ width: 300 }} rules={[{ required: true, message: 'Açıklama gerekli' }]}>
                        <Input placeholder="Açıklama" maxLength={300} />
                      </Form.Item>
                      <Form.Item name={[name, 'quantity']} style={{ width: 90 }} rules={[{ required: true, message: 'Miktar' }]}>
                        <InputNumber min={0.01} placeholder="Miktar" style={{ width: '100%' }} />
                      </Form.Item>
                      <Form.Item name={[name, 'unitPrice']} style={{ width: 140 }} rules={[{ required: true, message: 'Fiyat' }]}>
                        <InputNumber min={0} precision={2} placeholder="Birim fiyat" style={{ width: '100%' }} suffix="₺" />
                      </Form.Item>
                      <Form.Item name={[name, 'vatRate']} style={{ width: 100 }} rules={[{ required: true }]}>
                        <Select options={VAT_RATES.map((r) => ({ value: r, label: `%${r}` }))} />
                      </Form.Item>
                      <Typography.Text style={{ display: 'inline-block', width: 110, textAlign: 'right', paddingTop: 5 }}>
                        {formatMoney(Math.round((lines?.[name]?.quantity ?? 0) * (lines?.[name]?.unitPrice ?? 0) * 100) / 100)}
                      </Typography.Text>
                      <Button type="text" icon={<DeleteOutlined />} disabled={fields.length === 1} onClick={() => remove(name)} aria-label="Satırı sil" />
                    </Space>
                  ))}
                  <Button type="dashed" icon={<PlusOutlined />} onClick={() => add({ quantity: 1, vatRate: 20 })}>Satır ekle</Button>
                </>
              )}
            </Form.List>
            <div style={{ textAlign: 'right', marginTop: 16 }}>
              <Space size={32}>
                <span>Ara toplam <b>{formatMoney(t.net)}</b></span>
                <span>KDV <b>{formatMoney(t.vat)}</b></span>
                <span style={{ fontSize: 16 }}>Genel toplam <b>{formatMoney(t.gross)}</b></span>
              </Space>
            </div>
          </>
        )}
      </Form>
    </Modal>
  )
}
