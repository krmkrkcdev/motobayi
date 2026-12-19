import { DeleteOutlined, UploadOutlined } from '@ant-design/icons'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { Alert, App, Button, Card, Empty, Image, Popconfirm, Space, Typography, Upload } from 'antd'
import { http } from '../../shared/api/http'
import { useApiError } from '../../shared/ui/useApiError'
import { formatDateTime } from '../inventory/shared'
import type { Photo, WorkOrder } from './types'

const CLOSED = ['COMPLETED', 'DELIVERED', 'CANCELLED']

/**
 * İş emri fotoğrafları. Görseller backend'den değil, depodan (S3 uyumlu) kısa süreli imzalı adresle gelir;
 * süre dolunca liste yeniden çekilir ve yeni adres alınır.
 */
export function PhotosCard({ wo, editable }: { wo: WorkOrder; editable: boolean }) {
  const queryClient = useQueryClient()
  const onError = useApiError()
  const { message } = App.useApp()
  const key = ['service', 'work-order', wo.id, 'photos']
  const photos = useQuery({
    queryKey: key,
    queryFn: () => http<Photo[]>(`/api/v1/service/work-orders/${wo.id}/photos`),
    staleTime: 5 * 60_000, // adresler 10 dk geçerli; yarısında yenile
    refetchInterval: 5 * 60_000,
  })
  const refresh = () => void queryClient.invalidateQueries({ queryKey: key })

  const upload = useMutation({
    mutationFn: (file: File) => {
      const body = new FormData()
      body.append('file', file)
      return http<Photo>(`/api/v1/service/work-orders/${wo.id}/photos`, { method: 'POST', body })
    },
    onSuccess: () => { refresh(); message.success('Fotoğraf eklendi') },
    onError: (e) => onError(e),
  })
  const remove = useMutation({
    mutationFn: (photoId: string) => http<void>(`/api/v1/service/work-orders/${wo.id}/photos/${photoId}`, { method: 'DELETE' }),
    onSuccess: refresh,
    onError: (e) => onError(e),
  })

  const policy = wo.rules.photoPolicy
  if (policy === 'NONE') return null
  const list = photos.data ?? []
  const canAdd = editable && !CLOSED.includes(wo.status)
  const canRemove = editable && (wo.status === 'RECEIVED' || wo.status === 'DIAGNOSIS')

  return (
    <Card
      title={<Space>Fotoğraflar {policy === 'REQUIRED' && <Typography.Text type="secondary">(onaya göndermeden önce zorunlu)</Typography.Text>}</Space>}
      extra={canAdd && (
        <Upload accept="image/jpeg,image/png,image/webp" multiple showUploadList={false}
                customRequest={({ file }) => upload.mutate(file as File)}>
          <Button icon={<UploadOutlined />} loading={upload.isPending}>Fotoğraf ekle</Button>
        </Upload>
      )}
    >
      {policy === 'REQUIRED' && list.length === 0 && wo.status === 'DIAGNOSIS' && editable && (
        <Alert type="warning" showIcon style={{ marginBottom: 16 }}
               title="Distribütör politikası: onaya göndermeden önce en az bir fotoğraf ekleyin (hasar, km göstergesi, şasi no)." />
      )}
      {list.length === 0 ? (
        <Empty image={Empty.PRESENTED_IMAGE_SIMPLE} description="Fotoğraf yok" />
      ) : (
        <Image.PreviewGroup>
          <Space wrap size="middle" align="start">
            {list.map((p) => (
              <Space key={p.id} direction="vertical" size={4} style={{ width: 160 }}>
                <Image src={p.url} width={160} height={120} style={{ objectFit: 'cover', borderRadius: 6 }}
                       alt={p.caption ?? 'İş emri fotoğrafı'} onError={refresh} />
                <Space size={4} style={{ justifyContent: 'space-between', width: '100%' }}>
                  <Typography.Text type="secondary" style={{ fontSize: 12 }}>
                    {p.uploadedByName} · {formatDateTime(p.uploadedAt)}
                  </Typography.Text>
                  {canRemove && (
                    <Popconfirm title="Fotoğraf silinsin mi?" okText="Sil" cancelText="Vazgeç" onConfirm={() => remove.mutate(p.id)}>
                      <Button type="text" size="small" danger icon={<DeleteOutlined />} aria-label="Fotoğrafı sil" />
                    </Popconfirm>
                  )}
                </Space>
              </Space>
            ))}
          </Space>
        </Image.PreviewGroup>
      )}
    </Card>
  )
}
