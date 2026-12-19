import { useMutation, useQueryClient } from '@tanstack/react-query'
import { App } from 'antd'
import { ApiError } from '../../shared/api/http'
import { useApiError } from '../../shared/ui/useApiError'
import type { Claim } from './types'

/** Başvuruyu değiştiren işlem: sonuç önbelleğe yazılır, listeler yenilenir; başkası değiştirdiyse (409) güncel hali yüklenir. */
export function useClaimMutation<V>(claimId: string, fn: (v: V) => Promise<Claim>, success: (c: Claim) => string) {
  const queryClient = useQueryClient()
  const onError = useApiError()
  const { message } = App.useApp()
  return useMutation({
    mutationFn: fn,
    onSuccess: (c) => {
      queryClient.setQueryData(['warranty', 'claim', claimId], c)
      void queryClient.invalidateQueries({ queryKey: ['warranty', 'claims'] })
      message.success(success(c))
    },
    onError: (e) => {
      onError(e)
      if (e instanceof ApiError && e.problem.status === 409) {
        void queryClient.invalidateQueries({ queryKey: ['warranty', 'claim', claimId] })
        void queryClient.invalidateQueries({ queryKey: ['warranty', 'claims'] })
      }
    },
  })
}
