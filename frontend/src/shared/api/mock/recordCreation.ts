import type { InternalAxiosRequestConfig } from 'axios'
import { mockDb } from './db'
import { mockFail, ok } from './registry'
import { requireMockUser } from './session'

const receipts = new WeakMap<typeof mockDb, Map<string, { digest: string; id: string }>>()

export async function createMockRecord(
  config: InternalAxiosRequestConfig,
  type: 'study' | 'event',
  fields: unknown[],
  exists: (id: string) => boolean,
  insert: () => string,
) {
  const userId = requireMockUser(config)
  const key = config.headers.get('Idempotency-Key')
  if (key == null) return ok({ id: insert() }, 201)
  if (typeof key !== 'string' || !/^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/.test(key)) {
    throw mockFail(config, 400, 40001, '创建请求标识须为小写 UUID')
  }
  const db = mockDb
  const bytes = await crypto.subtle.digest('SHA-256', new TextEncoder().encode(JSON.stringify(fields)))
  if (requireMockUser(config) !== userId || mockDb !== db) throw mockFail(config, 401, 40101, '会话已切换')
  const digest = Array.from(new Uint8Array(bytes), byte => byte.toString(16).padStart(2, '0')).join('')
  const scope = [userId, type, key].join(':')
  const records = receipts.get(db) ?? new Map<string, { digest: string; id: string }>()
  receipts.set(db, records)
  const receipt = records.get(scope)
  if (receipt) {
    if (receipt.digest !== digest) throw mockFail(config, 409, 40906, '该创建标识已用于其他内容')
    if (!exists(receipt.id)) throw mockFail(config, 409, 40906, '本次创建的记录已删除')
    return ok({ id: receipt.id }, 201)
  }
  const id = insert()
  records.set(scope, { digest, id })
  return ok({ id }, 201)
}
