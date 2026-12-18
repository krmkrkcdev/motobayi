import { App, type FormInstance } from 'antd'
import { useCallback } from 'react'
import { ApiError } from '../api/http'

/**
 * Hataları tek yerden gösterir: alan hataları ilgili form alanının altına,
 * diğerleri ekranın üstünde bir mesaj olarak.
 */
export function useApiError() {
  const { message } = App.useApp()
  return useCallback(
    (error: unknown, form?: FormInstance) => {
      if (error instanceof ApiError) {
        const fieldErrors = error.problem.errors
        if (form && fieldErrors?.length) {
          form.setFields(fieldErrors.map((e) => ({ name: e.field, errors: [e.message] })))
          return
        }
        message.error(error.problem.detail ?? error.problem.title)
        return
      }
      message.error('Beklenmeyen bir hata oluştu')
    },
    [message],
  )
}
